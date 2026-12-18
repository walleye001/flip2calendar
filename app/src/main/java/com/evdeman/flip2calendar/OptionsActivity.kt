package com.evdeman.flip2calendar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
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
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private var daysAhead = DEFAULT_DAYS_AHEAD

    override fun onCreate(savedInstanceState: Bundle?) {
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
        btnConfigureGoogle.setOnClickListener {
            SetupActivity.start(this)
        }
        btnCheckUpdates.setOnClickListener { checkForUpdate() }

        // Load current settings
        val prefs = getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        switchHolidays.isChecked = prefs.getBoolean(KEY_SHOW_HOLIDAYS, false)
        switchHideFuture.isChecked = prefs.getBoolean(KEY_HIDE_FUTURE, false)
        daysAhead = prefs.getInt(KEY_DAYS_AHEAD, DEFAULT_DAYS_AHEAD)
        tvDaysCount.text = daysAhead.toString()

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

        btnSave.setOnClickListener {
            prefs.edit()
                .putBoolean(KEY_SHOW_HOLIDAYS, switchHolidays.isChecked)
                .putBoolean(KEY_HIDE_FUTURE, switchHideFuture.isChecked)
                .putInt(KEY_DAYS_AHEAD, daysAhead)
                .apply()
            setResult(RESULT_OK)
            finish()
        }

        btnCancel.setOnClickListener {
            finish()
        }
    }

    private fun checkForUpdate() {
        if (BuildConfig.FORK_RELEASE_TAG.contains("-beta")) {
            tvUpdateStatus.text = "Beta build: check releases manually for updates"
            return
        }
        tvUpdateStatus.text = "Checking for updates..."
        scope.launch {
            try {
                val release = withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url("https://api.github.com/repos/walleye001/flip2calendar/releases/latest")
                        .header("Accept", "application/vnd.github+json")
                        .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw Exception("GitHub returned HTTP ${response.code}")
                        JSONObject(response.body?.string() ?: throw Exception("Empty GitHub response"))
                    }
                }
                val tag = release.optString("tag_name")
                val apk = release.optJSONArray("assets")?.let { assets ->
                    (0 until assets.length()).asSequence()
                        .map { assets.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                }
                val url = apk?.optString("browser_download_url")
                if (tag.isEmpty() || url.isNullOrEmpty()) throw Exception("Latest release has no APK asset")
                if (tag == BuildConfig.FORK_RELEASE_TAG) {
                    tvUpdateStatus.text = "This fork is already at $tag"
                    return@launch
                }
                androidx.appcompat.app.AlertDialog.Builder(this@OptionsActivity)
                    .setTitle("Update available")
                    .setMessage("$tag is available. Download and open the Android installer?")
                    .setPositiveButton("Download") { _, _ -> downloadAndInstall(url) }
                    .setNegativeButton("Not now", null)
                    .create().showWithDpadFocusHighlight()
            } catch (e: Exception) {
                tvUpdateStatus.text = "Update check failed: ${e.message}"
            }
        }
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