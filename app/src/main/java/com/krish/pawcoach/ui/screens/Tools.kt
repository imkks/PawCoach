package com.krish.pawcoach.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krish.pawcoach.PawViewModel
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.platform.PawAudio
import com.krish.pawcoach.platform.WalkEngine
import com.krish.pawcoach.platform.WalkUiState
import com.krish.pawcoach.ui.Route
import com.krish.pawcoach.ui.art.CelebrationBurst
import com.krish.pawcoach.ui.art.PawIcon
import com.krish.pawcoach.ui.art.PawIconName
import com.krish.pawcoach.ui.art.PawPrint
import com.krish.pawcoach.ui.components.AnimatedCount
import com.krish.pawcoach.ui.components.ChipPill
import com.krish.pawcoach.ui.components.PawCard
import com.krish.pawcoach.ui.components.PawProgressBar
import com.krish.pawcoach.ui.components.PrimaryButton
import com.krish.pawcoach.ui.components.ProgressRing
import com.krish.pawcoach.ui.components.ScreenHeader
import com.krish.pawcoach.ui.components.SecondaryButton
import com.krish.pawcoach.ui.components.SectionTitle
import com.krish.pawcoach.ui.components.StatPill

private val Amber = Color(0xFFF59E0B)
private val Teal = Color(0xFF1B5E5A)
private val TealDeep = Color(0xFF123F3C)
private val Cream = Color(0xFFFCF9F4)
private val Coral = Color(0xFFE0654F)

