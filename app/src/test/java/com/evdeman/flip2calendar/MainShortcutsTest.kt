package com.evdeman.flip2calendar

import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MainShortcutsTest {
    @Test
    fun softRightTogglesMonthAndStarReturnsToToday() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        fun press(key: Int) {
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
            activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        }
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
}
