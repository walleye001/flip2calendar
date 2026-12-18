package com.evdeman.flip2calendar

import android.content.Intent
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Switch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class LocalEventEditTest {
    @Test
    fun createsAnEventWithoutGoogle() {
        val context = RuntimeEnvironment.getApplication()
        val intent = Intent(context, EventEditActivity::class.java)
            .putExtra(EventEditActivity.EXTRA_IS_NEW, true)
            .putExtra(EventEditActivity.EXTRA_DATE, "2030-01-02")
        val activity = Robolectric.buildActivity(EventEditActivity::class.java, intent).setup().get()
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
