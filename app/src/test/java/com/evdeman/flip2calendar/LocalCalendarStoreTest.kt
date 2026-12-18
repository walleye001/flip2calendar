package com.evdeman.flip2calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class LocalCalendarStoreTest {
    @Test
    fun persistsCalendarsAndRecurringEditsAndDeletes() {
        val store = LocalCalendarStore.get(RuntimeEnvironment.getApplication())
        assertEquals("Device", store.calendars().single().name)
        store.createCalendar("Work")
        val calendar = store.calendars().last()
        val original = LocalEvent("event", calendar.id, "Meeting", LocalDate.of(2030, 1, 1), 600, 660,
            false, "", "", "Work", "WEEKLY", listOf(10, 30))
        store.save(original)
        val occurrence = LocalDate.of(2030, 1, 8)
        store.save(original.copy(title = "Moved", date = occurrence.plusDays(1)), occurrence)
        store.close()

        val events = store.events()
        val series = events.first { it.id == original.id }
        assertEquals(setOf(occurrence), series.excludedDates)
        assertEquals(listOf(10, 30), series.reminders)
        assertEquals("", events.first { it.title == "Moved" }.recurrence)
        store.save(series.copy(date = series.date.plusDays(1)), shiftExclusions = 1)
        assertEquals(setOf(occurrence.plusDays(1)), store.events().first { it.id == original.id }.excludedDates)
        store.delete(original.id)
        assertFalse(store.events().any { it.id == original.id })
        store.deleteCalendar(calendar.id)
        assertTrue(store.events().isEmpty())
        assertEquals(1, store.calendars().size)
    }
}
