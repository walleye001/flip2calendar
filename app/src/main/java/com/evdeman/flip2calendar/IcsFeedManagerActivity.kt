package com.evdeman.flip2calendar

import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import java.util.UUID

class IcsFeedManagerActivity : AppCompatActivity() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var repository: IcsFeedRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ics_feeds)
        repository = IcsFeedRepository(this)

        findViewById<Button>(R.id.btnConfigureGoogleFromFeeds).setOnClickListener {
            SetupActivity.start(this)
        }

        val url = findViewById<EditText>(R.id.etFeedUrl)
        val name = findViewById<EditText>(R.id.etFeedName)
        val status = findViewById<TextView>(R.id.tvFeedStatus)
        val list = findViewById<ListView>(R.id.lvFeeds)
        findViewById<Button>(R.id.btnAddFeed).setOnClickListener {
            val rawUrl = url.text.toString().trim()
            val feedName = name.text.toString().trim()
            if (rawUrl.isEmpty()) {
                status.text = "Enter a feed URL"
                url.requestFocus()
                return@setOnClickListener
            }
            val normalizedUrl = try {
                repository.normalizeUrl(rawUrl)
            } catch (e: Exception) {
                status.text = e.message
                url.requestFocus()
                return@setOnClickListener
            }
            val feed = IcsFeed(UUID.randomUUID().toString(), feedName.ifEmpty { "Remote calendar" }, normalizedUrl)
            scope.launch {
                try {
                    status.text = "Fetching..."
                    withContext(Dispatchers.IO) { repository.refresh(feed) }
                    val feeds = repository.feeds() + feed
                    repository.save(feeds)
                    IcsFeedRefreshService.updateSchedule(this@IcsFeedManagerActivity)
                    status.text = "Feed added"
                    url.text.clear()
                    name.text.clear()
                    refreshList(list)
                    setResult(RESULT_OK)
                } catch (e: Exception) {
                    status.text = "Could not add feed: ${e.message}"
                }
            }
        }
        findViewById<Button>(R.id.btnRefreshFeeds).setOnClickListener {
            scope.launch {
                status.text = "Refreshing..."
                var failures = 0
                withContext(Dispatchers.IO) {
                    repository.feeds().filter { it.enabled }.forEach {
                        try { repository.refresh(it) } catch (_: Exception) { failures++ }
                    }
                }
                status.text = if (failures == 0) "All feeds refreshed" else "$failures feed(s) failed; cached events remain"
                refreshList(list)
                setResult(RESULT_OK)
            }
        }
        findViewById<Button>(R.id.btnDoneFeeds).setOnClickListener { finish() }
        refreshList(list)
        list.setOnItemClickListener { _, _, position, _ ->
            val feeds = repository.feeds()
            val feed = feeds.getOrNull(position) ?: return@setOnItemClickListener
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(feed.name)
                .setMessage(feed.url)
                .setNegativeButton("Close", null)
                .setNeutralButton("Remove") { _, _ ->
                    repository.save(feeds.filterNot { it.id == feed.id })
                    IcsFeedRefreshService.updateSchedule(this)
                    refreshList(list)
                    setResult(RESULT_OK)
                }.show()
        }
    }

    private fun refreshList(list: ListView) {
        val feeds = repository.feeds()
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1,
            feeds.map { "${it.name}\n${it.url}" })
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
