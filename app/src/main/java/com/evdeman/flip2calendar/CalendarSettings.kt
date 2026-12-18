package com.evdeman.flip2calendar

import android.content.Context
import androidx.appcompat.app.AppCompatActivity

object CalendarSettings {
    const val KEY_HISTORY_DAYS = "history_days"
    const val DEFAULT_HISTORY_DAYS = 7
    const val MAX_HISTORY_DAYS = 365
    const val KEY_SYNC_MINUTES = "feed_sync_minutes"
    const val DEFAULT_SYNC_MINUTES = 60
    const val KEY_HIGH_CONTRAST = "high_contrast"
    val syncIntervals = listOf(0, 15, 60, 360, 720, 1440)

    fun historyDays(context: Context): Int =
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_HISTORY_DAYS, DEFAULT_HISTORY_DAYS)
            .coerceIn(0, MAX_HISTORY_DAYS)

    fun syncMinutes(context: Context): Int =
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SYNC_MINUTES, DEFAULT_SYNC_MINUTES)

    fun applyTheme(activity: AppCompatActivity) {
        val highContrast = activity.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HIGH_CONTRAST, false)
        activity.setTheme(if (highContrast) R.style.Theme_Flip2Calendar_HighContrast else R.style.Theme_Flip2Calendar)
    }
}
