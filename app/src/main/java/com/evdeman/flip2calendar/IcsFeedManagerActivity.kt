package com.evdeman.flip2calendar

import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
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

    override fun onCreate(savedInstanceState: Bundle?) {
        CalendarSettings.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ics_feeds)
        installDpadFocusHighlight()
        repository = IcsFeedRepository(this)
        list = findViewById(R.id.lvFeeds)
        status = findViewById(R.id.tvFeedStatus)

        findViewById<Button>(R.id.btnConfigureGoogleFromFeeds).setOnClickListener { SetupActivity.start(this) }
        findViewById<Button>(R.id.btnAddFeed).setOnClickListener { showFeedDialog(null) }
        findViewById<Button>(R.id.btnEditFeed).setOnClickListener {
            val feed = repository.feeds().getOrNull(list.selectedItemPosition)
            if (feed == null) status.text = "Select a calendar first" else showFeedDialog(feed)
        }
        findViewById<Button>(R.id.btnRefreshFeeds).setOnClickListener { refreshAll() }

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
                    setTextColor(if (feed.enabled) Color.parseColor("#4a9aff") else Color.GRAY)
                    setPadding(0, 0, 12, 0)
                })
                val col = LinearLayout(row.context).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(row.context).apply {
                    text = feed.name
                    textSize = 16f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (feed.enabled) Color.WHITE else Color.GRAY)
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                col.addView(TextView(row.context).apply {
                    text = hostOf(feed.url)
                    textSize = 12f
                    setTextColor(Color.parseColor("#AAAAAA"))
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                })
                row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                return row
            }
        }
        if (feeds.isEmpty()) status.text = "No calendars. Choose Add."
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
}
