package com.evdeman.flip2calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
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
    fun mixedExportDeletionIsAtomicAndRespectsOccurrenceScope() {
        val store = LocalCalendarStore.get(RuntimeEnvironment.getApplication())
        val day = LocalDate.of(2030, 1, 1)
        val series = LocalEvent("series", LocalCalendarStore.DEFAULT_ID, "Weekly", day,
            600, 660, false, "", "", "", "WEEKLY", emptyList())
        val single = series.copy(id = "single", title = "Single", recurrence = "")
        store.importEvents(listOf(series, single))
        val occurrence = day.plusWeeks(1)
        val selections = listOf(ExportedLocalEvent(single, null), ExportedLocalEvent(series, occurrence))
        store.save(series.copy(title = "Changed"))
        assertThrows(IllegalStateException::class.java) { store.deleteExportedSelections(selections) }
        assertEquals(setOf("single", "series"), store.events().map { it.id }.toSet())
        assertTrue(store.events().first { it.id == "series" }.excludedDates.isEmpty())
        store.save(series)
        store.deleteExportedSelections(selections)
        val remaining = store.events().single()
        assertEquals("series", remaining.id)
        assertEquals(setOf(occurrence), remaining.excludedDates)
    }

    @Test
    fun invalidOccurrenceRollsBackOtherDeletions() {
        val store = LocalCalendarStore.get(RuntimeEnvironment.getApplication())
        val event = LocalEvent("event", LocalCalendarStore.DEFAULT_ID, "Event", LocalDate.of(2030, 1, 1),
            600, 660, false, "", "", "", "", emptyList())
        val series = event.copy(id = "series", recurrence = "WEEKLY")
        store.importEvents(listOf(event, series))
        assertThrows(IllegalStateException::class.java) {
            store.deleteExportedSelections(listOf(
                ExportedLocalEvent(event, null), ExportedLocalEvent(series, series.date.plusDays(1))))
        }
        assertEquals(setOf("event", "series"), store.events().map { it.id }.toSet())
    }

    @Test
    fun importPreservesExclusionsAndRollsBackOnFailure() {
        val store = LocalCalendarStore.get(RuntimeEnvironment.getApplication())
        val event = LocalEvent("imported", LocalCalendarStore.DEFAULT_ID, "Test", LocalDate.of(2030, 1, 1),
            600, 660, false, "", "", "", "WEEKLY", emptyList(), setOf(LocalDate.of(2030, 1, 8)))
        store.importEvents(listOf(event))
        assertEquals(event.excludedDates, store.events().single().excludedDates)
        try {
            store.importEvents(listOf(event.copy(id = "new"), event.copy(id = "bad", calendarId = "missing")))
            throw AssertionError("Expected foreign key failure")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            assertEquals(listOf("imported"), store.events().map { it.id })
        }
    }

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
        try {
            store.deleteExported(listOf(series.copy(title = "Outdated")))
            throw AssertionError("Changed events must not be deleted")
        } catch (_: IllegalStateException) {
            assertEquals(2, store.events().size)
        }
        store.deleteExported(listOf(series), LocalDate.of(2030, 1, 15))
        assertTrue(store.events().first { it.id == original.id }.excludedDates.contains(LocalDate.of(2030, 1, 15)))
        val updatedSeries = store.events().first { it.id == original.id }
        store.save(updatedSeries.copy(date = updatedSeries.date.plusDays(1)), shiftExclusions = 1)
        assertEquals(setOf(occurrence.plusDays(1), LocalDate.of(2030, 1, 16)),
            store.events().first { it.id == original.id }.excludedDates)
        store.delete(original.id)
        assertFalse(store.events().any { it.id == original.id })
        store.deleteCalendar(calendar.id)
        assertTrue(store.events().isEmpty())
        assertEquals(1, store.calendars().size)
    }
}
