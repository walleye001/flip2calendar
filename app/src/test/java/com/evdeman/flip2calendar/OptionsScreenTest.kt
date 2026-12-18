package com.evdeman.flip2calendar

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w240dp-h320dp")
class OptionsScreenTest {
    @Test
    fun categoryLabelsFitWithoutEllipsizingOnSmallScreen() {
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<View>(android.R.id.content)
        val density = activity.resources.displayMetrics.density
        val width = (240 * density).toInt()
        val height = (320 * density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        for (id in listOf(R.id.btnAgenda, R.id.btnViewSettings, R.id.btnFeedSettings, R.id.btnConnectionSettings)) {
            val row = activity.findViewById<Button>(id)
            val text = row.layout
            assertTrue("${row.text} is too short", row.height - row.compoundPaddingTop - row.compoundPaddingBottom >= text.height)
            for (line in 0 until text.lineCount) assertEquals(0, text.getEllipsisCount(line))
        }
        controller.pause().stop().destroy()
    }

    @Test
    fun backFromCategoryReturnsToSettingsHome() {
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<Button>(R.id.btnFeedSettings).performClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.settingsFeeds).visibility)
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.settingsHome).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.settingsFeeds).visibility)
        controller.pause().stop().destroy()
    }

    @Test
    fun historyIsCappedAndUpdateControlFitsAndSupportsLongPress() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt(CalendarSettings.KEY_HISTORY_DAYS, 365).commit()
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        val count = activity.findViewById<TextView>(R.id.tvHistoryCount)
        assertEquals("30", count.text.toString())
        activity.findViewById<Button>(R.id.btnHistoryUp).performClick()
        assertEquals("30", count.text.toString())
        activity.findViewById<Button>(R.id.btnHistoryDown).performClick()
        assertEquals("29", count.text.toString())
        activity.findViewById<Button>(R.id.btnConnectionSettings).performClick()
        val root = activity.findViewById<View>(android.R.id.content)
        val width = (240 * activity.resources.displayMetrics.density).toInt()
        val height = (320 * activity.resources.displayMetrics.density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        val updates = activity.findViewById<Button>(R.id.btnCheckUpdates)
        assertTrue(updates.isLongClickable)
        assertTrue(updates.width > width / 2)
        assertEquals(1, updates.layout.lineCount)
        assertEquals(0, updates.layout.getEllipsisCount(0))
        controller.pause().stop().destroy()
    }
}
