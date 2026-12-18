package com.evdeman.flip2calendar

import android.content.Context
import android.view.View
import android.widget.Button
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
    fun googleMenuCanDisableTheAccount() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        val controller = Robolectric.buildActivity(IcsFeedManagerActivity::class.java).setup()
        controller.get().findViewById<Button>(R.id.btnConfigureGoogleFromFeeds).performClick()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.listView.performItemClick(dialog.listView.getChildAt(0), 0, 0)
        assertFalse(GoogleSettings.enabled(context))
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
        for (id in listOf(R.id.btnAddFeed, R.id.btnEditFeed, R.id.btnRefreshFeeds, R.id.btnConfigureGoogleFromFeeds, R.id.btnLocalCalendars)) {
            val button = activity.findViewById<Button>(id)
            assertTrue("${button.text} does not fit horizontally",
                button.paint.measureText(button.text.toString()) <= button.width - button.compoundPaddingLeft - button.compoundPaddingRight)
            if (id == R.id.btnLocalCalendars) assertTrue(button.height >= (48 * density).toInt())
            for (line in 0 until button.layout.lineCount) assertEquals(0, button.layout.getEllipsisCount(line))
        }
        controller.pause().stop().destroy()
    }
}
