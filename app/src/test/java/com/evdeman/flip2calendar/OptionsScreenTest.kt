package com.evdeman.flip2calendar

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Switch
import android.widget.Spinner
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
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
        for (id in listOf(R.id.btnViewSettings, R.id.btnFeedSettings, R.id.btnImportSettings, R.id.btnExportSettings, R.id.btnUpdateSettings, R.id.btnAbout)) {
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
        activity.findViewById<Button>(R.id.btnUpdateSettings).performClick()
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

    @Test
    fun settingsApplyImmediatelyAndAgendaIsUnderView() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<Button>(R.id.btnViewSettings).performClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnAgenda).visibility)
        activity.findViewById<Switch>(R.id.switchDefaultAgenda).isChecked = true
        activity.findViewById<Switch>(R.id.switchHolidays).isChecked = true
        activity.findViewById<Button>(R.id.btnHistoryDown).performClick()
        assertTrue(prefs.getBoolean(CalendarSettings.KEY_DEFAULT_AGENDA, false))
        assertTrue(prefs.getBoolean(OptionsActivity.KEY_SHOW_HOLIDAYS, false))
        assertEquals(6, prefs.getInt(CalendarSettings.KEY_HISTORY_DAYS, -1))
        controller.pause().stop().destroy()
    }

    @Test
    fun oceanRowsUseOceanSurfaceInsteadOfMaterialPurple() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt(CalendarSettings.KEY_THEME, 2).commit()
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val row = controller.get().findViewById<Button>(R.id.btnViewSettings)
        assertEquals(Color.parseColor("#174564"), (row.background as ColorDrawable).color)
        assertNull(androidx.core.view.ViewCompat.getBackgroundTintList(row))
        controller.pause().stop().destroy()
    }

    @Test
    fun themeChoicePersistsWithoutSaving() {
        val context = RuntimeEnvironment.getApplication()
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<Button>(R.id.btnViewSettings).performClick()
        activity.findViewById<Spinner>(R.id.spinnerTheme).setSelection(2)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(2, CalendarSettings.themeIndex(context))
        controller.pause().stop().destroy()
    }
}
