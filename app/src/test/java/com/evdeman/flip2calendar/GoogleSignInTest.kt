package com.evdeman.flip2calendar

import android.content.Context
import android.content.Intent
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class GoogleSignInTest {
    @Test
    fun savingCredentialsStartsSignInWhenMainActivityAlreadyExists() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val main = Robolectric.buildActivity(MainActivity::class.java).setup()
        val setup = Robolectric.buildActivity(SetupActivity::class.java,
            Intent(context, SetupActivity::class.java).putExtra(SetupActivity.EXTRA_GOOGLE_SETUP, true)).setup()
        setup.get().findViewById<EditText>(R.id.etClientId).setText("test.apps.googleusercontent.com")
        setup.get().findViewById<EditText>(R.id.etClientSecret).setText("test-secret")
        setup.get().findViewById<Button>(R.id.btnSaveCredentials).performClick()

        val handoff = shadowOf(setup.get()).nextStartedActivity
        assertTrue(handoff.getBooleanExtra(MainActivity.EXTRA_START_GOOGLE_SIGN_IN, false))
        main.newIntent(handoff)
        val browser = shadowOf(main.get()).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, browser.action)
        assertEquals("accounts.google.com", browser.data?.host)
        assertEquals(MainActivity.REDIRECT_URI, browser.data?.getQueryParameter("redirect_uri"))
        assertFalse(handoff.hasExtra(MainActivity.EXTRA_START_GOOGLE_SIGN_IN))
        main.pause().stop().destroy()
        setup.pause().stop().destroy()
    }

    @Test
    fun missingBrowserShowsAnErrorWithoutDiscardingCredentials() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().putString(MainActivity.KEY_CLIENT_ID, "test.apps.googleusercontent.com")
            .putString(MainActivity.KEY_CLIENT_SECRET, "test-secret").commit()
        val application = shadowOf(context)
        application.checkActivities(true)
        try {
            val main = Robolectric.buildActivity(MainActivity::class.java).setup()
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            assertNotNull(dialog)
            assertTrue(dialog.isShowing)
            assertTrue(dialog.findViewById<TextView>(android.R.id.message)!!.text.contains("No browser"))
            assertEquals("test-secret", prefs.getString(MainActivity.KEY_CLIENT_SECRET, null))
            assertFalse(main.get().isFinishing)
            main.pause().stop().destroy()
        } finally {
            application.checkActivities(false)
        }
    }
}
