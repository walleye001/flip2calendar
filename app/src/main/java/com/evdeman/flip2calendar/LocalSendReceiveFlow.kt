package com.evdeman.flip2calendar

import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException
import kotlin.coroutines.resume

internal class LocalSendReceiveFlow(private val activity: AppCompatActivity, private val changed: () -> Unit) {
    fun receive(calendar: LocalCalendar) {
        lateinit var job: Job
        val waiting = AlertDialog.Builder(activity).setTitle("Receive LocalSend")
            .setMessage("Open LocalSend on the other device and send one .ics file to flipcal2 on the same Wi-Fi.")
            .setNegativeButton("Cancel") { _, _ -> job.cancel() }.create()
        job = activity.lifecycleScope.launch(start = CoroutineStart.LAZY) {
            try {
                withContext(Dispatchers.IO) {
                    val receiver = LocalSendReceiver(localSendIdentity(), { name, ip, filename ->
                        withContext(Dispatchers.Main) {
                            suspendCancellableCoroutine { continuation ->
                                val dialog = AlertDialog.Builder(activity).setTitle("Accept calendar?")
                                    .setMessage("$name ($ip)\n$filename\n\nImport into ${calendar.name}? Only accept files you trust.")
                                    .setPositiveButton("Accept") { _, _ -> if (continuation.isActive) continuation.resume(true) }
                                    .setNegativeButton("Reject") { _, _ -> if (continuation.isActive) continuation.resume(false) }
                                    .setOnCancelListener { if (continuation.isActive) continuation.resume(false) }.create()
                                continuation.invokeOnCancellation { activity.runOnUiThread { dialog.dismiss() } }
                                dialog.showWithDpadFocusHighlight()
                            }
                        }
                    }, { bytes ->
                        val decoder = Charsets.UTF_8.newDecoder()
                        val contents = try {
                            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
                        } catch (e: java.nio.charset.CharacterCodingException) {
                            throw IllegalArgumentException("Invalid UTF-8 calendar", e)
                        }
                        val events = IcsParser.importEvents(contents, calendar.id)
                        try {
                            LocalCalendarStore.get(activity).importEvents(events)
                        } catch (e: android.database.SQLException) {
                            throw IllegalArgumentException("Could not save calendar events", e)
                        }
                        LocalReminders.enqueue(activity)
                    })
                    receiver.run()
                }
                waiting.dismiss()
                changed()
                Toast.makeText(activity, "Calendar imported", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Toast.makeText(activity, "Receive failed: ${e.message}", Toast.LENGTH_LONG).show()
            } catch (e: GeneralSecurityException) {
                Toast.makeText(activity, "LocalSend security error: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                waiting.dismiss()
            }
        }
        waiting.setOnCancelListener { job.cancel() }
        waiting.showWithDpadFocusHighlight()
        job.start()
    }
}