/**
 * Tools tab: the giant clicker, press-and-hold whistle, generated soothing
 * sound, walk launcher and a session rep counter. Everything is generated
 * or counted on-device — no assets, no network.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(vm: PawViewModel, nav: (Route) -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val dog = ui.user.activeDog()
    val progress = ui.user.activeProgress()
    val dogWalks = ui.user.walks.filter { it.dogId == dog?.id }
    val walkState by WalkEngine.state.collectAsStateWithLifecycle()

    var whistleFreqKhz by remember { mutableIntStateOf(16) }
    var whistleHeld by remember { mutableStateOf(false) }
    var soothingPlaying by remember { mutableStateOf(false) }

    // Preload real clicker audio sample on entry and stop streaming tones on exit.
    DisposableEffect(context) {
        PawAudio.preloadClicker(context)
        onDispose { PawAudio.release() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Tools",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dog?.let { "Clicker, whistle, walks and calm sounds for ${it.name}" }
                        ?: "Clicker, whistle, walks and calm sounds",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- clicker ------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Clicker")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Click the instant ${dog?.name ?: "your dog"} does the " +
                        "right thing, then treat. Timing is everything — " +
                        "the click marks the moment, the treat pays for it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    ClickerButton(onClick = {
                        PawAudio.click(context)
                        vibrateShort(context)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        vm.incrementClicker()
                    })
                }
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    AnimatedCount(value = progress.clickerCount)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "clicks this session",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = "Reset counter",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = progress.clickerCount > 0
                ) { vm.resetClicker() }
            }
        }

        // ---- walk -----------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth(), onClick = { nav(Route.Walk) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Teal),
                        contentAlignment = Alignment.Center
                    ) {
                        PawIcon(
                            name = PawIconName.Walk,
                            modifier = Modifier.size(34.dp),
                            tint = Cream
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (walkState.running) {
                                "Walk in progress — ${formatElapsed(walkState.seconds)}"
                            } else {
                                "Go for a walk"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                walkState.running && walkState.paused ->
                                    "Paused. Tap to resume or finish."
                                walkState.running ->
                                    "${formatDistance(walkState.distanceMeters)} so far. Tap to open."
                                dogWalks.isEmpty() ->
                                    "Time, distance and points, even with the screen off."
                                else ->
                                    "${dogWalks.size} walks logged · " +
                                        "${formatDistance(dogWalks.sumOf { it.distanceMeters })} total"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PawIcon(
                        name = PawIconName.ChevronRight,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ---- whistle ----------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                SectionTitle(title = "Whistle")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Press and hold for a short recall whistle. Most " +
                        "people barely hear these frequencies — your dog " +
                        "hears them clearly, so keep bursts brief and always " +
                        "reward the recall.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(14, 16, 18, 20).forEach { khz ->
                        ChipPill(
                            text = "$khz kHz",
                            selected = whistleFreqKhz == khz,
                            onClick = { whistleFreqKhz = khz }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                val whistleScale by animateFloatAsState(
                    targetValue = if (whistleHeld) 0.96f else 1f,
                    animationSpec = spring(),
                    label = "whistleScale"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .scale(whistleScale)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(if (whistleHeld) TealDeep else Teal)
                        .semantics {
                            contentDescription =
                                "Whistle button, press and hold to sound $whistleFreqKhz kilohertz"
                            role = Role.Button
                        }
                        .pointerInput(whistleFreqKhz) {
                            detectTapGestures(
                                onPress = {
                                    whistleHeld = true
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.LongPress
                                    )
                                    PawAudio.whistleStart(whistleFreqKhz * 1_000)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        PawAudio.whistleStop()
                                        whistleHeld = false
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PawIcon(
                            name = PawIconName.Whistle,
                            modifier = Modifier.size(30.dp),
                            tint = Cream
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (whistleHeld) {
                                "Whistling at $whistleFreqKhz kHz…"
                            } else {
                                "Press and hold to whistle"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Cream
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Start at 16 kHz outdoors. If there's no ear flick, " +
                        "try another frequency — and check your media volume.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- soothing sound ------------------------------------------------------
        item {
            PawCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionTitle(title = "Soothing sound")
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "A generated, breathing-paced hush for crate " +
                                "and settle practice. Play it quietly — it " +
                                "should sit under the room, not fill it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PawIcon(
                        name = PawIconName.Moon,
                        modifier = Modifier.size(34.dp),
                        tint = Teal
                    )
                }
                Spacer(Modifier.height(14.dp))
                if (soothingPlaying) {
                    SecondaryButton(
                        text = "Stop soothing sound",
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PawAudio.soothingStop()
                        soothingPlaying = false
                    }
                } else {
                    PrimaryButton(
                        text = "Play soothing sound",
                        modifier = Modifier.fillMaxWidth(),
                        icon = PawIconName.Play
                    ) {
                        PawAudio.soothingStart()
                        soothingPlaying = true
                    }
                }
            }
        }

        // ---- session rep counter ---------------------------------------------------
        item {
            RepCounterCard(dogName = dog?.name ?: "your dog")
        }
    }
}

@Composable
private fun ClickerButton(onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(),
        label = "clickerScale"
    )
    // A deliberately huge thumb target: owners click while holding treats,
    // a lead, and possibly a wriggling puppy.
    Box(
        modifier = Modifier
            .size(228.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(Amber)
            .semantics {
                contentDescription = "Clicker button. Tap to click."
                role = Role.Button
            }
            .pointerInput(Unit) {
                // Fire on press-down, not release: clicker timing must mark
                // the exact moment the dog did the right thing.
                detectTapGestures(
                    onPress = {
                        pressed = true
                        onClick()
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressed = false
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PawPrint(modifier = Modifier.size(64.dp), color = TealDeep)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "CLICK",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                color = TealDeep
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepCounterCard(dogName: String) {
    var reps by remember { mutableIntStateOf(0) }
    var target by remember { mutableIntStateOf(10) }
    val haptics = LocalHapticFeedback.current
    PawCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(title = "Session counter")
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Count good reps, not minutes. Short sets with a clear " +
                "finish keep $dogName keen — stop while it's still fun.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(5, 10, 15, 20).forEach { option ->
                ChipPill(
                    text = "Target $option",
                    selected = target == option,
                    onClick = { target = option }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SecondaryButton(text = "−", enabled = reps > 0) {
                reps = (reps - 1).coerceAtLeast(0)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedCount(
                    value = reps,
                    style = MaterialTheme.typography.displayMedium
                )
                Text(
                    text = "of $target reps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PrimaryButton(text = "+  Rep") {
                reps++
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        Spacer(Modifier.height(14.dp))
        PawProgressBar(progress = (reps.toFloat() / target).coerceAtMost(1f))
        Spacer(Modifier.height(10.dp))
        Text(
            text = when {
                reps == 0 -> "Tap + for every rep you'd happily pay a treat for."
                reps < target -> "Nice rhythm. Same picture, same reward."
                reps == target -> "Target reached — jackpot treat, then a break. " +
                    "Ending on a win builds tomorrow's enthusiasm."
                else -> "Past target. One last easy rep, big reward, and stop."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (reps >= target) Teal
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (reps >= target) FontWeight.SemiBold else FontWeight.Normal
        )
        if (reps > 0) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Reset reps",
                modifier = Modifier.fillMaxWidth()
            ) { reps = 0 }
        }
    }
}

// ---------------------------------------------------------------------------
// Walk
// ---------------------------------------------------------------------------

/**
 * Walk screen: permission-aware start, live time/distance/pace, pee/poo
 * logging, pause/resume, and a finish summary that saves via the ViewModel.
 * The foreground service keeps recording if the user leaves this screen.
 */
