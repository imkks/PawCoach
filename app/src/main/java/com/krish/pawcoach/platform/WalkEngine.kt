package com.krish.pawcoach.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Immutable snapshot of the walk in progress (or the idle state). */
data class WalkUiState(
    val running: Boolean = false,
    val paused: Boolean = false,
    val seconds: Int = 0,
    val distanceMeters: Int = 0,
    val pee: Int = 0,
    val poo: Int = 0,
    /** True when distance is estimated because GPS is unavailable/denied. */
    val simulated: Boolean = true
)

/**
 * Singleton walk state + controls. The UI observes [state]; the actual
 * timing/location work happens in [WalkService] (a foreground service, so a
 * walk keeps recording with the screen off or the app in the background).
 *
 * Distance comes from LocationManager GPS (no Play services). If location
 * permission is denied, or no fix arrives, distance falls back to a clearly
 * labelled simulated drift at a typical dog-walking pace.
 */
object WalkEngine {

    private val _state = MutableStateFlow(WalkUiState())
    val state: StateFlow<WalkUiState> = _state.asStateFlow()

    /** Starts a fresh walk and brings up the foreground service. */
    fun start(context: Context) {
        if (_state.value.running) return
        val simulated = !hasLocationPermission(context)
        _state.value = WalkUiState(running = true, simulated = simulated)
        val intent = Intent(context, WalkService::class.java)
            .setAction(WalkService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun pause(context: Context) {
        if (!_state.value.running || _state.value.paused) return
        _state.update { it.copy(paused = true) }
        context.startService(
            Intent(context, WalkService::class.java).setAction(WalkService.ACTION_PAUSE)
        )
    }

    fun resume(context: Context) {
        if (!_state.value.running || !_state.value.paused) return
        _state.update { it.copy(paused = false) }
        context.startService(
            Intent(context, WalkService::class.java).setAction(WalkService.ACTION_RESUME)
        )
    }

    /**
     * Ends the walk, stops the service, resets state to idle and returns the
     * final snapshot so the caller can persist it (ViewModel.addWalk).
     */
    fun finish(context: Context): WalkUiState {
        val snapshot = _state.value
        _state.value = WalkUiState()
        try {
            context.startService(
                Intent(context, WalkService::class.java)
                    .setAction(WalkService.ACTION_FINISH)
            )
        } catch (_: Exception) {
            // Service already gone; state above is the source of truth.
        }
        return snapshot
    }

    fun addPee() {
        if (_state.value.running) _state.update { it.copy(pee = it.pee + 1) }
    }

    fun addPoo() {
        if (_state.value.running) _state.update { it.copy(poo = it.poo + 1) }
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    // ---- mutations driven by WalkService ----------------------------------

    internal fun tickSecond(simulatedDriftMeters: Double) {
        _state.update { current ->
            if (!current.running || current.paused) {
                current
            } else {
                current.copy(
                    seconds = current.seconds + 1,
                    distanceMeters = current.distanceMeters +
                        simulatedDriftMeters.toInt()
                )
            }
        }
    }

    internal fun addDistance(meters: Double) {
        if (meters <= 0.0) return
        _state.update { current ->
            if (!current.running || current.paused) current
            else current.copy(distanceMeters = current.distanceMeters + meters.toInt())
        }
    }

    internal fun markSimulated() {
        _state.update { it.copy(simulated = true) }
    }

    internal fun setPaused(paused: Boolean) {
        _state.update { if (it.running) it.copy(paused = paused) else it }
    }
}

/**
 * Foreground service that times the walk and listens for GPS.
 *
 * Manifest (coordinator): service `com.krish.pawcoach.platform.WalkService`
 * with `android:foregroundServiceType="location"`, plus permissions
 * FOREGROUND_SERVICE, FOREGROUND_SERVICE_LOCATION, ACCESS_FINE_LOCATION,
 * ACCESS_COARSE_LOCATION and POST_NOTIFICATIONS.
 */
class WalkService : Service(), LocationListener {

    private val handler = Handler(Looper.getMainLooper())
    private var locationManager: LocationManager? = null
    private var lastLocation: Location? = null
    private var secondsSinceFix = 0
    private var driftRemainder = 0.0

    private val ticker = object : Runnable {
        override fun run() {
            val state = WalkEngine.state.value
            if (!state.running) return
            if (!state.paused) {
                secondsSinceFix++
                // No GPS permission, or no fix for a while: estimate distance
                // at a typical walking pace and label it simulated.
                val needsDrift = state.simulated || secondsSinceFix > NO_FIX_SECONDS
                if (needsDrift && !state.simulated) WalkEngine.markSimulated()
                val drift = if (needsDrift) {
                    driftRemainder += SIMULATED_METERS_PER_SECOND
                    val whole = driftRemainder.toInt()
                    driftRemainder -= whole
                    whole.toDouble()
                } else {
                    0.0
                }
                WalkEngine.tickSecond(drift)
                updateNotification()
            }
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureWalkChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                WalkEngine.setPaused(true)
                stopLocationUpdates()
                updateNotification()
            }
            ACTION_RESUME -> {
                WalkEngine.setPaused(false)
                secondsSinceFix = 0
                startLocationUpdates()
                updateNotification()
            }
            ACTION_FINISH -> {
                stopEverything()
                return START_NOT_STICKY
            }
            else -> { // ACTION_START (and null-intent restarts)
                lastLocation = null
                secondsSinceFix = 0
                driftRemainder = 0.0
                startInForeground()
                startLocationUpdates()
                handler.removeCallbacks(ticker)
                handler.postDelayed(ticker, 1_000L)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        stopLocationUpdates()
        super.onDestroy()
    }

    // ---- location -----------------------------------------------------------

    private fun startLocationUpdates() {
        if (!WalkEngine.hasLocationPermission(this)) return
        val manager = getSystemService(LocationManager::class.java) ?: return
        locationManager = manager
        try {
            if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, 2_000L, 2f, this, Looper.getMainLooper()
                )
            }
        } catch (_: SecurityException) {
            WalkEngine.markSimulated()
        } catch (_: IllegalArgumentException) {
            // Provider missing on this device — simulated fallback covers it.
            WalkEngine.markSimulated()
        }
        try {
            if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                manager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER, 5_000L, 5f, this,
                    Looper.getMainLooper()
                )
            }
        } catch (_: SecurityException) {
            // GPS alone is fine.
        } catch (_: IllegalArgumentException) {
            // No network provider — GPS alone is fine.
        }
    }

