package com.evdeman.flip2calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class IcsParserTest {
    @Test
    fun parsesAllDayAndTimedEvents() {
        val date = LocalDate.now()
        val compact = date.format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        val ics = """
BEGIN:VCALENDAR
VERSION:2.0
BEGIN:VEVENT
UID:all-day
DTSTART;VALUE=DATE:$compact
SUMMARY:Holiday
END:VEVENT
BEGIN:VEVENT
UID:timed
DTSTART:${compact}T130000Z
DTEND:${compact}T140000Z
SUMMARY:Meeting
END:VEVENT
END:VCALENDAR
""".trimIndent()
        val events = IcsParser.parse(ics, "Test", 60)
        assertTrue(events.any { it.title == "Holiday" && it.isAllDay })
        assertTrue(events.any { it.title == "Meeting" && it.isReadOnly })
    }

    @Test
    fun expandsSimpleDailyRecurrence() {
        val compact = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        val ics = """
BEGIN:VCALENDAR
BEGIN:VEVENT
UID:daily
DTSTART:${compact}T090000Z
DTEND:${compact}T100000Z
RRULE:FREQ=DAILY;COUNT=3
SUMMARY:Daily
END:VEVENT
END:VCALENDAR
""".trimIndent()
        val events = IcsParser.parse(ics, "Test", 60)
        assertEquals(3, events.count { it.title == "Daily" })
    }
}