@Composable
fun WalkScreen(vm: PawViewModel, nav: (Route) -> Unit, back: () -> Unit) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val dog = ui.user.activeDog()
    val walk by WalkEngine.state.collectAsStateWithLifecycle()

    var hasLocation by remember {
        mutableStateOf(WalkEngine.hasLocationPermission(context))
    }
    var hasNotifications by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionNote by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<WalkUiState?>(null) }
    var showFinishConfirm by remember { mutableStateOf(false) }

    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLocation = granted
        permissionNote = if (granted) {
            "Location on — distance will come from GPS."
        } else {
            "No problem. Walks still work; distance will be estimated " +
                "and clearly labelled as simulated."
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifications = granted
        permissionNote = if (granted) {
            "Notifications on — you'll see live walk time on the lock screen."
        } else {
            "Notifications off. The walk still records; you just won't see " +
                "the live lock-screen timer."
        }
    }

    fun finishAndSave() {
        val snapshot = WalkEngine.finish(context)
        vm.addWalk(
            seconds = snapshot.seconds,
            distanceMeters = snapshot.distanceMeters,
            pee = snapshot.pee,
            poo = snapshot.poo,
            simulated = snapshot.simulated
        )
        summary = snapshot
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ScreenHeader(
                title = "Walk",
                subtitle = dog?.let { "Out and about with ${it.name}" }
                    ?: "Out and about",
                onBack = back
            )
        }

        val finished = summary
        when {
            finished != null -> {
                item {
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CelebrationBurst(
                                trigger = finished.seconds + finished.distanceMeters,
                                modifier = Modifier.size(120.dp)
                            )
                        }
                        Text(
                            text = "Walk complete",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${dog?.name ?: "Your dog"} earned " +
                                "${Logic.walkPoints(finished.seconds, finished.distanceMeters)} " +
                                "points. Sniffing counts as brain work — " +
                                "a tired, content dog is the goal.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatPill(
                                icon = PawIconName.Timer,
                                value = formatElapsed(finished.seconds),
                                label = "time",
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                icon = PawIconName.Walk,
                                value = formatDistance(finished.distanceMeters),
                                label = if (finished.simulated) {
                                    "distance (estimated)"
                                } else {
                                    "distance"
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatPill(
                                icon = PawIconName.Target,
                                value = "${finished.pee}",
                                label = "pee stops",
                                modifier = Modifier.weight(1f)
                            )
                            StatPill(
                                icon = PawIconName.Target,
                                value = "${finished.poo}",
                                label = "poo stops",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        PrimaryButton(
                            text = "Done",
                            modifier = Modifier.fillMaxWidth()
                        ) { back() }
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton(
                            text = "Walk again",
                            modifier = Modifier.fillMaxWidth()
                        ) { summary = null }
                    }
                }
            }

            !walk.running -> {
                item {
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Teal),
                                contentAlignment = Alignment.Center
                            ) {
                                PawIcon(
                                    name = PawIconName.Walk,
                                    modifier = Modifier.size(40.dp),
                                    tint = Cream
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ready when you are",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Time, distance, pace and toilet stops. " +
                                        "Keeps recording with the screen off.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        PermissionRow(
                            title = "Location for GPS distance",
                            body = if (hasLocation) {
                                "On — real GPS distance, never uploaded."
                            } else {
                                "Off — distance will be estimated and labelled simulated."
                            },
                            granted = hasLocation,
                            actionText = "Allow location",
                            onAction = {
                                locationPermission.launch(
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            }
                        )
                        if (Build.VERSION.SDK_INT >= 33) {
                            Spacer(Modifier.height(12.dp))
                            PermissionRow(
                                title = "Notifications for the live timer",
                                body = if (hasNotifications) {
                                    "On — elapsed time on your lock screen."
                                } else {
                                    "Off — the walk still records in the background."
                                },
                                granted = hasNotifications,
                                actionText = "Allow notifications",
                                onAction = {
                                    notificationPermission.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                }
                            )
                        }
                        if (permissionNote != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = permissionNote!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        PrimaryButton(
                            text = "Start walk",
                            modifier = Modifier.fillMaxWidth(),
                            icon = PawIconName.Play
                        ) {
                            summary = null
                            WalkEngine.start(context)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (hasLocation) {
                                "GPS distance is calculated on this phone only. " +
                                    "PawCoach has no internet permission."
                            } else {
                                "Starting without location is fine — the walk " +
                                    "will be labelled simulated so stats stay honest."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val recent = ui.user.walks
                    .filter { it.dogId == dog?.id }
                    .sortedByDescending { it.epochDay }
                    .take(3)
                if (recent.isNotEmpty()) {
                    item {
                        PawCard(modifier = Modifier.fillMaxWidth()) {
                            SectionTitle(title = "Recent walks")
                            Spacer(Modifier.height(10.dp))
                            recent.forEachIndexed { index, record ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PawIcon(
                                        name = PawIconName.Walk,
                                        modifier = Modifier.size(24.dp),
                                        tint = Teal
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${formatDistance(record.distanceMeters)}  •  " +
                                                formatElapsed(record.seconds),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = if (record.simulated) {
                                                "Distance estimated"
                                            } else {
                                                "GPS distance"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "+${record.points} pts",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (index < recent.lastIndex) Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }

            else -> {
                item {
                    PawCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = when {
                                    walk.paused -> "Paused — take your time"
                                    walk.simulated -> "Walking · distance estimated (no GPS)"
                                    else -> "Walking · GPS recording"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (walk.simulated && !walk.paused) Coral else Teal,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(14.dp))
                            ProgressRing(
                                progress = ((walk.seconds % 3600) / 3600f),
                                size = 196.dp,
                                stroke = 14.dp,
                                centerTop = formatElapsed(walk.seconds),
                                centerBottom = formatDistance(walk.distanceMeters)
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StatPill(
                                    icon = PawIconName.Timer,
                                    value = paceLabel(walk.seconds, walk.distanceMeters),
                                    label = "pace / km",
                                    modifier = Modifier.weight(1f)
                                )
                                StatPill(
                                    icon = PawIconName.Star,
                                    value = "+${Logic.walkPoints(walk.seconds, walk.distanceMeters)}",
                                    label = "points so far",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ToiletButton(
                            label = "Pee",
                            count = walk.pee,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                WalkEngine.addPee()
                                haptics.performHapticFeedback(
                                    HapticFeedbackType.TextHandleMove
                                )
                            }
                        )
                        ToiletButton(
                            label = "Poo",
                            count = walk.poo,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                WalkEngine.addPoo()
                                haptics.performHapticFeedback(
                                    HapticFeedbackType.TextHandleMove
                                )
                            }
                        )
                    }
                }
                item {
                    Column {
                        if (walk.paused) {
                            PrimaryButton(
                                text = "Resume walk",
                                modifier = Modifier.fillMaxWidth(),
                                icon = PawIconName.Play
                            ) { WalkEngine.resume(context) }
                        } else {
                            SecondaryButton(
                                text = "Pause",
                                modifier = Modifier.fillMaxWidth()
                            ) { WalkEngine.pause(context) }
                        }
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton(
                            text = "Finish walk",
                            modifier = Modifier.fillMaxWidth(),
                            icon = PawIconName.Check
                        ) {
                            if (walk.seconds < 30) {
                                showFinishConfirm = true
                            } else {
                                finishAndSave()
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Leaving this screen is fine — the walk keeps " +
                                "recording in the background until you finish it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showFinishConfirm) {
        AlertDialog(
            onDismissRequest = { showFinishConfirm = false },
            title = { Text("Finish this walk?") },
            text = {
                Text(
                    "It's only been ${formatElapsed(walk.seconds)}. " +
                        "Save it anyway, or discard and keep going?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showFinishConfirm = false
                    finishAndSave()
                }) { Text("Save walk") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showFinishConfirm = false
                        WalkEngine.finish(context)
                        back()
                    }) { Text("Discard") }
                    TextButton(onClick = { showFinishConfirm = false }) {
                        Text("Keep walking")
                    }
                }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    body: String,
    granted: Boolean,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PawIcon(
            name = if (granted) PawIconName.Check else PawIconName.Bell,
            modifier = Modifier.size(26.dp),
            tint = if (granted) Teal else Amber
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!granted) {
            Spacer(Modifier.width(10.dp))
            SecondaryButton(text = actionText, onClick = onAction)
        }
    }
}

@Composable
private fun ToiletButton(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    PawCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$label  •  tap to log",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun vibrateShort(context: Context) {
    try {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (vibrator.hasVibrator()) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    } catch (_: Exception) {
        // Haptics are decoration; never break the click over them.
    }
}

private fun formatElapsed(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s)
    else String.format("%02d:%02d", m, s)
}

private fun formatDistance(meters: Int): String =
    if (meters >= 1_000) String.format("%.2f km", meters / 1_000.0) else "$meters m"

private fun paceLabel(seconds: Int, meters: Int): String {
    if (meters < 50 || seconds <= 0) return "—"
    val secondsPerKm = seconds * 1_000 / meters
    return String.format("%d:%02d", secondsPerKm / 60, secondsPerKm % 60)
}
