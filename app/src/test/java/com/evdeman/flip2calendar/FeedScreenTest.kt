package com.evdeman.flip2calendar

import android.content.Context
import android.graphics.BitmapFactory
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w240dp-h320dp")
class FeedScreenTest {
    @Test
    fun unifiedRowsExposeTypeSpecificActions() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear()
            .putString(MainActivity.KEY_ACCESS_TOKEN, "test").commit()
        GoogleSettings.setEnabled(context, false)
        context.getSharedPreferences("google_calendar_cache", Context.MODE_PRIVATE).edit()
            .putString("calendars", """[{"id":"g","summary":"Work","accessRole":"owner"}]""").commit()
        val repository = IcsFeedRepository(context)
        repository.save(listOf(IcsFeed("feed", "Family", "https://example.com/feed")))
        val controller = Robolectric.buildActivity(IcsFeedManagerActivity::class.java).setup()
        val activity = controller.get()
        val list = activity.findViewById<ListView>(R.id.lvFeeds)
        assertEquals(3, list.adapter.count)
        fun detail(position: Int): String {
            val row = list.adapter.getView(position, null, list) as LinearLayout
            return ((row.getChildAt(1) as LinearLayout).getChildAt(1) as TextView).text.toString()
        }
        assertTrue(detail(0).contains("Device"))
        assertTrue(detail(1).contains("iCal"))
        assertTrue(detail(2).contains("Google"))
        list.performItemClick(list.adapter.getView(2, null, list), 2, 2)
        assertEquals(5, list.adapter.count)
        assertTrue(detail(3).contains("Setup"))
        assertTrue(detail(4).contains("Google calendar"))
        val header = list.adapter.getView(2, null, list) as LinearLayout
        val child = list.adapter.getView(4, null, list) as LinearLayout
        assertTrue(child.paddingLeft > header.paddingLeft)
        val deviceIcon = ((list.adapter.getView(0, null, list) as LinearLayout).getChildAt(0) as FrameLayout)
        val googleIcon = ((list.adapter.getView(4, null, list) as LinearLayout).getChildAt(0) as FrameLayout)
        assertTrue(deviceIcon.getChildAt(0) is ImageView)
        assertTrue(googleIcon.getChildAt(0) is ImageView)
        assertEquals(deviceIcon.layoutParams.width, googleIcon.layoutParams.width)
        assertEquals(deviceIcon.layoutParams.height, googleIcon.layoutParams.height)
        val deviceBitmap = BitmapFactory.decodeResource(activity.resources, R.drawable.calendar_device)
        val googleBitmap = BitmapFactory.decodeResource(activity.resources, R.drawable.calendar_google)
        assertEquals(deviceBitmap.width, googleBitmap.width)
        assertEquals(deviceBitmap.height, googleBitmap.height)
        assertEquals(0, android.graphics.Color.alpha(deviceBitmap.getPixel(0, 0)))
        assertEquals(0, android.graphics.Color.alpha(googleBitmap.getPixel(0, 0)))

        list.performItemClick(list.adapter.getView(1, null, list), 1, 1)
        var dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.listView.performItemClick(dialog.listView.getChildAt(0), 0, 0)
        assertFalse(repository.feeds().single().enabled)