    private fun stopLocationUpdates() {
        try {
            locationManager?.removeUpdates(this)
        } catch (_: Exception) {
        }
    }

    override fun onLocationChanged(location: Location) {
        val state = WalkEngine.state.value
        if (!state.running || state.paused) return
        // Ignore very fuzzy fixes; they add phantom distance.
        if (location.hasAccuracy() && location.accuracy > 50f) return
        secondsSinceFix = 0
        val previous = lastLocation
        lastLocation = location
        if (previous == null) return
        val delta = haversineMeters(
            previous.latitude, previous.longitude,
            location.latitude, location.longitude
        )
        // Filter GPS jitter (<2m) and impossible jumps (>120m between fixes).
        if (delta in 2.0..120.0) {
            WalkEngine.addDistance(delta)
        }
    }

    // Required on older APIs; default methods exist from API 30.
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onProviderEnabled(provider: String) = Unit

    override fun onProviderDisabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) WalkEngine.markSimulated()
    }

    // ---- foreground notification --------------------------------------------

    private fun startInForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.notify(NOTIFICATION_ID, buildNotification())
        } catch (_: SecurityException) {
            // Notification permission denied — the walk still records.
        }
    }

    private fun buildNotification(): Notification {
        val state = WalkEngine.state.value
        val elapsed = formatElapsed(state.seconds)
        val distance = if (state.distanceMeters >= 1_000) {
            String.format("%.2f km", state.distanceMeters / 1_000.0)
        } else {
            "${state.distanceMeters} m"
        }
        val title = when {
            state.paused -> "Walk paused"
            state.simulated -> "Walking — distance estimated (no GPS)"
            else -> "Walking your dog"
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText("$elapsed  •  $distance")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
            .build()
    }

    private fun ensureWalkChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Walk tracking",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows elapsed time and distance while a walk is recording"
        }
        manager.createNotificationChannel(channel)
    }

    private fun stopEverything() {
        handler.removeCallbacks(ticker)
        stopLocationUpdates()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_START = "com.krish.pawcoach.action.WALK_START"
        const val ACTION_PAUSE = "com.krish.pawcoach.action.WALK_PAUSE"
        const val ACTION_RESUME = "com.krish.pawcoach.action.WALK_RESUME"
        const val ACTION_FINISH = "com.krish.pawcoach.action.WALK_FINISH"

        private const val CHANNEL_ID = "paw_walk"
        private const val NOTIFICATION_ID = 4201
        private const val NO_FIX_SECONDS = 20
        private const val SIMULATED_METERS_PER_SECOND = 1.3

        internal fun formatElapsed(totalSeconds: Int): String {
            val h = totalSeconds / 3600
            val m = (totalSeconds % 3600) / 60
            val s = totalSeconds % 60
            return if (h > 0) {
                String.format("%d:%02d:%02d", h, m, s)
            } else {
                String.format("%02d:%02d", m, s)
            }
        }

        internal fun haversineMeters(
            lat1: Double, lon1: Double, lat2: Double, lon2: Double
        ): Double {
            val earthRadius = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            return 2 * earthRadius * atan2(sqrt(a), sqrt(1 - a))
        }
    }
}
