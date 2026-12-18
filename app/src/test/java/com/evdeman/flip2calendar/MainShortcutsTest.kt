package com.evdeman.flip2calendar

import android.view.KeyEvent
import android.view.View
import android.content.Context
import android.widget.Button
import android.widget.ArrayAdapter
import android.widget.GridView
import android.widget.ListView
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.YearMonth
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MainShortcutsTest {
    @Test
    fun allDayEventsComeFirstWithinEachDay() {
        fun event(name: String, date: String, allDay: Boolean) =
            CalendarEvent(name, "", "", allDay, "Calendar", 0, false, date)
        val late = event("Timed", "2030-01-02", false)
        val first = event("All day", "2030-01-02", true)
        val earlier = event("Earlier", "2030-01-01", false)
        val later = event("Later", "2030-01-02", false)
        assertEquals(listOf(earlier, first, late, later), orderCalendarEvents(listOf(late, earlier, first, later)))
    }

    @Test
    fun sourceVisibilityLeavesLocalEventsVisible() {
        fun event(name: String) = CalendarEvent(name, "", "", false, name, 0, false, "2030-01-01")
        val local = event("Local")
        val remote = event("iCal")
        val google = event("Google")
        assertEquals(listOf(local, remote, google),
            visibleCalendarEvents(listOf(local), listOf(remote), listOf(google), true, true))
        assertEquals(listOf(local, google),
            visibleCalendarEvents(listOf(local), listOf(remote), listOf(google), false, true))
        assertEquals(listOf(local),
            visibleCalendarEvents(listOf(local), listOf(remote), listOf(google), false, false))
    }

    @Test
    fun agendaCanBeDefaultAndTopDateIsHidden() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(CalendarSettings.KEY_DEFAULT_AGENDA, true).commit()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertEquals(View.GONE, activity.findViewById<View>(R.id.mainTitle).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.dayPanel).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.listView).visibility)
        controller.pause().stop().destroy()
    }

    @Test
    fun currentDayShowsTodayWithinCalendar() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_STAR))
        assertTrue(activity.findViewById<TextView>(R.id.tvSelectedDate).text.toString().contains("TODAY"))
        assertEquals(View.GONE, activity.findViewById<View>(R.id.mainTitle).visibility)
        controller.pause().stop().destroy()
    }

    @Test
    fun dayAndWeekNavigateWithoutChangingAgendaHistory() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val panel = activity.findViewById<View>(R.id.dayPanel)
        panel.requestFocus()
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        val expected = LocalDate.now().plusDays(1).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        assertEquals(expected, activity.findViewById<TextView>(R.id.tvSelectedDate).text.toString())
        activity.findViewById<TextView>(R.id.tvWeekView).performClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.weekStrip).visibility)
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_STAR))
        val today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        assertEquals(today, activity.findViewById<TextView>(R.id.tvSelectedDate).text.toString())
        controller.pause().stop().destroy()
    }

    @Test
    fun softRightCyclesViewsAndStarReturnsToToday() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        fun press(key: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        }
        press(KeyEvent.KEYCODE_SOFT_RIGHT)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.weekStrip).visibility)
        press(KeyEvent.KEYCODE_SOFT_RIGHT)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.monthPanel).visibility)
        activity.findViewById<Button>(R.id.btnNextMonth).performClick()
        press(KeyEvent.KEYCODE_STAR)
        assertEquals(YearMonth.now().format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
            activity.findViewById<TextView>(R.id.tvMonth).text.toString())
        press(KeyEvent.KEYCODE_SOFT_RIGHT)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.monthPanel).visibility)
        controller.pause().stop().destroy()
    }

    @Test
    @Config(qualifiers = "w240dp-h320dp")
    fun monthUsesAvailableSpaceAndOpensSelectedDay() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<TextView>(R.id.tvMonthView).performClick()
        val root = activity.findViewById<View>(android.R.id.content)
        val density = activity.resources.displayMetrics.density
        val width = (240 * density).toInt()
        val height = (320 * density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        val grid = activity.findViewById<GridView>(R.id.monthGrid)
        assertTrue("Month grid height ${grid.height}px", grid.height >= (140 * density).toInt())
        assertEquals(View.GONE, activity.findViewById<View>(R.id.listView).visibility)
        val position = grid.selectedItemPosition
        grid.performItemClick(grid.getChildAt(0), position, position.toLong())
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.dayPanel).visibility)
        controller.pause().stop().destroy()
    }

    @Test
    fun movingFromEventToEmptyDayKeepsFocusInCalendar() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val list = activity.findViewById<ListView>(R.id.listView)
        list.adapter = ArrayAdapter(activity, android.R.layout.simple_list_item_1, listOf("Event"))
        list.requestFocus()
        assertTrue("Event list must have focus before changing days", list.hasFocus())
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(list.hasFocus() || activity.findViewById<View>(R.id.dayPanel).hasFocus())
        controller.pause().stop().destroy()
    }
}
