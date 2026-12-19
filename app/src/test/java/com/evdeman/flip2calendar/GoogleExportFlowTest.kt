package com.evdeman.flip2calendar

import android.content.Context
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@LooperMode(LooperMode.Mode.PAUSED)
class GoogleExportFlowTest {
    @Test
    fun successfulCopyOffersDeletionAndDeletesOnlyAfterConfirmation() {
        runCopy(failSecond = false)
    }

    @Test
    fun partialCopyNeverOffersDeletion() {
        runCopy(failSecond = true)
    }

    @Test
    fun successfulCopyCanKeepOriginals() {
        runCopy(failSecond = false, delete = false)
    }

    private fun runCopy(failSecond: Boolean, delete: Boolean = true) {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(IcsFeedRepository.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        val controller = Robolectric.buildActivity(SetupActivity::class.java).setup()
        val activity = controller.get()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(MainActivity.KEY_ACCESS_TOKEN, "test").commit()
        GoogleSettings.clearCache(context)
        val store = LocalCalendarStore.get(context)
        val event = LocalEvent("one", LocalCalendarStore.DEFAULT_ID, "One", LocalDate.of(2030, 1, 1),
            600, 660, false, "", "", "", "", emptyList())
        store.importEvents(listOf(event, event.copy(id = "two", title = "Two")))
        val posts = AtomicInteger()
        val repository = GoogleCalendarRepository(context) { request ->
            when {
                request.url.encodedPath.endsWith("/calendarList") -> GoogleHttpResponse(200,
                    """{"items":[{"id":"g","summary":"Google","accessRole":"owner"}]}""")
                request.method == "POST" -> {
                    if (posts.incrementAndGet() == 2 && failSecond) GoogleHttpResponse(500, "")
                    else GoogleHttpResponse(200, """{"id":"copied"}""")
                }
                else -> GoogleHttpResponse(200, """{"items":[]}""")
            }
        }
        GoogleExportFlow(activity, repository).calendar(store.calendars().single())
        var dialog = awaitDialog("Select events")
        for (i in 0..1) dialog.listView.performItemClick(dialog.listView.getChildAt(i), i, i.toLong())
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        dialog = awaitDialog("Copy to Google")
        dialog.listView.performItemClick(dialog.listView.getChildAt(0), 0, 0)
        dialog = awaitDialog("Copy to Google?")
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        dialog = awaitDialog(if (failSecond) "Google export incomplete" else "Remove device originals?")
        assertEquals(2, posts.get())
        assertEquals(2, store.events().size)
        if (failSecond) {
            assertTrue(dialog.findViewById<TextView>(android.R.id.message)!!.text.contains("Originals were kept"))
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            assertEquals(2, store.events().size)
        } else if (delete) {
            assertTrue(dialog.findViewById<TextView>(android.R.id.message)!!.text.contains("series will be deleted in full"))
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            ShadowLooper.idleMainLooper()
            assertTrue(store.events().isEmpty())
        } else {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            ShadowLooper.idleMainLooper()
            assertEquals(2, store.events().size)
        }
        controller.pause().stop().destroy()
    }

    private fun awaitDialog(title: String): AlertDialog {
        repeat(100) {
            ShadowLooper.idleMainLooper()
            val dialog = ShadowDialog.getLatestDialog() as? AlertDialog
            val text = dialog?.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text
            if (dialog != null && dialog.isShowing && text == title) return dialog
            Thread.sleep(25)
        }
        throw AssertionError("Dialog not shown: $title")
    }
}
