package com.evdeman.flip2calendar

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import java.util.concurrent.TimeUnit

internal fun refreshEnabledFeeds(
    feeds: List<IcsFeed>,
    refresh: (IcsFeed) -> Unit,
    onFailure: (IcsFeed, Exception) -> Unit
) {
    for (feed in feeds.filter { it.enabled }) {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        try {
            refresh(feed)
        } catch (e: Exception) {
            if (e is InterruptedException || Thread.currentThread().isInterrupted) throw InterruptedException()
            onFailure(feed, e)
        }
    }
}

class IcsFeedRefreshService : JobService() {
    companion object {
        private const val JOB_ID = 73102
        private const val TAG = "IcsFeedRefresh"

        fun updateSchedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (IcsFeedRepository(context).feeds().none { it.enabled }) {
                scheduler.cancel(JOB_ID)
            } else if (scheduler.getPendingJob(JOB_ID) == null) {
                val job = JobInfo.Builder(JOB_ID, ComponentName(context, IcsFeedRefreshService::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(TimeUnit.HOURS.toMillis(1))
                    .setPersisted(true)
                    .build()
                if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
                    Log.e(TAG, "Could not schedule periodic feed refresh")
                }
            }
        }
    }

    private class Run(val params: JobParameters) {
        var stopped = false
        lateinit var thread: Thread
    }

    private val lock = Any()
    private var currentRun: Run? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val run = Run(params)
        run.thread = Thread {
            try {
                val repository = IcsFeedRepository(applicationContext)
                refreshEnabledFeeds(repository.feeds(), { repository.refresh(it) }) { feed, error ->
                    Log.w(TAG, "Feed ${feed.id} refresh failed", error)
                }
            } catch (e: InterruptedException) {
                Log.i(TAG, "Feed refresh stopped")
            } catch (e: Exception) {
                Log.e(TAG, "Feed refresh failed", e)
            } finally {
                synchronized(lock) {
                    if (!run.stopped) jobFinished(run.params, false)
                    if (currentRun === run) currentRun = null
                }
            }
        }
        synchronized(lock) {
            currentRun = run
            run.thread.start()
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        synchronized(lock) {
            currentRun?.let {
                it.stopped = true
                it.thread.interrupt()
            }
        }
        return true
    }
}
