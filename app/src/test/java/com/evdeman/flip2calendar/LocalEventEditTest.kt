package com.evdeman.flip2calendar

import android.content.Intent
import android.app.TimePickerDialog
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Switch
import android.widget.TimePicker
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import androidx.appcompat.app.AlertDialog
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import org.robolectric.shadows.ShadowDialog
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class LocalEventEditTest {
    @Test
    fun shareUsesSavedEventRatherThanUnsavedChanges() {
        val context = RuntimeEnvironment.getApplication()
        val event = LocalEvent("share", LocalCalendarStore.DEFAULT_ID, "Saved title", LocalDate.of(2030, 1, 2),
            600, 660, false, "Saved location", "", "", "", emptyList())
        LocalCalendarStore.get(context).save(event)
        val intent = Intent(context, EventEditActivity::class.java)
            .putExtra(EventEditActivity.EXTRA_IS_NEW, false)
            .putExtra(EventEditActivity.EXTRA_EVENT_ID, event.id)
            .putExtra(EventEditActivity.EXTRA_CALENDAR_ID, event.calendarId)
            .putExtra(EventEditActivity.EXTRA_TITLE, event.title)
            .putExtra(EventEditActivity.EXTRA_DATE, event.date.toString())
        val controller = Robolectric.buildActivity(EventEditActivity::class.java, intent).setup()
        val activity = controller.get()
        activity.findViewById<EditText>(R.id.etTitle).setText("Unsaved title")
        activity.findViewById<Button>(R.id.btnShare).performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.listView.performItemClick(dialog.listView.getChildAt(1), 1, 1)
        val chooser = shadowOf(activity).nextStartedActivity
        val share = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        val text = share.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(text.contains("Saved title"))
        assertFalse(text.contains("Unsaved title"))
        assertEquals("Saved title", LocalCalendarStore.get(context).events().single().title)
        controller.pause().stop().destroy()
    }

    @Test
    @Config(qualifiers = "w240dp-h320dp")
    fun timePickerUsesCurrentThemeForStartAndEnd() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences(MainActivity.PREFS_NAME, android.content.Context.MODE_PRIVATE)
        fun views(view: View): List<View> = listOf(view) +
            if (view is ViewGroup) (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()
        for (index in CalendarSettings.themeNames.indices) {
            prefs.edit().putInt(CalendarSettings.KEY_THEME, index).commit()
            val intent = Intent(context, EventEditActivity::class.java)
                .putExtra(EventEditActivity.EXTRA_IS_NEW, true)
                .putExtra(EventEditActivity.EXTRA_DATE, "2030-01-02")
            val controller = Robolectric.buildActivity(EventEditActivity::class.java, intent).setup()
            val activity = controller.get()
            for (id in listOf(R.id.btnStartTime, R.id.btnEndTime)) {
                activity.findViewById<Button>(id).performClick()
                val dialog = ShadowDialog.getLatestDialog() as TimePickerDialog
                assertEquals(CalendarSettings.themeNames[index], themeColor(activity, R.attr.calendarTextPrimary),
                    themeColor(dialog.context, android.R.attr.textColorPrimary))
                assertEquals(CalendarSettings.themeNames[index], themeColor(activity, androidx.appcompat.R.attr.colorAccent),
                    themeColor(dialog.context, android.R.attr.colorAccent))
                val picker = views(dialog.window!!.decorView).filterIsInstance<TimePicker>().single()
                val fields = views(picker).filterIsInstance<EditText>()
                assertTrue("No time inputs in ${CalendarSettings.themeNames[index]}", fields.size >= 2)
                val background = themeColor(dialog.context, android.R.attr.windowBackground)
                fields.forEach { field ->
                    assertTrue("Time input contrast in ${CalendarSettings.themeNames[index]}",
                        ColorUtils.calculateContrast(field.currentTextColor, background) >= 4.5)
                }
                picker.hour = if (id == R.id.btnStartTime) 11 else 12
                picker.minute = 35
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
                assertTrue(activity.findViewById<Button>(id).text.contains(":35"))
            }
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun createsAnEventWithoutGoogle() {
        val context = RuntimeEnvironment.getApplication()
        val intent = Intent(context, EventEditActivity::class.java)
            .putExtra(EventEditActivity.EXTRA_IS_NEW, true)
            .putExtra(EventEditActivity.EXTRA_DATE, "2030-01-02")
        val activity = Robolectric.buildActivity(EventEditActivity::class.java, intent).setup().get()
        assertEquals(android.view.View.GONE, activity.findViewById<Button>(R.id.btnShare).visibility)
        val calendars = activity.findViewById<Spinner>(R.id.spinnerCalendar)
        assertTrue("adapter=${calendars.adapter?.count}, toast=${ShadowToast.getTextOfLatestToast()}",
            calendars.count > 0)
        activity.findViewById<EditText>(R.id.etTitle).setText("Offline event")
        activity.findViewById<Switch>(R.id.switchAllDay).isChecked = true
        activity.findViewById<Button>(R.id.btnSave).performClick()
        val event = LocalCalendarStore.get(context).events().single()
        assertEquals("Offline event", event.title)
        assertEquals(LocalDate.of(2030, 1, 2), event.date)
        assertEquals(LocalCalendarStore.DEFAULT_ID, event.calendarId)
        assertTrue(event.allDay)
    }
}
