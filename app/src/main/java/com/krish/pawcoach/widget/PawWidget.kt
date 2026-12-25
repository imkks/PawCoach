package com.krish.pawcoach.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.krish.pawcoach.R

/**
 * Home-screen widget: dog name, training streak and the next lesson.
 *
 * Data comes from SharedPreferences file "paw_widget" (written by the
 * ViewModel/coordinator whenever state changes):
 *  - "dogName"    String — e.g. "Milo"
 *  - "streak"     Int    — current day streak
 *  - "nextLesson" String — title of the next session
 *
 * Tapping the widget opens the app.
 *
 * Manifest (coordinator): receiver
 * `com.krish.pawcoach.widget.PawWidgetProvider`, exported=true, with the
 * APPWIDGET_UPDATE intent-filter and meta-data
 * `android.appwidget.provider` -> `@xml/widget_paw_info`.
 */
class PawWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    companion object {
        const val PREFS_NAME = "paw_widget"
        const val KEY_DOG_NAME = "dogName"
        const val KEY_STREAK = "streak"
        const val KEY_NEXT_LESSON = "nextLesson"

        /** Refreshes every placed widget. Call after writing the prefs above. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, PawWidgetProvider::class.java)
            )
            ids.forEach { id -> manager.updateAppWidget(id, buildViews(context)) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val dogName = prefs.getString(KEY_DOG_NAME, null)
                ?.takeIf { it.isNotBlank() } ?: "Your dog"
            val streak = prefs.getInt(KEY_STREAK, 0)
            val nextLesson = prefs.getString(KEY_NEXT_LESSON, null)
                ?.takeIf { it.isNotBlank() } ?: "Open PawCoach to start training"

            val views = RemoteViews(context.packageName, R.layout.widget_paw)
            views.setTextViewText(R.id.widget_dog, dogName)
            views.setTextViewText(
                R.id.widget_streak,
                when {
                    streak <= 0 -> "Start your streak today"
                    streak == 1 -> "1 day streak — keep it going"
                    else -> "$streak day streak — keep it going"
                }
            )
            views.setTextViewText(R.id.widget_next, "Next: $nextLesson")

            val launchIntent = context.packageManager
                .getLaunchIntentForPackage(context.packageName)
                ?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            if (launchIntent != null) {
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }
            return views
        }
    }
}
