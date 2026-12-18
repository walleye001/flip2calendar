package com.evdeman.flip2calendar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class OptionsActivity : AppCompatActivity() {

    companion object {
        const val KEY_SHOW_HOLIDAYS = "show_holidays"
        const val KEY_HIDE_FUTURE = "hide_future"
        const val KEY_DAYS_AHEAD = "days_ahead"
        const val DEFAULT_DAYS_AHEAD = 7
        const val OPEN_AGENDA = "open_agenda"
    }

    private lateinit var switchHolidays: Switch
    private lateinit var switchHideFuture: Switch
    private lateinit var tvDaysCount: TextView
    private lateinit var btnDaysDown: Button
    private lateinit var btnDaysUp: Button
    private lateinit var btnSave: Button
    private lateinit var btnCancel: Button
    private lateinit var btnConfigureGoogle: Button
    private lateinit var tvUpdateStatus: TextView
    private lateinit var btnCheckUpdates: Button
    private lateinit var softKeys: SoftKeyBar
    private var currentPage = R.id.settingsHome
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private var daysAhead = DEFAULT_DAYS_AHEAD
    private var historyDays = CalendarSettings.DEFAULT_HISTORY_DAYS
    private val feedAlertChanges = mutableMapOf<String, Boolean>()

    override fun onCreate(savedInstanceState: Bundle?) {
        CalendarSettings.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_options)
        installDpadFocusHighlight()

        switchHolidays = findViewById(R.id.switchHolidays)
        switchHideFuture = findViewById(R.id.switchHideFuture)
        tvDaysCount = findViewById(R.id.tvDaysCount)
        btnDaysDown = findViewById(R.id.btnDaysDown)
        btnDaysUp = findViewById(R.id.btnDaysUp)
        btnSave = findViewById(R.id.btnSaveOptions)
        btnCancel = findViewById(R.id.btnCancelOptions)
        btnConfigureGoogle = findViewById(R.id.btnConfigureGoogle)
        tvUpdateStatus = findViewById(R.id.tvUpdateStatus)
        btnCheckUpdates = findViewById(R.id.btnCheckUpdates)
        softKeys = SoftKeyBar(this)
        softKeys.set("Back", { goBack() }, "Save", { btnSave.performClick() })
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
        findViewById<Button>(R.id.btnAgenda).setOnClickListener {
            setResult(RESULT_OK, Intent().putExtra(OPEN_AGENDA, true))
            finish()
        }
        findViewById<Button>(R.id.btnViewSettings).setOnClickListener { showPage(R.id.settingsView, "View and appearance") }
        findViewById<Button>(R.id.btnFeedSettings).setOnClickListener { showPage(R.id.settingsFeeds, "Calendars and feeds") }
        findViewById<Button>(R.id.btnConnectionSettings).setOnClickListener { showPage(R.id.settingsConnections, "Connections and updates") }
        findViewById<Button>(R.id.btnManageFeeds).setOnClickListener {
            startActivity(Intent(this, IcsFeedManagerActivity::class.java))
        }
        btnConfigureGoogle.setOnClickListener {
            SetupActivity.start(this)
        }

        btnCheckUpdates.setOnClickListener { checkForUpdate(beta = false) }
        btnCheckUpdates.setOnLongClickListener {
            checkForUpdate(beta = true)
            true
        }
        val history = findViewById<TextView>(R.id.tvHistoryCount)
        val sync = findViewById<Spinner>(R.id.spinnerSync)
        val theme = findViewById<Spinner>(R.id.spinnerTheme)
        fun setChoices(spinner: Spinner, values: List<String>) {
            spinner.adapter = ArrayAdapter(this, R.layout.spinner_item, values).apply {
                setDropDownViewResource(R.layout.spinner_item)
            }
        }
        setChoices(sync, listOf("Off", "15 minutes", "1 hour", "6 hours", "12 hours", "24 hours"))
        setChoices(theme, CalendarSettings.themeNames)
        findViewById<Button>(R.id.btnFeedAlerts).setOnClickListener { chooseFeedAlerts() }

        // Load current settings
        val prefs = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        switchHolidays.isChecked = prefs.getBoolean(KEY_SHOW_HOLIDAYS, false)
        switchHideFuture.isChecked = prefs.getBoolean(KEY_HIDE_FUTURE, false)
        daysAhead = prefs.getInt(KEY_DAYS_AHEAD, DEFAULT_DAYS_AHEAD)
        tvDaysCount.text = daysAhead.toString()
        historyDays = CalendarSettings.historyDays(this)
        history.text = historyDays.toString()
        val syncIndex = CalendarSettings.syncIntervals.indexOf(CalendarSettings.syncMinutes(this))
        if (syncIndex < 0) {
            Toast.makeText(this, "Invalid saved sync interval; select a new one", Toast.LENGTH_LONG).show()
        } else sync.setSelection(syncIndex)
        val oldTheme = CalendarSettings.themeIndex(this)
        theme.setSelection(oldTheme)

        btnDaysDown.setOnClickListener {
            if (daysAhead > 1) {
                daysAhead--
                tvDaysCount.text = daysAhead.toString()
            }
        }

        btnDaysUp.setOnClickListener {
            if (daysAhead < 60) {
                daysAhead++
                tvDaysCount.text = daysAhead.toString()
            }
        }
        findViewById<Button>(R.id.btnHistoryDown).setOnClickListener {
            if (historyDays > 0) history.text = (--historyDays).toString()
        }
        findViewById<Button>(R.id.btnHistoryUp).setOnClickListener {
            if (historyDays < CalendarSettings.MAX_HISTORY_DAYS) history.text = (++historyDays).toString()
        }

        btnSave.setOnClickListener {
            val selectedTheme = theme.selectedItemPosition
            prefs.edit()
                .putBoolean(KEY_SHOW_HOLIDAYS, switchHolidays.isChecked)
                .putBoolean(KEY_HIDE_FUTURE, switchHideFuture.isChecked)
                .putInt(KEY_DAYS_AHEAD, daysAhead)
                .putInt(CalendarSettings.KEY_HISTORY_DAYS, historyDays)
                .putInt(CalendarSettings.KEY_SYNC_MINUTES, CalendarSettings.syncIntervals[sync.selectedItemPosition])
                .putInt(CalendarSettings.KEY_THEME, selectedTheme)
                .apply()
            val repository = IcsFeedRepository(this)
            if (feedAlertChanges.isNotEmpty()) {
                repository.save(repository.feeds().map { feed ->
                    feedAlertChanges[feed.id]?.let { feed.copy(alertsEnabled = it) } ?: feed
                })
            }
            IcsFeedRefreshService.updateSchedule(this)
            setResult(RESULT_OK, Intent().putExtra(CalendarSettings.KEY_THEME, selectedTheme != oldTheme))
            finish()
        }

        btnCancel.setOnClickListener {
            finish()
        }
    }

    private fun showPage(id: Int, title: String) {
        currentPage = id
        listOf(R.id.settingsHome, R.id.settingsView, R.id.settingsFeeds, R.id.settingsConnections).forEach {
            findViewById<View>(it).visibility = if (it == id) View.VISIBLE else View.GONE
        }
        findViewById<TextView>(R.id.tvSettingsTitle).text = title
        findViewById<View>(id).requestFocus()
    }

    private fun goBack() {
        if (currentPage == R.id.settingsHome) finish() else showPage(R.id.settingsHome, "Settings")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        if (::softKeys.isInitialized && softKeys.dispatch(event)) true else super.dispatchKeyEvent(event)

    private fun chooseFeedAlerts() {
            val feeds = IcsFeedRepository(this).feeds()
            if (feeds.isEmpty()) {
                Toast.makeText(this, "Add a feed first", Toast.LENGTH_SHORT).show()
                return
            }
            val checked = BooleanArray(feeds.size) { feedAlertChanges[feeds[it].id] ?: feeds[it].alertsEnabled }
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Feed alerts")
                .setMultiChoiceItems(feeds.map { it.name }.toTypedArray(), checked) { _, which, enabled ->
                    checked[which] = enabled
                }
                .setPositiveButton("Done") { _, _ ->
                    feeds.forEachIndexed { index, feed -> feedAlertChanges[feed.id] = checked[index] }
                }
                .setNegativeButton("Cancel", null)
                .create().showWithDpadFocusHighlight()
        }

    private fun checkForUpdate(beta: Boolean) {
        tvUpdateStatus.text = if (beta) "Checking for beta updates..." else "Checking for updates..."
        btnCheckUpdates.isEnabled = false
        scope.launch {
            try {
                val release = withContext(Dispatchers.IO) {
                    if (beta) latestBetaRelease() else fetchRelease(
                        "https://api.github.com/repos/walleye001/flip2calendar/releases/latest"
                    )
                }
                if (release == null) {
                    tvUpdateStatus.text = "No beta releases available"
                    return@launch
                }
                val tag = release.optString("tag_name")
                val apk = release.optJSONArray("assets")?.let { assets ->
                    (0 until assets.length()).asSequence()
                        .map { assets.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                }
                val url = apk?.optString("browser_download_url")
                if (tag.isEmpty() || url.isNullOrEmpty()) throw Exception("Latest release has no APK asset")
                val current = ReleaseVersion.parse(BuildConfig.FORK_RELEASE_TAG)
                    ?: throw IllegalStateException("Cannot compare this app's version")
                val candidate = ReleaseVersion.parse(tag)
                    ?: throw IllegalStateException("Cannot compare release version $tag")
                if (candidate <= current) {
                    tvUpdateStatus.text = if (beta) "No newer beta available" else "Already up to date"
                    return@launch
                }
                androidx.appcompat.app.AlertDialog.Builder(this@OptionsActivity)
                    .setTitle(if (beta) "Beta update available" else "Update available")
                    .setMessage("$tag is available. Download and open the Android installer?")
                    .setPositiveButton("Download") { _, _ -> downloadAndInstall(url) }
                    .setNegativeButton("Not now", null)
                    .create().showWithDpadFocusHighlight()
            } catch (e: Exception) {
                tvUpdateStatus.text = "Update check failed: ${e.message}"
            } finally {
                btnCheckUpdates.isEnabled = true
            }
        }
    }

    private fun fetchRelease(url: String): JSONObject {
        val request = Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("GitHub returned HTTP ${response.code}")
            return JSONObject(response.body?.string() ?: throw IllegalStateException("Empty GitHub response"))
        }
    }

    private fun latestBetaRelease(): JSONObject? {
        var page = 1
        var latest: JSONObject? = null
        var latestVersion: ReleaseVersion? = null
        do {
            val request = Request.Builder()
                .url("https://api.github.com/repos/walleye001/flip2calendar/releases?per_page=100&page=$page")
                .header("Accept", "application/vnd.github+json").build()
            val releases = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IllegalStateException("GitHub returned HTTP ${response.code}")
                org.json.JSONArray(response.body?.string() ?: throw IllegalStateException("Empty GitHub response"))
            }
            for (index in 0 until releases.length()) {
                val candidate = releases.getJSONObject(index)
                if (!candidate.optBoolean("prerelease") || candidate.optBoolean("draft")) continue
                val tag = candidate.optString("tag_name")
                val version = ReleaseVersion.parse(tag)
                    ?: throw IllegalStateException("Cannot compare beta release version $tag")
                if (latestVersion == null || version > latestVersion) {
                    latest = candidate
                    latestVersion = version
                }
            }
            page++
        } while (releases.length() == 100)
        return latest
    }

    private fun downloadAndInstall(url: String) {
        tvUpdateStatus.text = "Downloading..."
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val dir = File(cacheDir, "updates").apply { mkdirs() }
                    val apk = File(dir, "flip2calendar-update.apk")
                    val request = Request.Builder().url(url).build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw Exception("Download failed: HTTP ${response.code}")
                        response.body?.byteStream()?.use { input ->
                            apk.outputStream().use { output -> input.copyTo(output) }
                        } ?: throw Exception("Empty APK response")
                    }
                    apk
                }
                tvUpdateStatus.text = "Download complete"
                installApk(file)
            } catch (e: Exception) {
                tvUpdateStatus.text = "Download failed: ${e.message}"
            }
        }
    }

    private fun installApk(file: File) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()) {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Allow APK installation")
                .setMessage("Android requires permission for this app to install updates. Enable installs from unknown apps, then return and download again.")
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:$packageName")))
                }
                .setNegativeButton("Cancel", null)
                .create().showWithDpadFocusHighlight()
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(Intent.createChooser(intent, "Install update"))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}