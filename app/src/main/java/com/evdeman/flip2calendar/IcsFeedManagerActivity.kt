package com.evdeman.flip2calendar

import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import java.util.UUID

class IcsFeedManagerActivity : AppCompatActivity() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var repository: IcsFeedRepository
    private lateinit var list: ListView
    private lateinit var status: TextView
    private lateinit var exporter: IcsExportController
    private lateinit var softKeys: SoftKeyBar

    override fun onCreate(savedInstanceState: Bundle?) {
        CalendarSettings.applyTheme(this)
        super.onCreate(savedInstanceState)
        exporter = IcsExportController(this)
        setContentView(R.layout.activity_ics_feeds)
        installDpadFocusHighlight()
        repository = IcsFeedRepository(this)
        list = findViewById(R.id.lvFeeds)
        status = findViewById(R.id.tvFeedStatus)
        softKeys = SoftKeyBar(this)
        softKeys.set("Back", { finish() }, "Add", { findViewById<Button>(R.id.btnAddFeed).performClick() })

        findViewById<Button>(R.id.btnConfigureGoogleFromFeeds).setOnClickListener { SetupActivity.start(this) }
        findViewById<Button>(R.id.btnAddFeed).setOnClickListener { showFeedDialog(null) }
        findViewById<Button>(R.id.btnEditFeed).setOnClickListener {
            val feed = repository.feeds().getOrNull(list.selectedItemPosition)
            if (feed == null) status.text = "Select a calendar first" else showFeedDialog(feed)
        }
        findViewById<Button>(R.id.btnRefreshFeeds).setOnClickListener { refreshAll() }
        findViewById<Button>(R.id.btnLocalCalendars).setOnClickListener { showLocalCalendars() }

        // Apple-style: tapping / pressing OK toggles visibility; all enabled feeds merge into one view
        list.setOnItemClickListener { _, _, position, _ ->
            val feeds = repository.feeds()
            val feed = feeds.getOrNull(position) ?: return@setOnItemClickListener
            repository.save(feeds.map { if (it.id == feed.id) it.copy(enabled = !it.enabled) else it })
            IcsFeedRefreshService.updateSchedule(this)
            refreshList(position)
            setResult(RESULT_OK)
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            repository.feeds().getOrNull(position)?.let { showFeedDialog(it) }
            true
        }
        refreshList(0)
    }

    private fun showLocalCalendars() {
        val calendars = try {
            LocalCalendarStore.get(this).calendars()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not load device calendars: ${e.message}", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Device calendars")
            .setItems(calendars.map { it.name }.toTypedArray()) { _, index -> showLocalCalendarActions(calendars[index]) }
            .setPositiveButton("Add") { _, _ -> editLocalCalendar(null) }
            .setNegativeButton("Close", null)
            .create().showWithDpadFocusHighlight()
    }

    private fun showLocalCalendarActions(calendar: LocalCalendar) {
        val actions = if (calendar.id == LocalCalendarStore.DEFAULT_ID) arrayOf("Rename", "Export .ics")
            else arrayOf("Rename", "Export .ics", "Delete")
        AlertDialog.Builder(this).setTitle(calendar.name)
            .setItems(actions) { _, selected ->
                if (selected == 0) editLocalCalendar(calendar)
                else if (selected == 1) exporter.calendar(calendar)
                else {
                    AlertDialog.Builder(this).setTitle("Delete calendar?")
                        .setMessage("Delete ${calendar.name} and all its events?")
                        .setPositiveButton("Delete") { _, _ ->
                            try {
                                LocalCalendarStore.get(this).deleteCalendar(calendar.id)
                                LocalReminders.enqueue(this)
                                setResult(RESULT_OK)
                                showLocalCalendars()
                            } catch (e: Exception) {
                                Toast.makeText(this, "Could not delete calendar: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }.setNegativeButton("Cancel", null).create().showWithDpadFocusHighlight()
                }
            }.setNegativeButton("Back") { _, _ -> showLocalCalendars() }
            .create().showWithDpadFocusHighlight()
    }

    private fun editLocalCalendar(calendar: LocalCalendar?) {
        val name = EditText(this).apply {
            hint = "Calendar name"
            setSingleLine()
            setText(calendar?.name ?: "")
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (calendar == null) "New device calendar" else "Rename calendar")
            .setView(name).setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = name.text.toString().trim()
                if (value.isEmpty()) {
                    name.error = "Enter a name"
                    return@setOnClickListener
                }
                try {
                    val store = LocalCalendarStore.get(this)
                    if (calendar == null) store.createCalendar(value) else store.renameCalendar(calendar.id, value)
                    LocalReminders.enqueue(this)
                    setResult(RESULT_OK)
                    dialog.dismiss()
                    showLocalCalendars()
                } catch (e: Exception) {
                    Toast.makeText(this, "Could not save calendar: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.showWithDpadFocusHighlight()
    }

    private fun hostOf(url: String) = Uri.parse(url).host ?: url

    private fun refreshList(select: Int = list.selectedItemPosition) {
        val feeds = repository.feeds()
        list.adapter = object : BaseAdapter() {
            override fun getCount() = feeds.size
            override fun getItem(p: Int) = feeds[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, convertView: View?, parent: ViewGroup): View {
                val feed = feeds[p]
                val row = LinearLayout(this@IcsFeedManagerActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(12, 10, 12, 10)
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }
                row.addView(TextView(row.context).apply {
                    text = if (feed.enabled) "☑" else "☐"
                    textSize = 22f
                    setTextColor(themeColor(context, if (feed.enabled) androidx.appcompat.R.attr.colorAccent else R.attr.calendarTextDisabled))
                    setPadding(0, 0, 12, 0)
                })
                val col = LinearLayout(row.context).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(row.context).apply {
                    text = feed.name
                    textSize = 16f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(themeColor(context, if (feed.enabled) R.attr.calendarTextPrimary else R.attr.calendarTextDisabled))
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                col.addView(TextView(row.context).apply {
                    text = hostOf(feed.url)
                    textSize = 12f
                    setTextColor(themeColor(context, R.attr.calendarTextMuted))
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                })
                row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                return row
            }
        }
        if (feeds.isEmpty()) status.text = "No feeds. Choose Add."
        if (feeds.isNotEmpty()) list.setSelection(select.coerceIn(0, feeds.size - 1))
    }

    // Add (feed == null) or edit/remove an existing feed; URL is shown in full and wraps.
    private fun showFeedDialog(feed: IcsFeed?) {
        val pad = 12
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, 0)
        }
        val name = EditText(this).apply {
            hint = "Name"
            setText(feed?.name ?: "")
            textSize = 14f
            setSingleLine()
        }
        val url = EditText(this).apply {
            hint = "https:// or webcal://"
            setText(feed?.url ?: "")
            textSize = 12f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 6
            gravity = android.view.Gravity.TOP
        }
        box.addView(name)
        box.addView(url)
        val builder = AlertDialog.Builder(this)
            .setTitle(if (feed == null) "Add calendar" else "Edit calendar")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
        if (feed != null) {
            builder.setNeutralButton("Delete") { _, _ ->
                repository.save(repository.feeds().filterNot { it.id == feed.id })
                IcsFeedRefreshService.updateSchedule(this)
                refreshList(0)
                setResult(RESULT_OK)
            }
        }
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val normalized = try {
                    repository.normalizeUrl(url.text.toString())
                } catch (e: Exception) {
                    url.error = e.message
                    return@setOnClickListener
                }
                val label = name.text.toString().trim().ifEmpty { hostOf(normalized) }
                dialog.dismiss()
                saveFeed(feed, label, normalized)
            }
        }
        dialog.showWithDpadFocusHighlight()
    }

    private fun saveFeed(old: IcsFeed?, label: String, url: String) {
        val updated = (old ?: IcsFeed(UUID.randomUUID().toString(), label, url))
            .copy(name = label, url = url)
        scope.launch {
            try {
                status.text = "Fetching..."
                withContext(Dispatchers.IO) { repository.refresh(updated) }
                val feeds = repository.feeds()
                repository.save(if (old == null) feeds + updated else feeds.map { if (it.id == old.id) updated else it })
                IcsFeedRefreshService.updateSchedule(this@IcsFeedManagerActivity)
                status.text = if (old == null) "Calendar added" else "Saved"
                refreshList(if (old == null) feeds.size else list.selectedItemPosition)
                setResult(RESULT_OK)
            } catch (e: Exception) {
                status.text = "Failed: ${e.message}"
            }
        }
    }

    private fun refreshAll() {
        scope.launch {
            status.text = "Syncing..."
            var failures = 0
            withContext(Dispatchers.IO) {
                repository.feeds().filter { it.enabled }.forEach {
                    try { repository.refresh(it) } catch (_: Exception) { failures++ }
                }
            }
            status.text = if (failures == 0) "All synced" else "$failures failed; cached kept"
            setResult(RESULT_OK)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        if (::softKeys.isInitialized && softKeys.dispatch(event)) true else super.dispatchKeyEvent(event)
}
