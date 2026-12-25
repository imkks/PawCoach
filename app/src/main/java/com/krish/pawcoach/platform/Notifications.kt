package com.krish.pawcoach.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.krish.pawcoach.data.Reminder
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Local care reminders via WorkManager — fully offline, no push service.
 *
 * A reminder fires at 09:00 local time on its due day. A reminder that is
 * already due (today, or overdue) fires about a minute after scheduling so
 * the user still gets a nudge instead of silence.
 *
 * Both an object API ([PawNotifications]) and top-level delegating functions
 * are provided; call whichever reads better at the call site.
 */
object PawNotifications {

    const val CHANNEL_ID = "paw_reminders"
    private const val WORK_PREFIX = "reminder_"

    private const val KEY_ID = "reminder_id"
    private const val KEY_TITLE = "reminder_title"
    private const val KEY_TYPE = "reminder_type"

    /** Creates the reminder notification channel (idempotent). */
    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Care reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Vaccinations, vet visits, grooming and other care for your dog"
        }
        manager.createNotificationChannel(channel)
    }

    /** Schedules (or replaces) the local notification for [reminder]. */
    fun scheduleReminder(context: Context, reminder: Reminder) {
        ensureChannel(context)
        val delayMs = delayUntilDue(reminder.dueEpochDay)
        val input = Data.Builder()
            .putString(KEY_ID, reminder.id)
            .putString(KEY_TITLE, reminder.title)
            .putString(KEY_TYPE, reminder.type)
            .build()
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .addTag(WORK_PREFIX + reminder.id)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            WORK_PREFIX + reminder.id,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    /** Cancels a previously scheduled reminder notification. */
    fun cancelReminder(context: Context, id: String) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(WORK_PREFIX + id)
    }

    /** 09:00 on the due day, or ~1 minute from now if that is already past. */
    private fun delayUntilDue(dueEpochDay: Long): Long {
        val now = System.currentTimeMillis()
        val dueAt = LocalDate.ofEpochDay(dueEpochDay)
            .atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        return maxOf(dueAt - now, TimeUnit.MINUTES.toMillis(1))
    }

    internal fun postReminder(context: Context, id: String, title: String, type: String) {
        ensureChannel(context)
        // On Android 13+ the user may not have granted notification permission;
        // posting would silently no-op, so check first and bail quietly.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                id.hashCode(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val body = when (type.lowercase()) {
            "vet" -> "Time to book or head to the vet."
            "vaccine", "vaccination" -> "A vaccination is due — check the date with your vet."
            "grooming" -> "Grooming day. Brush, bath and a quick nail check."
            "medication", "medicine" -> "Medication is due now."
            "training" -> "A short training session today keeps the streak alive."
            else -> "A care task for your dog is due today."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title.ifBlank { "Care reminder" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
            .build()
        try {
            NotificationManagerCompat.from(context)
                .notify(id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and post — nothing to do.
        }
    }
}

/** Worker that posts one reminder notification when its delay elapses. */
class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        val id = inputData.getString("reminder_id") ?: return Result.success()
        val title = inputData.getString("reminder_title") ?: "Care reminder"
        val type = inputData.getString("reminder_type") ?: "care"
        PawNotifications.postReminder(applicationContext, id, title, type)
        return Result.success()
    }
}

// ---- Top-level delegating API (per build contract) -------------------------

fun ensureChannel(context: Context) = PawNotifications.ensureChannel(context)

fun scheduleReminder(context: Context, reminder: Reminder) =
    PawNotifications.scheduleReminder(context, reminder)

fun cancelReminder(context: Context, id: String) =
    PawNotifications.cancelReminder(context, id)
