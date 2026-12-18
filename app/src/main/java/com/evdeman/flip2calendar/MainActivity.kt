package com.evdeman.flip2calendar

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.time.ZonedDateTime
import java.time.LocalDate
import java.time.YearMonth
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.*

// --- HTTP helpers -----------------------------------------------------
// Centralizes connection handling so every caller gets:
//   1) a guaranteed conn.disconnect() (success or failure)
//   2) the real response body on error (conn.errorStream), not just a
//      generic IOException message
//   3) a typed HttpException carrying the real status code, so callers
//      can check `e.code == 401` instead of string-matching e.message

private class HttpException(val code: Int, val body: String) : Exception("HTTP $code: $body")

private fun HttpURLConnection.readResponseOrThrow(): String {
    try {
        val code = responseCode
        val stream = if (code in 200..299) inputStream else errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) throw HttpException(code, text)
        return text
    } finally {
        disconnect()
    }
}

private fun httpGet(url: URL, accessToken: String): String {
    val conn = url.openConnection() as HttpURLConnection
    conn.setRequestProperty("Authorization", "Bearer $accessToken")
    return conn.readResponseOrThrow()
}

private fun httpPostForm(url: URL, body: String): String {
    val conn = url.openConnection() as HttpURLConnection
    conn.requestMethod = "POST"
    conn.doOutput = true
    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
    return conn.readResponseOrThrow()
}

data class CalendarInfo(
    val id: String,
    val name: String,
    val color: Int?,
    val isReadOnly: Boolean
)

internal fun googleCalendarColor(item: JSONObject): Int? {
    val colorHex = if (item.isNull("backgroundColor")) null
        else item.optString("backgroundColor").takeIf { it.isNotBlank() }
    return colorHex?.let {
        try {
            Color.parseColor(it)
        } catch (e: IllegalArgumentException) {
            android.util.Log.w("Flip2Cal", "Invalid Google calendar color", e)
            null
        }
    }
}

enum class CalendarSource { GOOGLE, LOCAL, ICAL, OTHER }

data class CalendarEvent(
    val title: String,
    val startTime: String,
    val endTime: String,
    val isAllDay: Boolean,
    val calendarName: String,
    val calendarColor: Int?,
    val isHoliday: Boolean,
    val dateKey: String,
    val eventId: String = "",
    val calendarId: String = "",
    val isRecurring: Boolean = false,
    val location: String = "",
    val description: String = "",
    val isReadOnly: Boolean = false,
    val startMillis: Long? = null,
    val endMillis: Long? = null,
    val allDayEndDate: String? = null,
    val reminderMillis: List<Long>? = null,
    val unsupportedAlarm: Boolean = false,
    val seriesId: String = "",
    val tag: String = "",
    val source: CalendarSource = CalendarSource.OTHER,
    val markerCalendarId: String? = null
)

internal fun visibleCalendarEvents(
    local: List<CalendarEvent>, remote: List<CalendarEvent>, google: List<CalendarEvent>,
    showIcal: Boolean, showGoogle: Boolean
): List<CalendarEvent> = buildList {
    addAll(local)
    if (showIcal) addAll(remote)
    if (showGoogle) addAll(google)
}

internal fun orderCalendarEvents(events: List<CalendarEvent>): List<CalendarEvent> =
    events.sortedWith(compareBy<CalendarEvent> { it.dateKey }.thenBy { if (it.isAllDay) 0 else 1 })

sealed class ListItem {
    data class DateHeader(val label: String) : ListItem()
    data class Event(val event: CalendarEvent) : ListItem()
}

internal fun initialEventPosition(items: List<ListItem>, today: String): Int {
    val upcoming = items.indexOfFirst { it is ListItem.Event && it.event.dateKey >= today }
    return if (upcoming >= 0) upcoming else items.indexOfLast { it is ListItem.Event }
}

internal fun historyWindowStart(now: ZonedDateTime, days: Int = CalendarSettings.DEFAULT_HISTORY_DAYS) =
    now.toLocalDate().minusDays(days.toLong()).atStartOfDay(now.zone).toInstant()

internal fun monthCells(month: YearMonth, firstDay: DayOfWeek): List<LocalDate?> {
    val start = month.atDay(1)
    val offset = (start.dayOfWeek.value - firstDay.value + 7) % 7
    return List(42) { index -> (index - offset + 1).takeIf { it in 1..month.lengthOfMonth() }?.let(month::atDay) }
}

class MainActivity : AppCompatActivity() {
    companion object {
        const val REDIRECT_URI = "http://localhost"
        const val SCOPE = "https://www.googleapis.com/auth/calendar"
        const val PREFS_NAME = "flip2cal_prefs"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_SHOW_HOLIDAYS = "show_holidays"
        const val KEY_CLIENT_ID = "client_id"
        const val KEY_CLIENT_SECRET = "client_secret"
        const val KEY_HIDE_FUTURE = "hide_future"
        const val KEY_DAYS_AHEAD = "days_ahead"
        const val DEFAULT_DAYS_AHEAD = 7

        fun getClientId(context: android.content.Context): String {
            val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            return prefs.getString(KEY_CLIENT_ID, "") ?: ""
        }

        fun getClientSecret(context: android.content.Context): String {
            val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            return prefs.getString(KEY_CLIENT_SECRET, "") ?: ""
        }
    }

