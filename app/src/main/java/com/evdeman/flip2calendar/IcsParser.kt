package com.evdeman.flip2calendar

import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object IcsParser {
    private val basicDate = DateTimeFormatter.ofPattern("yyyyMMdd")
    const val HISTORY_DAYS = 7L

    fun parse(ics: String, feedName: String, horizonDays: Int = 60): List<CalendarEvent> {
        val lines = unfold(ics)
        val events = mutableListOf<CalendarEvent>()
        var inEvent = false
        val eventLines = mutableListOf<String>()
        for (line in lines) {
            if (line.equals("BEGIN:VEVENT", ignoreCase = true)) {
                inEvent = true
                eventLines.clear()
            } else if (line.equals("END:VEVENT", ignoreCase = true) && inEvent) {
                parseEvent(eventLines, feedName, horizonDays)?.let(events::addAll)
                inEvent = false
            } else if (inEvent) eventLines.add(line)
        }
        return events.sortedBy { it.dateKey + it.startTime }
    }

    private fun unfold(lines: String): List<String> {
        val physical = lines.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val unfolded = mutableListOf<String>()
        for (line in physical) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && unfolded.isNotEmpty())
                unfolded[unfolded.lastIndex] += line.substring(1)
            else unfolded.add(line)
        }
        return unfolded
    }

    private fun parseEvent(lines: List<String>, feedName: String, horizonDays: Int): List<CalendarEvent>? {
        val props = lines.mapNotNull(::parseProperty)
        fun prop(name: String) = props.firstOrNull { it.name.equals(name, ignoreCase = true) }
        val uid = prop("UID")?.value ?: "ics-${lines.hashCode()}"
        if (prop("STATUS")?.value.equals("CANCELLED", ignoreCase = true)) return emptyList()
        val summary = prop("SUMMARY")?.value ?: "(No title)"
        val description = prop("DESCRIPTION")?.value ?: ""
        val location = prop("LOCATION")?.value ?: ""
        val dtStart = prop("DTSTART") ?: return null
        val start = parseDateValue(dtStart) ?: return null
        val dtEnd = prop("DTEND")
        val end = dtEnd?.let(::parseDateValue)
        val allDay = dtStart.params["VALUE"].equals("DATE", ignoreCase = true) ||
            (!dtStart.value.contains("T") && dtStart.value.length == 8)
        val today = LocalDate.now()
        val horizon = today.plusDays(horizonDays.toLong())

        val rrule = prop("RRULE")?.value
        val historyStart = today.minusDays(HISTORY_DAYS)
        var starts = if (rrule != null) expandRRule(start, rrule, historyStart.minusDays(1), horizon) else listOf(start)
        val rdates = props.filter { it.name.equals("RDATE", ignoreCase = true) }.flatMap { r ->
            r.value.split(',').mapNotNull { token ->
                parseDateValue(Property(r.name, r.params, token))
            }
        }
        starts = (starts + rdates).distinctBy { it.instant }
        val exDates = props.filter { it.name.equals("EXDATE", ignoreCase = true) }.flatMap { ex ->
            ex.value.split(',').mapNotNull { token ->
                parseDateValue(Property(ex.name, ex.params, token))?.instant
            }
        }
        starts = starts.filter { candidate ->
            exDates.none { excluded ->
                val candidateLocal = candidate.instant.atZone(candidate.zone).toLocalDate()
                val excludedLocal = excluded.atZone(candidate.zone).toLocalDate()
                candidateLocal == excludedLocal
            }
        }
        val result = mutableListOf<CalendarEvent>()
        starts.forEachIndexed { index, occurrence ->
            val occurrenceEnd = if (end != null) {
                val duration = ChronoUnit.MILLIS.between(start.instant, end.instant)
                ParsedDate(occurrence.instant.plusMillis(duration), occurrence.zone)
            } else occurrence
            val localStart = occurrence.instant.atZone(ZoneId.systemDefault())
            val localEnd = occurrenceEnd.instant.atZone(ZoneId.systemDefault())
            if (localStart.toLocalDate() > horizon || localStart.toLocalDate() < historyStart) return@forEachIndexed
            val dateKey = localStart.toLocalDate().toString()
            val startText = if (allDay) "All day" else DateTimeFormatter.ofPattern("h:mm a").format(localStart)
            val endText = if (allDay) "All day" else DateTimeFormatter.ofPattern("h:mm a").format(localEnd)
            result += CalendarEvent(
                title = summary,
                startTime = startText,
                endTime = endText,
                isAllDay = allDay,
                calendarName = feedName,
                calendarColor = 0xff3f51b5.toInt(),
                isHoliday = false,
                dateKey = dateKey,
                eventId = "$uid-$index",
                calendarId = "feed:$feedName",
                isRecurring = rrule != null,
                location = location,
                description = description,
                isReadOnly = true
            )
        }
        return result
    }

    private data class Property(val name: String, val params: Map<String, String>, val value: String)
    private data class ParsedDate(val instant: Instant, val zone: ZoneId)

    private fun parseProperty(line: String): Property? {
        val colon = line.indexOf(':')
        if (colon < 0) return null
        val head = line.substring(0, colon)
        val parts = head.split(';')
        val params = parts.drop(1).mapNotNull {
            val eq = it.indexOf('=')
            if (eq > 0) it.substring(0, eq).uppercase() to it.substring(eq + 1) else null
        }.toMap()
        return Property(parts[0].uppercase(), params, line.substring(colon + 1))
    }

    private fun parseDateValue(prop: Property): ParsedDate? {
        val value = prop.value.trim()
        return try {
            if (prop.params["VALUE"].equals("DATE", ignoreCase = true) || (!value.contains("T") && value.length == 8)) {
                val date = LocalDate.parse(value, basicDate)
                ParsedDate(date.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault())
            } else {
                val zone = when {
                    value.endsWith("Z") -> ZoneOffset.UTC
                    prop.params["TZID"] != null -> runCatching { ZoneId.of(prop.params["TZID"]) }.getOrNull() ?: ZoneId.systemDefault()
                    else -> ZoneId.systemDefault()
                }
                val local = if (value.endsWith("Z"))
                    LocalDateTime.parse(value.removeSuffix("Z"), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                else if (value.length == 15)
                    LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                else LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm"))
                ParsedDate(if (value.endsWith("Z")) local.toInstant(ZoneOffset.UTC) else local.atZone(zone).toInstant(), zone)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun expandRRule(start: ParsedDate, rrule: String, lower: LocalDate, upper: LocalDate): List<ParsedDate> {
        val parts = rrule.split(';').associate {
            val p = it.split('=', limit=2)
            p[0].uppercase() to (p.getOrNull(1) ?: "")
        }
        val freq = parts["FREQ"] ?: "DAILY"
        val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val count = parts["COUNT"]?.toIntOrNull()
        val localStart = start.instant.atZone(start.zone).toLocalDate()
        val result = mutableListOf<ParsedDate>()
        var i = 0
        var occurrenceDate = localStart
        while (occurrenceDate <= upper && (count == null || i < count)) {
            if (occurrenceDate >= lower) {
                val localTime = start.instant.atZone(start.zone).toLocalTime()
                val zoned = ZonedDateTime.of(occurrenceDate, localTime, start.zone)
                result += ParsedDate(zoned.toInstant(), start.zone)
            }
            occurrenceDate = when (freq) {
                "WEEKLY" -> occurrenceDate.plusWeeks(interval.toLong())
                "MONTHLY" -> occurrenceDate.plusMonths(interval.toLong())
                "YEARLY" -> occurrenceDate.plusYears(interval.toLong())
                else -> occurrenceDate.plusDays(interval.toLong())
            }
            i++
        }
        return result
    }
}