        list.performItemClick(list.adapter.getView(4, null, list), 4, 4)
        dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.listView.performItemClick(dialog.listView.getChildAt(0), 0, 0)
        assertFalse(GoogleSettings.calendarEnabled(context, "g"))
        list.performItemClick(list.adapter.getView(2, null, list), 2, 2)
        assertEquals(3, list.adapter.count)
        assertFalse(GoogleSettings.calendarEnabled(context, "g"))
        list.performItemClick(list.adapter.getView(2, null, list), 2, 2)
        assertEquals(5, list.adapter.count)
        assertTrue(detail(4).contains("Off"))
        controller.pause().stop().destroy()
    }

    @Test
    fun accountAndAddActionsRemainAccessible() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(IcsFeedRepository.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        val controller = Robolectric.buildActivity(IcsFeedManagerActivity::class.java).setup()
        val activity = controller.get()
        val list = activity.findViewById<ListView>(R.id.lvFeeds)
        list.performItemClick(list.adapter.getView(1, null, list), 1, 1)
        assertEquals(3, list.adapter.count)
        list.performItemClick(list.adapter.getView(2, null, list), 2, 2)
        var dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.listView.performItemClick(dialog.listView.getChildAt(0), 0, 0)
        assertFalse(GoogleSettings.enabled(context))

        activity.findViewById<Button>(R.id.btnAddFeed).performClick()
        dialog = ShadowDialog.getLatestDialog() as AlertDialog
        assertEquals(3, dialog.listView.count)
        dialog.dismiss()
        controller.pause().stop().destroy()
    }

    @Test
    fun expandedStateSurvivesActivityRecreation() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear()
            .putString(MainActivity.KEY_ACCESS_TOKEN, "test").commit()
        GoogleSettings.setEnabled(context, false)
        context.getSharedPreferences(IcsFeedRepository.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("google_calendar_cache", Context.MODE_PRIVATE).edit()
            .putString("calendars", """[{"id":"g","summary":"Work","accessRole":"owner"}]""").commit()
        val controller = Robolectric.buildActivity(IcsFeedManagerActivity::class.java).setup()
        val list = controller.get().findViewById<ListView>(R.id.lvFeeds)
        list.performItemClick(list.adapter.getView(1, null, list), 1, 1)
        assertEquals(4, list.adapter.count)
        context.getSharedPreferences("google_calendar_cache", Context.MODE_PRIVATE).edit()
            .putString("calendars", """[{"id":"g","summary":"Work","accessRole":"owner"},{"id":"h","summary":"Home","accessRole":"reader"}]""").commit()
        controller.pause().resume()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(5, list.adapter.count)
        val state = android.os.Bundle()
        controller.saveInstanceState(state).pause().stop().destroy()
        val recreated = Robolectric.buildActivity(IcsFeedManagerActivity::class.java)
            .create(state).start().resume().visible()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(5, recreated.get().findViewById<ListView>(R.id.lvFeeds).adapter.count)
        recreated.pause().stop().destroy()
    }

    @Test
    fun dpadCenterExpandsAndCollapsesGoogleAccount() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(IcsFeedRepository.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        val controller = Robolectric.buildActivity(IcsFeedManagerActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<View>(android.R.id.content)
        val density = activity.resources.displayMetrics.density
        val width = (240 * density).toInt()
        val height = (320 * density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        val list = activity.findViewById<ListView>(R.id.lvFeeds)
        list.requestFocus()
        list.setSelection(1)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        fun pressCenter() {
            list.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
            list.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        pressCenter()
        assertEquals(3, list.adapter.count)
        pressCenter()
        assertEquals(2, list.adapter.count)
        controller.pause().stop().destroy()
    }

    @Test
    fun controlsFitSmallScreen() {
        val controller = Robolectric.buildActivity(IcsFeedManagerActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<View>(android.R.id.content)
        val density = activity.resources.displayMetrics.density
        val width = (240 * density).toInt()
        val height = (320 * density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        for (id in listOf(R.id.btnAddFeed, R.id.btnRefreshFeeds)) {
            val button = activity.findViewById<Button>(id)
            assertTrue("${button.text} does not fit horizontally",
                button.paint.measureText(button.text.toString()) <= button.width - button.compoundPaddingLeft - button.compoundPaddingRight)
            for (line in 0 until button.layout.lineCount) assertEquals(0, button.layout.getEllipsisCount(line))
        }
        assertTrue(activity.findViewById<ListView>(R.id.lvFeeds).height > (100 * density).toInt())
        controller.pause().stop().destroy()
    }
}
