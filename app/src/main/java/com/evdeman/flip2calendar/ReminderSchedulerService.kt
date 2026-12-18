package com.evdeman.flip2calendar

import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

class ReminderSchedulerService : Service() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mutex = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ReminderReceiver.createNotificationChannel(this)
        val notification = androidx.core.app.NotificationCompat.Builder(this, ReminderReceiver.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("flip2calendar")
            .setContentText("Scheduling reminders...")
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()
        startForeground(9999, notification)
        scope.launch {
            try {
                mutex.withLock {
                    val token = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(MainActivity.KEY_ACCESS_TOKEN, null)
                    if (token != null) {
                        try {
                            scheduleReminders(token)
                        } catch (_: UnauthorizedException) {
                            scheduleReminders(refreshAccessToken())
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("GoogleReminders", "Could not schedule Google reminders", e)
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun scheduleReminders(token: String) {
        val now = Instant.now()
        val end = now.plusSeconds(60L * 24 * 60 * 60)
        val calendars = getPages("https://www.googleapis.com/calendar/v3/users/me/calendarList", token)
        val reminders = mutableListOf<ScheduledReminder>()
        for (calendar in calendars) {
            val calendarId = calendar.getString("id")
            val calendarName = calendar.optString("summary", "")
            val url = "https://www.googleapis.com/calendar/v3/calendars/${Uri.encode(calendarId)}/events" +
                "?timeMin=$now&timeMax=$end&singleEvents=true&orderBy=startTime&maxResults=300"
            for (event in getPages(url, token)) {
                val start = event.optJSONObject("start") ?: continue
                val startTime = eventStart(start) ?: continue
                val eventId = event.getString("id")
                val title = event.optString("summary", "(No title)")
                val reminderObject = event.optJSONObject("reminders")
                val values = if (reminderObject?.optBoolean("useDefault", true) != false) {
                    calendar.optJSONArray("defaultReminders")
                } else reminderObject.optJSONArray("overrides")
                for (minutes in popupMinutes(values)) {
                    val alarm = startTime.minusSeconds(minutes * 60L)
                    if (!alarm.isAfter(now)) continue
                    val key = reminderKey("$calendarId\u0000$eventId\u0000$startTime\u0000$minutes")
                    reminders.add(ScheduledReminder(key, alarm.toEpochMilli(), title, "$title • $calendarName"))
                }
            }
        }
        ReminderAlarmStore.replace(this, "google_reminder_alarms", "scheduled", "google-reminder", false,
            reminders.distinctBy { it.key })
    }

    private fun getPages(baseUrl: String, token: String): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        var page: String? = null
        do {
            val separator = if (baseUrl.contains("?")) "&" else "?"
            val url = baseUrl + (page?.let { "${separator}pageToken=${Uri.encode(it)}" } ?: "")
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("Authorization", "Bearer $token")
                val code = connection.responseCode
                if (code == 401) throw UnauthorizedException()
                if (code !in 200..299) throw IllegalStateException("Google Calendar returned HTTP $code")
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val items = json.optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) result.add(items.getJSONObject(i))
                page = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
            } finally {
                connection.disconnect()
            }
        } while (page != null)
        return result
    }

    private fun refreshAccessToken(): String {
        val prefs = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val refresh = prefs.getString(MainActivity.KEY_REFRESH_TOKEN, null)
            ?: throw IllegalStateException("Google Calendar needs authorization again")
        val body = FormBody.Builder()
            .add("refresh_token", refresh)
            .add("client_id", MainActivity.getClientId(this))
            .add("client_secret", MainActivity.getClientSecret(this))
            .add("grant_type", "refresh_token")
            .build()
        val request = Request.Builder().url("https://oauth2.googleapis.com/token").post(body).build()
        OkHttpClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("Google token refresh returned HTTP ${response.code}")
            val json = JSONObject(response.body?.string() ?: throw IllegalStateException("Empty token response"))
            return json.getString("access_token").also {
                prefs.edit().putString(MainActivity.KEY_ACCESS_TOKEN, it).apply()
            }
        }
    }

    private class UnauthorizedException : Exception()

    private fun popupMinutes(reminders: JSONArray?): List<Int> {
        if (reminders == null) return emptyList()
        return (0 until reminders.length()).map { reminders.getJSONObject(it) }
            .filter { it.optString("method") == "popup" }
            .map { it.getInt("minutes") }
    }

    private fun eventStart(start: JSONObject): Instant? {
        return try {
            if (start.has("date")) {
                LocalDate.parse(start.getString("date")).atStartOfDay(ZoneId.systemDefault()).toInstant()
            } else {
                val value = start.getString("dateTime")
                try {
                    OffsetDateTime.parse(value).toInstant()
                } catch (_: DateTimeParseException) {
                    LocalDateTime.parse(value).atZone(ZoneId.of(start.getString("timeZone"))).toInstant()
                }
            }
        } catch (e: Exception) {
            Log.w("GoogleReminders", "Skipping an event with an invalid start time", e)
            null
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
