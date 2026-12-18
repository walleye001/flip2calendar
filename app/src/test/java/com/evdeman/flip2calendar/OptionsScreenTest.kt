package com.evdeman.flip2calendar

import android.content.Context
import android.view.View
import android.view.KeyEvent
import android.widget.Button
import android.widget.TextView
import android.widget.Switch
import android.widget.Spinner
import android.widget.ScrollView
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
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
        for (id in listOf(R.id.btnViewSettings, R.id.btnFeedSettings, R.id.btnImportExportSettings, R.id.btnUpdateSettings, R.id.btnAbout)) {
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
        activity.findViewById<Button>(R.id.btnAgendaSettings).performClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnAgenda).visibility)
        activity.findViewById<Switch>(R.id.switchDefaultAgenda).isChecked = true
        activity.findViewById<Button>(R.id.btnHistoryDown).performClick()
        activity.onBackPressedDispatcher.onBackPressed()
        activity.findViewById<Button>(R.id.btnGoogleView).performClick()
        activity.findViewById<Switch>(R.id.switchHolidays).isChecked = true
        activity.findViewById<Switch>(R.id.switchGoogleEvents).isChecked = false
        activity.onBackPressedDispatcher.onBackPressed()
        activity.findViewById<Button>(R.id.btnIcalView).performClick()
        activity.findViewById<Switch>(R.id.switchIcalEvents).isChecked = false
        assertTrue(prefs.getBoolean(CalendarSettings.KEY_DEFAULT_AGENDA, false))
        assertTrue(prefs.getBoolean(OptionsActivity.KEY_SHOW_HOLIDAYS, false))
        assertEquals(6, prefs.getInt(CalendarSettings.KEY_HISTORY_DAYS, -1))
        assertEquals(false, prefs.getBoolean(CalendarSettings.KEY_SHOW_GOOGLE_EVENTS, true))
        assertEquals(false, prefs.getBoolean(CalendarSettings.KEY_SHOW_ICAL_EVENTS, true))
        controller.pause().stop().destroy()
    }

    @Test
    fun importExportAndNotificationPagesReturnToTheirParents() {
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<Button>(R.id.btnImportExportSettings).performClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.settingsImportExport).visibility)
        activity.findViewById<Button>(R.id.btnWriteIcal).performClick()
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.settingsImportExport).visibility)
        activity.onBackPressedDispatcher.onBackPressed()
        activity.findViewById<Button>(R.id.btnFeedSettings).performClick()
        activity.findViewById<Button>(R.id.btnNotificationSettings).performClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.settingsNotifications).visibility)
        activity.onBackPressedDispatcher.onBackPressed()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.settingsFeeds).visibility)
        controller.pause().stop().destroy()
    }

    @Test
    fun newMenuRowsFitSmallScreen() {
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<View>(android.R.id.content)
        val density = activity.resources.displayMetrics.density
        fun checkRows(vararg ids: Int) {
            root.measure(View.MeasureSpec.makeMeasureSpec((240 * density).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec((320 * density).toInt(), View.MeasureSpec.EXACTLY))
            root.layout(0, 0, (240 * density).toInt(), (320 * density).toInt())
            ids.forEach { id ->
                val row = activity.findViewById<Button>(id)
                assertTrue("${row.text} is too short",
                    row.height - row.compoundPaddingTop - row.compoundPaddingBottom >= row.layout.height)
                for (line in 0 until row.layout.lineCount) assertEquals(0, row.layout.getEllipsisCount(line))
            }
        }
        activity.findViewById<Button>(R.id.btnViewSettings).performClick()
        checkRows(R.id.btnAgendaSettings, R.id.btnGoogleView, R.id.btnIcalView)
        activity.onBackPressedDispatcher.onBackPressed()
        activity.findViewById<Button>(R.id.btnFeedSettings).performClick()
        checkRows(R.id.btnNotificationSettings)
        activity.findViewById<Button>(R.id.btnNotificationSettings).performClick()
        checkRows(R.id.btnFeedAlerts, R.id.btnSystemNotifications)
        activity.onBackPressedDispatcher.onBackPressed()
        activity.onBackPressedDispatcher.onBackPressed()
        activity.findViewById<Button>(R.id.btnImportExportSettings).performClick()
        checkRows(R.id.btnImportFile, R.id.btnReceiveLocalSend, R.id.btnWriteIcal)
        controller.pause().stop().destroy()
    }

    @Test
    fun availableUpdateRetainsStatusAndShowsScrollableChangelog() {
        val controller = Robolectric.buildActivity(OptionsActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<Button>(R.id.btnUpdateSettings).performClick()
        val notes = (1..80).joinToString("\n") { "Change $it" }
        activity.presentAvailableUpdate("v3.0", "https://example.test/update.apk", notes, false)
        val prompt = org.robolectric.shadows.ShadowDialog.getLatestDialog() as AlertDialog
        prompt.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SOFT_LEFT))
        val fromPrompt = org.robolectric.shadows.ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(fromPrompt !== prompt && fromPrompt.isShowing)
        fromPrompt.dismiss()
        prompt.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        assertEquals("v3.0 available", activity.findViewById<TextView>(R.id.tvUpdateStatus).text.toString())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SOFT_LEFT))
        val changelog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as AlertDialog
        fun findScroll(view: View): ScrollView? {
            if (view is ScrollView && view.childCount > 0 &&
                (view.getChildAt(0) as? TextView)?.text?.toString() == notes) return view
            if (view is ViewGroup) for (index in 0 until view.childCount) {
                findScroll(view.getChildAt(index))?.let { return it }
            }
            return null
        }
        assertTrue(changelog.isShowing)
        assertTrue(findScroll(changelog.window!!.decorView) != null)
        changelog.dismiss()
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

    @Test
    fun newThemesApplyToMenusCalendarAndSelectionWithReadableContrast() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        for (index in 4..7) {
            prefs.edit().putInt(CalendarSettings.KEY_THEME, index).commit()
            val optionsController = Robolectric.buildActivity(OptionsActivity::class.java).setup()
            val options = optionsController.get()
            val surface = themeColor(options, R.attr.calendarSurface)
            val toolbar = themeColor(options, R.attr.calendarToolbarSurface)
            val accent = themeColor(options, androidx.appcompat.R.attr.colorAccent)
            val selection = themeColor(options, R.attr.calendarSelection)
            assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(Color.WHITE, surface) >= 4.5)
            assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(Color.WHITE, toolbar) >= 4.5)
            assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(Color.WHITE, selection) >= 4.5)
            assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(accent, surface) >= 3.0)
            assertEquals(toolbar, (options.findViewById<Button>(R.id.btnViewSettings).background as ColorDrawable).color)
            options.findViewById<Button>(R.id.btnViewSettings).performClick()
            val viewPage = options.findViewById<ViewGroup>(R.id.settingsView)
            assertEquals(R.id.spinnerTheme, viewPage.getChildAt(1).id)
            val spinner = options.findViewById<Spinner>(R.id.spinnerTheme)
            assertEquals(toolbar, (spinner.adapter.getView(0, null, spinner).background as ColorDrawable).color)
            val attr = TypedValue()
            assertTrue(options.theme.resolveAttribute(R.attr.calendarListSelector, attr, true))
            val selector = androidx.core.content.ContextCompat.getDrawable(options, attr.resourceId) as StateListDrawable
            selector.state = intArrayOf(android.R.attr.state_focused)
            assertEquals(selection, (selector.current as ColorDrawable).color)
            val dialog = AlertDialog.Builder(options).setMessage("Theme check").setPositiveButton("OK", null).create()
            dialog.show()
            assertEquals(surface, themeColor(dialog.context, com.google.android.material.R.attr.colorSurface))
            dialog.dismiss()
            optionsController.pause().stop().destroy()

            val mainController = Robolectric.buildActivity(MainActivity::class.java).setup()
            val main = mainController.get()
            assertEquals(surface, (main.findViewById<View>(R.id.toolbar).background as ColorDrawable).color)
            mainController.pause().stop().destroy()

            val feedController = Robolectric.buildActivity(IcsFeedManagerActivity::class.java).setup()
            val feed = feedController.get()
            assertEquals(surface, (feed.findViewById<View>(R.id.tvFeedsTitle).background as ColorDrawable).color)
            feedController.pause().stop().destroy()
        }
    }
}