    private lateinit var listView: ListView
    private lateinit var tvStatus: TextView
    private lateinit var prefs: SharedPreferences
    private lateinit var tvDayView: TextView
    private lateinit var tvMonthView: TextView
    private lateinit var tvWeekView: TextView
    private lateinit var tvOptions: TextView
    private lateinit var dayPanel: View
    private lateinit var weekStrip: LinearLayout
    private lateinit var softKeys: SoftKeyBar
    private lateinit var monthPanel: View
    private lateinit var monthGrid: GridView
    private lateinit var monthLabel: TextView
    private lateinit var monthWeekdays: LinearLayout
    private lateinit var exporter: IcsExportController
    private lateinit var markerColors: CalendarMarkerColors
    private enum class CalendarView { DAY, WEEK, MONTH, AGENDA }
    private var viewMode = CalendarView.DAY
    private val monthMode get() = viewMode == CalendarView.MONTH
    private var displayedMonth = YearMonth.now()
    private var selectedDay = LocalDate.now()
    private var googleLoadGeneration = 0
    private var googleEvents = mutableListOf<CalendarEvent>()
    private var remoteEvents = mutableListOf<CalendarEvent>()
    private var localEvents = mutableListOf<CalendarEvent>()
    private var localLoadGeneration = 0
    private var remoteLoadGeneration = 0
    private var userNavigated = false
    private var lastSelectedEvent: CalendarEvent? = null
    private var displayedDay: String? = null
    private var firstResume = true
    private var maintainDayFocus = false
    private val feedCacheListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key?.startsWith(IcsFeedRepository.CACHE_PREFIX) == true) {
            loadRemoteFeeds(refresh = false, fetchIfMissing = false)
        }
    }

    private val optionsLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val openAgenda = result.data?.getBooleanExtra(OptionsActivity.OPEN_AGENDA, false) == true
            if (result.data?.getBooleanExtra(CalendarSettings.KEY_THEME, false) == true) {
                if (openAgenda) intent.putExtra(OptionsActivity.OPEN_AGENDA, true)
                recreate()
                return@registerForActivityResult
            }
            if (openAgenda) selectView(CalendarView.AGENDA)
            combineEvents()
            renderEvents()
            val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null)
            if (accessToken != null) {
                fetchCalendarEvents(accessToken)
            }
            loadRemoteFeeds(refresh = true)
        }
    }

    private var allEvents = mutableListOf<CalendarEvent>()
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    override fun onCreate(savedInstanceState: Bundle?) {
        CalendarSettings.applyTheme(this)
        super.onCreate(savedInstanceState)
        exporter = IcsExportController(this) { loadLocalEvents() }

        val storedClientId = getClientId(this)
        val repository = IcsFeedRepository(this)

        setContentView(R.layout.activity_main)
        markerColors = CalendarMarkerColors(this)
        installDpadFocusHighlight()
        listView = findViewById(R.id.listView)
        listView.itemsCanFocus = false
        listView.choiceMode = ListView.CHOICE_MODE_SINGLE
        tvStatus = findViewById(R.id.tvStatus)
        dayPanel = findViewById(R.id.dayPanel)
        weekStrip = findViewById(R.id.weekStrip)
        tvDayView = findViewById(R.id.tvDayView)
        tvMonthView = findViewById(R.id.tvMonthView)
        tvWeekView = findViewById(R.id.tvWeekView)
        tvOptions = findViewById(R.id.tvOptions)
        softKeys = SoftKeyBar(this)
        softKeys.set("+New", { newEvent() }, "Week", { cycleView() })
        monthPanel = findViewById(R.id.monthPanel)
        monthGrid = findViewById(R.id.monthGrid)
        monthLabel = findViewById(R.id.tvMonth)
        monthWeekdays = findViewById(R.id.monthWeekdays)
        monthGrid.onItemClickListener = android.widget.AdapterView.OnItemClickListener { parent, _, position, _ ->
            val date = parent.getItemAtPosition(position) as? LocalDate ?: return@OnItemClickListener
            selectedDay = date
            selectView(CalendarView.DAY)
        }
        monthGrid.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (monthMode && bottom - top != oldBottom - oldTop) updateMonthGrid()
        }
        tvDayView.setOnClickListener { selectView(CalendarView.DAY) }
        tvMonthView.setOnClickListener { selectView(CalendarView.MONTH) }
        tvWeekView.setOnClickListener { selectView(CalendarView.WEEK) }
        findViewById<Button>(R.id.btnPreviousDay).setOnClickListener { changeDay(-1) }
        findViewById<Button>(R.id.btnNextDay).setOnClickListener { changeDay(1) }
        findViewById<Button>(R.id.btnPreviousMonth).setOnClickListener { changeMonth(-1) }
        findViewById<Button>(R.id.btnNextMonth).setOnClickListener { changeMonth(1) }
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        findViewById<View>(R.id.mainTitle).visibility = View.GONE
        updateTitle()

        tvOptions.setOnClickListener {
            optionsLauncher.launch(Intent(this, OptionsActivity::class.java))
        }
        val openAgenda = intent.getBooleanExtra(OptionsActivity.OPEN_AGENDA, false)
        intent.removeExtra(OptionsActivity.OPEN_AGENDA)
        if (openAgenda || prefs.getBoolean(CalendarSettings.KEY_DEFAULT_AGENDA, false)) {
            selectView(CalendarView.AGENDA)
        } else dayPanel.requestFocus()
        getSharedPreferences(IcsFeedRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(feedCacheListener)
        IcsFeedRefreshService.updateSchedule(this)
        IcsFeedReminderScheduler.enqueueAll(this)
        try {
            LocalReminders.updateSchedule(this)
            LocalReminders.enqueue(this)
        } catch (e: Exception) {
            android.util.Log.e("LocalReminders", "Could not set up local reminders", e)
            Toast.makeText(this, "Could not schedule local reminders", Toast.LENGTH_LONG).show()
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        }

        loadRemoteFeeds(refresh = repository.feeds().isEmpty() == false)

        // Handle OAuth redirect if app was launched fresh from browser
        val code = intent?.data?.getQueryParameter("code")
        if (code != null) {
            scope.launch {
                delay(500)
                exchangeCodeForToken(code)
            }
        } else {
            val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null)
            if (accessToken == null && storedClientId.isNotEmpty()) {
                startOAuth()
            } else if (accessToken != null) {
                fetchCalendarEvents(accessToken)
            }
        }
    }

    private fun updateTitle() {
        findViewById<TextView>(R.id.tvTitle).text =
            SimpleDateFormat("EEE, MMM d", Locale.US).format(Date())
    }

    private fun startOAuth() {
        tvStatus.text = "Opening browser for Google sign-in..."
        val authUrl = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth")
            .buildUpon()
            .appendQueryParameter("client_id", getClientId(this))
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPE)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .build()
        startActivity(Intent(Intent.ACTION_VIEW, authUrl))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val code = intent.data?.getQueryParameter("code")
        if (code != null) {
            // Small delay to ensure activity is fully resumed
            scope.launch {
                delay(500)
                exchangeCodeForToken(code)
            }
        }
    }

    private fun exchangeCodeForToken(code: String) {
        tvStatus.text = "Authenticating..."
        scope.launch {
            try {
                val token = withContext(Dispatchers.IO) {
                    val body = "code=${Uri.encode(code)}" +
                            "&client_id=${Uri.encode(getClientId(this@MainActivity))}" +
                            "&client_secret=${Uri.encode(getClientSecret(this@MainActivity))}" +
                            "&redirect_uri=${Uri.encode(REDIRECT_URI)}" +
                            "&grant_type=authorization_code"
                    val response = httpPostForm(URL("https://oauth2.googleapis.com/token"), body)
                    JSONObject(response)
                }
                val accessToken = token.getString("access_token")
                val refreshToken = token.optString("refresh_token")
                prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, accessToken)
                    .putString(KEY_REFRESH_TOKEN, refreshToken)
                    .apply()
                fetchCalendarEvents(accessToken)
            } catch (e: Exception) {
                tvStatus.text = "Auth failed: ${e.message}"
                Toast.makeText(this@MainActivity, "Auth error: ${e.message}", Toast.LENGTH_LONG)
                    .show()
            }
        }
    }

    private fun fetchCalendarEvents(accessToken: String) {
        val generation = ++googleLoadGeneration
        val (rangeStart, rangeEnd) = viewRange()
        tvStatus.text = "Fetching calendars..."
        scope.launch {
            try {
                val events = withContext(Dispatchers.IO) {
                    val calendars = getCalendarList(accessToken)
                    val eventsList = mutableListOf<CalendarEvent>()
                    val zone = java.time.ZoneId.systemDefault()
                    val timeMin = rangeStart.atStartOfDay(zone).toInstant().toString()
                    val timeMax = rangeEnd.plusDays(1).atStartOfDay(zone).toInstant().toString()

                    for (calendar in calendars) {
                        val calId = calendar.id
                        val calName = calendar.name
                        val calColor = calendar.color
                        val isReadOnly = calendar.isReadOnly
                        val isHoliday = calName.contains("Holiday", ignoreCase = true)

                        // Per-calendar try/catch: one bad/inaccessible calendar
                        // should not blank out every other calendar's events.
                        // A 401 is the exception - that means the *token* is
                        // bad, not just this calendar, so it's rethrown to be
                        // handled by the outer catch (which triggers refresh).
                        try {
                            val eventsUrl =
                                "https://www.googleapis.com/calendar/v3/calendars/" +
                                        "${Uri.encode(calId)}/events" +
                                        "?timeMin=$timeMin&timeMax=$timeMax" +
                                        "&singleEvents=true&orderBy=startTime&maxResults=300"
                            var pageToken: String? = null
                            val items = mutableListOf<JSONObject>()
                            do {
                                val pageUrl = eventsUrl + (pageToken?.let { "&pageToken=${Uri.encode(it)}" } ?: "")
                                val json = JSONObject(httpGet(URL(pageUrl), accessToken))
                                val page = json.optJSONArray("items") ?: org.json.JSONArray()
                                for (i in 0 until page.length()) items.add(page.getJSONObject(i))
                                pageToken = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
                            } while (pageToken != null)
                            for (item in items) {
                                val summary = item.optString("summary", "(No title)")
                                val start = item.optJSONObject("start")
                                val end2 = item.optJSONObject("end")
                                // All-day events carry a "date" field instead of
                                // "dateTime" - this used to be checked twice
                                // (start?.has("date") == true && start.has("date")),
                                // which is redundant and not the same as verifying
                                // it's NOT a timed event.
                                val isAllDay = start?.has("date") == true
                                val startStr = if (isAllDay) {
                                    start?.optString("date") ?: ""
                                } else {
                                    start?.optString("dateTime") ?: ""
                                }
                                val endStr = end2?.optString("dateTime")
                                    ?: end2?.optString("date") ?: ""
                                val dateKey = if (isAllDay) startStr else if (startStr.length >= 10) startStr.substring(0, 10) else ""
                                android.util.Log.d("Flip2Cal", "Event: $summary dateKey: $dateKey startStr: $startStr isAllDay: $isAllDay")
                                val startFormatted = formatTime(startStr, isAllDay)
                                val endFormatted = formatTime(endStr, isAllDay)
                                val eventId = item.optString("id", "")
                                val isRecurring = item.has("recurringEventId") || item.has("recurrence")
                                val location = item.optString("location", "")
                                val description = item.optString("description", "")
                                eventsList.add(
                                    CalendarEvent(
                                        title = summary,
                                        startTime = startFormatted,
                                        endTime = endFormatted,
                                        isAllDay = isAllDay,
                                        calendarName = calName,
                                        calendarColor = calColor,
                                        isHoliday = isHoliday,
                                        dateKey = dateKey,
                                        eventId = eventId,
                                        calendarId = calId,
                                        source = CalendarSource.GOOGLE,
                                        isRecurring = isRecurring,
                                        location = location,
                                        description = description,
                                        isReadOnly = isReadOnly,
                                        startMillis = if (isAllDay) null else googleInstant(start),
                                        endMillis = if (isAllDay) null else googleInstant(end2),
                                        allDayEndDate = if (isAllDay) endStr else null,
                                        tag = item.optJSONObject("extendedProperties")?.optJSONObject("private")
                                            ?.optString("flip2calendar_tag", "") ?: ""
                                    )
                                )
                            }
                        } catch (e: HttpException) {
                            if (e.code == 401) throw e
                            android.util.Log.d("Flip2Cal", "Skipping calendar '$calName' (HTTP ${e.code}): ${e.body}")
                        } catch (e: Exception) {
                            android.util.Log.d("Flip2Cal", "Skipping calendar '$calName': ${e.message}")
                        }
                    }
                    eventsList.sortedWith(compareBy { it.dateKey })
                }
                if (generation != googleLoadGeneration) return@launch
                android.util.Log.d("Flip2Cal", "Total events fetched: ${events.size}")
                googleEvents.clear()
                googleEvents.addAll(events)
                combineEvents()
                tvStatus.visibility = View.GONE
                renderEvents()

                // Only reschedule reminders once per hour
                val lastScheduled = prefs.getLong("last_scheduled", 0)
                val oneHour = 60 * 60 * 1000L
                if (System.currentTimeMillis() - lastScheduled > oneHour) {
                    prefs.edit().putLong("last_scheduled", System.currentTimeMillis()).apply()
                    scheduleReminders()
                }
            } catch (e: Exception) {
                if (generation != googleLoadGeneration) return@launch
                android.util.Log.d("Flip2Cal", "Fetch error: ${e.message}")
                // Check the real HTTP status code instead of string-matching
                // e.message for "401" - IOException text isn't guaranteed to
                // contain the status code.
                if (e is HttpException && e.code == 401) {
                    refreshToken()
                } else {
                    tvStatus.text = "Error: ${e.message}"
                }
            }
        }
    }

    private fun refreshToken() {
        val refreshTokenValue = prefs.getString(KEY_REFRESH_TOKEN, null) ?: run {
            prefs.edit().remove(KEY_ACCESS_TOKEN).apply()
            startOAuth()
            return
        }
        scope.launch {
            try {
                val token = withContext(Dispatchers.IO) {
                    val body = "refresh_token=${Uri.encode(refreshTokenValue)}" +
                            "&client_id=${Uri.encode(getClientId(this@MainActivity))}" +
                            "&client_secret=${Uri.encode(getClientSecret(this@MainActivity))}" +
                            "&grant_type=refresh_token"
                    val response = httpPostForm(URL("https://oauth2.googleapis.com/token"), body)
                    JSONObject(response)
                }
                val newAccessToken = token.getString("access_token")
                prefs.edit().putString(KEY_ACCESS_TOKEN, newAccessToken).apply()
                fetchCalendarEvents(newAccessToken)
            } catch (e: Exception) {
                prefs.edit().remove(KEY_ACCESS_TOKEN).apply()
                startOAuth()
            }
        }
    }

    private fun loadRemoteFeeds(refresh: Boolean, fetchIfMissing: Boolean = true) {
        val generation = ++remoteLoadGeneration
        val (rangeStart, rangeEnd) = viewRange()
        scope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val repository = IcsFeedRepository(this@MainActivity)
                    buildList {
                        repository.feeds().filter { it.enabled }.forEach { feed ->
                            val ics = try {
                                if (refresh) repository.refresh(feed)
                                else repository.cached(feed.id)
                                    ?: if (fetchIfMissing) repository.refresh(feed) else null
                            } catch (e: Exception) {
                                android.util.Log.w("Flip2Cal", "Feed ${feed.name} refresh failed: ${e.message}")
                                repository.cached(feed.id)
                            }
                            if (ics != null) addAll(
                                IcsParser.parse(ics, feed.name, rangeStart = rangeStart, rangeEnd = rangeEnd)
                                    .map { it.copy(markerCalendarId = feed.id) }
                            )
                        }
                    }
                }
                if (generation != remoteLoadGeneration) return@launch
                remoteEvents.clear()
                remoteEvents.addAll(parsed)
                combineEvents()
                if (allEvents.isNotEmpty()) tvStatus.visibility = View.GONE
                renderEvents()
            } catch (e: Exception) {
                if (generation != remoteLoadGeneration) return@launch
                tvStatus.visibility = View.VISIBLE
                tvStatus.text = "Remote feed error: ${e.message}"
            }
        }
    }

    private fun getCalendarList(accessToken: String): List<CalendarInfo> {
        val response = httpGet(
            URL("https://www.googleapis.com/calendar/v3/users/me/calendarList"),
            accessToken
        )
        val json = JSONObject(response)
        val items = json.optJSONArray("items") ?: return emptyList()
        val result = mutableListOf<CalendarInfo>()
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val id = item.getString("id")
            val name = item.optString("summary", "Unknown")
            val color = googleCalendarColor(item)
            // "reader" and "freeBusyReader" are both non-writable access
            // roles - previously only "reader" was treated as read-only, so
            // freeBusyReader calendars would appear editable and fail on save.
            val accessRole = item.optString("accessRole", "")
            val isReadOnly = accessRole == "reader" || accessRole == "freeBusyReader"
            result.add(CalendarInfo(id, name, color, isReadOnly))
        }
        return result
    }

    private fun formatTime(dateTimeStr: String, isAllDay: Boolean): String {
        if (isAllDay) return "All day"
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
            val date = sdf.parse(dateTimeStr) ?: return dateTimeStr
            SimpleDateFormat("h:mm a", Locale.US).format(date)
        } catch (e: Exception) {
            dateTimeStr
        }
    }

    private fun googleInstant(value: JSONObject?): Long? {
        if (value == null || !value.has("dateTime")) return null
        val text = value.optString("dateTime")
        return try {
            java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli()
        } catch (_: java.time.format.DateTimeParseException) {
            try {
                java.time.LocalDateTime.parse(text).atZone(
                    java.time.ZoneId.of(value.optString("timeZone", java.time.ZoneId.systemDefault().id))
                ).toInstant().toEpochMilli()
            } catch (e: java.time.DateTimeException) {
                android.util.Log.w("CalendarExport", "Invalid Google event date", e)
                null
            }
        }
    }

    private fun viewRange(): Pair<LocalDate, LocalDate> {
        return when (viewMode) {
            CalendarView.MONTH -> displayedMonth.atDay(1) to displayedMonth.atEndOfMonth()
            CalendarView.DAY -> selectedDay to selectedDay
            CalendarView.WEEK -> weekStart() to weekStart().plusDays(6)
            CalendarView.AGENDA -> LocalDate.now().minusDays(CalendarSettings.historyDays(this).toLong()) to LocalDate.now().plusDays(60)
        }
    }

    private fun weekStart(): LocalDate {
        val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val offset = (selectedDay.dayOfWeek.value - first.value + 7) % 7
        return selectedDay.minusDays(offset.toLong())
    }

    private fun selectView(view: CalendarView) {
        viewMode = view
        displayedMonth = YearMonth.from(selectedDay)
        findViewById<View>(R.id.mainTitle).visibility = View.GONE
        monthPanel.visibility = if (monthMode) View.VISIBLE else View.GONE
        listView.visibility = if (monthMode) View.GONE else View.VISIBLE
        dayPanel.visibility = if (view == CalendarView.DAY || view == CalendarView.WEEK) View.VISIBLE else View.GONE
        weekStrip.visibility = if (view == CalendarView.WEEK) View.VISIBLE else View.GONE
        val downTarget = when (view) {
            CalendarView.MONTH -> R.id.monthGrid
            CalendarView.AGENDA -> R.id.listView
            else -> R.id.dayPanel
        }
        listOf(tvDayView, tvMonthView, tvWeekView, tvOptions).forEach { it.nextFocusDownId = downTarget }
        listView.nextFocusUpId = if (monthMode) R.id.monthGrid else R.id.tvDayView
        softKeys.set("+New", { newEvent() }, when (view) {
            CalendarView.DAY -> "Week"
            CalendarView.WEEK -> "Month"
            CalendarView.MONTH -> "Today"
            CalendarView.AGENDA -> "Day"
        }, { cycleView() })
        userNavigated = true
        lastSelectedEvent = null
        reloadViewRange()
        if (monthMode) monthGrid.requestFocus() else if (view == CalendarView.AGENDA) listView.requestFocus() else dayPanel.requestFocus()
    }

    private fun cycleView() {
        when (viewMode) {
            CalendarView.DAY -> selectView(CalendarView.WEEK)
            CalendarView.WEEK -> selectView(CalendarView.MONTH)
            CalendarView.MONTH -> {
                selectedDay = LocalDate.now()
                selectView(CalendarView.DAY)
            }
            CalendarView.AGENDA -> selectView(CalendarView.DAY)
        }
    }

    private fun changeDay(amount: Long) {
        maintainDayFocus = listView.hasFocus() || (dayPanel.hasFocus() && maintainDayFocus)
        selectedDay = selectedDay.plusDays(amount)
        displayedMonth = YearMonth.from(selectedDay)
        lastSelectedEvent = null
        reloadViewRange()
        if (maintainDayFocus && !listView.hasFocus()) dayPanel.requestFocus()
    }

    private fun newEvent() {
        val selected = listView.selectedItem as? ListItem.Event
        val date = if (viewMode == CalendarView.AGENDA) selected?.event?.dateKey ?: todayDateStr() else selectedDay.toString()
        EventEditActivity.startForNew(this, date)
    }

    private fun reloadViewRange() {
        googleLoadGeneration++
        renderEvents()
        loadLocalEvents()
        loadRemoteFeeds(refresh = false, fetchIfMissing = false)
        prefs.getString(KEY_ACCESS_TOKEN, null)?.let(::fetchCalendarEvents)
    }

    private fun combineEvents() {
        allEvents.clear()
        allEvents.addAll(visibleCalendarEvents(localEvents, remoteEvents, googleEvents,
            prefs.getBoolean(CalendarSettings.KEY_SHOW_ICAL_EVENTS, true),
            prefs.getBoolean(CalendarSettings.KEY_SHOW_GOOGLE_EVENTS, true)))
    }

    private fun loadLocalEvents() {
        val generation = ++localLoadGeneration
        val (start, end) = viewRange()
        scope.launch {
            try {
                val events = withContext(Dispatchers.IO) {
                    localDisplayEvents(LocalCalendarStore.get(this@MainActivity), start, end)
                }
                if (generation != localLoadGeneration) return@launch
                localEvents.clear()
                localEvents.addAll(events)
                combineEvents()
                renderEvents()
            } catch (e: Exception) {
                android.util.Log.e("LocalCalendar", "Could not load local events", e)
                Toast.makeText(this@MainActivity, "Could not load local events", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun changeMonth(amount: Long) {
        displayedMonth = displayedMonth.plusMonths(amount)
        selectedDay = displayedMonth.atDay(selectedDay.dayOfMonth.coerceAtMost(displayedMonth.lengthOfMonth()))
        reloadViewRange()
    }

    private fun updateMonthGrid() {
        val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
        val cells = monthCells(displayedMonth, firstDay)
        monthLabel.text = displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
        monthWeekdays.removeAllViews()
        for (offset in 0..6) {
            val day = firstDay.plus(offset.toLong())
            monthWeekdays.addView(TextView(this).apply {
                text = day.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                gravity = android.view.Gravity.CENTER
                setTextColor(themeColor(context, R.attr.calendarTextSecondary))
                textSize = 12f
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        val showHolidays = prefs.getBoolean(OptionsActivity.KEY_SHOW_HOLIDAYS, false)
        val hideFuture = prefs.getBoolean(OptionsActivity.KEY_HIDE_FUTURE, false)
        val marked = allEvents.filter {
            (showHolidays || !it.isHoliday) && (!hideFuture || it.dateKey <= todayDateStr())
        }.map { it.dateKey }.toSet()
        val focusedDate = if (monthGrid.hasFocus()) monthGrid.selectedItem as? LocalDate else null
        monthGrid.adapter = object : BaseAdapter() {
            override fun getCount() = cells.size
            override fun getItem(position: Int) = cells[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun areAllItemsEnabled() = false
            override fun isEnabled(position: Int) = cells[position] != null
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val date = cells[position]
                return TextView(this@MainActivity).apply {
                    layoutParams = android.widget.AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        (monthGrid.height / 6).coerceAtLeast((28 * resources.displayMetrics.density).toInt())
                    )
                    gravity = android.view.Gravity.CENTER
                    textSize = 16f
                    text = if (date == null) "" else "${date.dayOfMonth}${if (date.toString() in marked) "•" else ""}"
                    setTextColor(themeColor(context, if (date == selectedDay) androidx.appcompat.R.attr.colorAccent else R.attr.calendarTextPrimary))
                }
            }
        }
        val focusedPosition = focusedDate?.let(cells::indexOf) ?: -1
        val position = if (focusedPosition >= 0) focusedPosition else cells.indexOf(selectedDay)
        if (position >= 0) monthGrid.setSelection(position)
    }

    private fun renderEvents() {
        refreshDisplayedDay()
        val previousEvent = if (userNavigated) lastSelectedEvent else null
        val previousTop = listView.selectedView?.top
        val showHolidays = prefs.getBoolean(OptionsActivity.KEY_SHOW_HOLIDAYS, false)
        val hideFuture = prefs.getBoolean(OptionsActivity.KEY_HIDE_FUTURE, false)
        val daysAhead = prefs.getInt(OptionsActivity.KEY_DAYS_AHEAD, OptionsActivity.DEFAULT_DAYS_AHEAD)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayKey = sdf.format(Date())
        val historyKey = LocalDate.now().minusDays(CalendarSettings.historyDays(this).toLong()).toString()
        val cutoffDate = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, daysAhead) }
        val cutoffKey = sdf.format(cutoffDate.time)
        val filtered = orderCalendarEvents(allEvents.filter { event ->
            if (!showHolidays && event.isHoliday) return@filter false
            if (viewMode != CalendarView.AGENDA && event.dateKey != selectedDay.toString()) return@filter false
            if (viewMode == CalendarView.AGENDA && event.dateKey < historyKey) return@filter false
            if (hideFuture && event.dateKey > todayKey) return@filter false
            if (viewMode == CalendarView.AGENDA && event.dateKey > cutoffKey) return@filter false
            true
        })
        val items = mutableListOf<ListItem>()
        var lastDate = ""
        for (event in filtered) {
            if (viewMode == CalendarView.AGENDA && event.dateKey != lastDate) {
                items.add(ListItem.DateHeader(formatDateHeader(event.dateKey)))
                lastDate = event.dateKey
            }
            items.add(ListItem.Event(event))
        }
        tvStatus.visibility = if (monthMode) View.GONE else if (viewMode != CalendarView.AGENDA) {
            if (filtered.isEmpty()) View.VISIBLE else View.GONE
        } else if (filtered.any { it.dateKey == todayKey }) View.GONE else View.VISIBLE
        if (monthMode) updateMonthGrid()
        val dateLabel = selectedDay.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        findViewById<TextView>(R.id.tvSelectedDate).text =
            if (viewMode == CalendarView.DAY && selectedDay == LocalDate.now()) "$dateLabel · TODAY" else dateLabel
        if (viewMode == CalendarView.WEEK) {
            weekStrip.removeAllViews()
            for (offset in 0..6) {
                val date = weekStart().plusDays(offset.toLong())
                weekStrip.addView(TextView(this).apply {
                    gravity = android.view.Gravity.CENTER
                    textSize = 12f
                    text = "${date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())}\n${date.dayOfMonth}${if (allEvents.any { it.dateKey == date.toString() }) "•" else ""}"
                    setTextColor(themeColor(context, if (date == selectedDay) androidx.appcompat.R.attr.colorAccent else R.attr.calendarTextPrimary))
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
        }
        if (items.isEmpty()) tvStatus.text = if (viewMode != CalendarView.AGENDA) "No events on $selectedDay" else "No events in the next $daysAhead days"
        else if (viewMode == CalendarView.AGENDA && filtered.none { it.dateKey >= todayKey }) tvStatus.text = "No upcoming events; scroll up for history"
        else if (viewMode == CalendarView.AGENDA && tvStatus.visibility == View.VISIBLE) tvStatus.text = "No events today"
        val adapter = object : ArrayAdapter<ListItem>(this, 0, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return when (val item = items[position]) {
                    is ListItem.DateHeader -> {
                        val tv = TextView(context)
                        tv.text = item.label
                        tv.setTextColor(themeColor(context, R.attr.calendarTextPrimary))
                        tv.textSize = 16f
                        tv.setPadding(12, 10, 12, 6)
                        tv.setBackgroundColor(themeColor(context, R.attr.calendarToolbarSurface))
                        tv.typeface = android.graphics.Typeface.DEFAULT_BOLD
                        tv.isFocusable = false
                        tv
                    }
                    is ListItem.Event -> {
                        val container = android.widget.LinearLayout(context)
                        container.orientation = android.widget.LinearLayout.HORIZONTAL
                        container.setPadding(16, 12, 16, 12)
                        container.isFocusable = false
                        container.isClickable = false
                        val colorBar = View(context)
                        val params = android.widget.LinearLayout.LayoutParams(6, ViewGroup.LayoutParams.MATCH_PARENT)
                        params.marginEnd = 12
                        colorBar.layoutParams = params
                        colorBar.setBackgroundColor(markerColors.colorFor(item.event))
                        val textLayout = android.widget.LinearLayout(context)
                        textLayout.orientation = android.widget.LinearLayout.VERTICAL
                        textLayout.isFocusable = false
                        val tvTitle = TextView(context)
                        tvTitle.text = EmojiTags.title(item.event.title, item.event.tag)
                        tvTitle.setTextColor(themeColor(context, R.attr.calendarTextPrimary))
                        tvTitle.textSize = 18f
                        tvTitle.isFocusable = false
                        val tvTime = TextView(context)
                        tvTime.text = if (item.event.isAllDay) "All day"
                        else "${item.event.startTime} – ${item.event.endTime}"
                        tvTime.setTextColor(themeColor(context, R.attr.calendarTextMuted))
                        tvTime.textSize = 16f
                        tvTime.isFocusable = false
                        textLayout.addView(tvTitle)
                        textLayout.addView(tvTime)
                        container.addView(colorBar)
                        container.addView(textLayout)
                        container
                    }
                }
            }

            override fun getItemViewType(position: Int): Int {
                return when (items[position]) {
                    is ListItem.DateHeader -> 0
                    is ListItem.Event -> 1
                }
            }

            override fun getViewTypeCount() = 2
            override fun isEnabled(position: Int) = items[position] is ListItem.Event
        }

        val restoreEventFocus = !monthMode && (listView.hasFocus() || (maintainDayFocus && dayPanel.hasFocus()))
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val item = items[position]
            if (item is ListItem.Event) {
                showEventDetail(item.event)
            }
        }
        listView.setOnItemSelectedListener(object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>, view: View?, position: Int, id: Long) {
                lastSelectedEvent = (parent.getItemAtPosition(position) as? ListItem.Event)?.event
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>) = Unit
        })

        val restoredPosition = if (previousEvent == null) -1 else items.indexOfFirst {
            it is ListItem.Event && it.event.calendarId == previousEvent.calendarId &&
                it.event.eventId == previousEvent.eventId && it.event.dateKey == previousEvent.dateKey
        }
        val position = if (restoredPosition >= 0) restoredPosition else if (viewMode == CalendarView.AGENDA)
            initialEventPosition(items, todayKey) else items.indexOfFirst { it is ListItem.Event }
        listView.post {
            if (listView.adapter === adapter && position >= 0) {
                val top = if (restoredPosition >= 0 && previousTop != null) previousTop
                    else if (viewMode == CalendarView.AGENDA) (32 * resources.displayMetrics.density).toInt()
                    else 0
                listView.setSelectionFromTop(position, top)
                if ((!userNavigated || restoreEventFocus) && !monthMode) listView.requestFocus()
            }
            if (listView.adapter === adapter && restoreEventFocus && position < 0) dayPanel.requestFocus()
        }
    }

    private fun formatDateHeader(dateKey: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = sdf.parse(dateKey) ?: return dateKey
            SimpleDateFormat("EEE, MMM d", Locale.US).format(date)
        } catch (e: Exception) {
            dateKey
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::softKeys.isInitialized && softKeys.dispatch(event)) return true
        if (::dayPanel.isInitialized && viewMode in listOf(CalendarView.DAY, CalendarView.WEEK) &&
            (dayPanel.hasFocus() || listView.hasFocus()) &&
            event.keyCode in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (event.action == KeyEvent.ACTION_DOWN) changeDay(if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
            return true
        }
        if (::listView.isInitialized && event.keyCode == KeyEvent.KEYCODE_STAR) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                displayedMonth = YearMonth.now()
                selectedDay = LocalDate.now()
                userNavigated = false
                lastSelectedEvent = null
                reloadViewRange()
                if (monthMode) {
                    val cells = monthCells(displayedMonth, WeekFields.of(Locale.getDefault()).firstDayOfWeek)
                    monthGrid.setSelection(cells.indexOf(selectedDay))
                    monthGrid.requestFocus()
                } else if (viewMode == CalendarView.AGENDA) listView.requestFocus() else dayPanel.requestFocus()
            }
            return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_POUND && ::tvDayView.isInitialized) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                userNavigated = true
                tvDayView.requestFocus()
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode in listOf(
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER
            )) {
            userNavigated = true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) userNavigated = true
        return super.dispatchTouchEvent(event)
    }

    private fun showEventDetail(event: CalendarEvent) {
        val msg = buildString {
            if (event.isAllDay) {
                appendLine("All day")
            } else {
                appendLine("${event.startTime} – ${event.endTime}")
            }
            if (event.location.isNotEmpty()) {
                appendLine("📍 ${event.location}")
            }
            if (event.description.isNotEmpty()) {
                appendLine()
                appendLine(event.description)
                appendLine()
            }
            appendLine(event.calendarName)
        }
        val builder = android.app.AlertDialog.Builder(this)
            .setTitle(EmojiTags.title(event.title, event.tag))
            .setMessage(msg)
            .setNeutralButton("Share") { _, _ ->
                androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Share event")
                    .setItems(arrayOf("Export .ics", "Share text")) { _, choice ->
                        if (choice == 0) {
                            if (event.calendarId.startsWith(LocalCalendarStore.PREFIX))
                                exporter.event(event.eventId, LocalDate.parse(event.dateKey))
                            else exporter.external(event)
                        } else {
                            val share = Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "${EmojiTags.title(event.title, event.tag)}\n${event.dateKey}\n$msg")
                            try {
                                startActivity(Intent.createChooser(share, "Share event"))
                            } catch (e: android.content.ActivityNotFoundException) {
                                Toast.makeText(this, "No app available to share", Toast.LENGTH_LONG).show()
                            }
                        }
                    }.setNegativeButton("Cancel", null).create().showWithDpadFocusHighlight()
            }
            .setNegativeButton("Close") { d, _ -> d.dismiss() }
        if (!event.isReadOnly) {
            builder.setPositiveButton("Edit") { d, _ ->
                d.dismiss()
                    EventEditActivity.startForEdit(
                        this,
                        event.eventId,
                        event.calendarId,
                        event.title,
                        event.dateKey,
                        event.startTime,
                        event.endTime,
                        event.isAllDay,
                        event.isRecurring,
                        event.location,
                        event.description,
                        event.tag
                    )
            }
        }
        builder.create().showWithDpadFocusHighlight()
    }

    private fun todayDateStr(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    private fun refreshDisplayedDay() {
        val today = todayDateStr()
        if (today != displayedDay) {
            displayedDay = today
            userNavigated = false
            lastSelectedEvent = null
            updateTitle()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::prefs.isInitialized) return
        refreshDisplayedDay()
        loadLocalEvents()
        loadRemoteFeeds(refresh = false, fetchIfMissing = false)
        val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null)
        if (!firstResume && accessToken != null) {
            fetchCalendarEvents(accessToken)
        }
        firstResume = false
    }

    private fun scheduleReminders() {
        val intent = Intent(this, ReminderSchedulerService::class.java)
        startForegroundService(intent)
    }

    override fun onDestroy() {
        getSharedPreferences(IcsFeedRepository.PREFS_NAME, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(feedCacheListener)
        super.onDestroy()
        scope.cancel()
    }
}