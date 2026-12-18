package com.evdeman.flip2calendar

import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object IcsParser {
    private val basicDate = DateTimeFormatter.ofPattern("yyyyMMdd")
    const val HISTORY_DAYS = 7L

    fun parse(
        ics: String,
        feedName: String,
        horizonDays: Int = 60,
        historyDays: Int = HISTORY_DAYS.toInt(),
        rangeStart: LocalDate = LocalDate.now().minusDays(historyDays.toLong()),
        rangeEnd: LocalDate = LocalDate.now().plusDays(horizonDays.toLong())
    ): List<CalendarEvent> {
        val lines = unfold(ics)
        val events = mutableListOf<CalendarEvent>()
        var inEvent = false
        val eventLines = mutableListOf<String>()
        for (line in lines) {
            if (line.equals("BEGIN:VEVENT", ignoreCase = true)) {
                inEvent = true
                eventLines.clear()
            } else if (line.equals("END:VEVENT", ignoreCase = true) && inEvent) {
                parseEvent(eventLines, feedName, rangeStart, rangeEnd)?.let(events::addAll)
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

    private fun parseEvent(lines: List<String>, feedName: String, rangeStart: LocalDate, rangeEnd: LocalDate): List<CalendarEvent>? {
        val eventLines = mutableListOf<String>()
        val alarmBlocks = mutableListOf<List<String>>()
        var alarm: MutableList<String>? = null
        for (line in lines) {
            when {
                line.equals("BEGIN:VALARM", ignoreCase = true) -> alarm = mutableListOf()
                line.equals("END:VALARM", ignoreCase = true) -> {
                    alarm?.let { alarmBlocks.add(it) }
                    alarm = null
                }
                alarm != null -> alarm.add(line)
                else -> eventLines.add(line)
            }
        }
        val props = eventLines.mapNotNull(::parseProperty)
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
        val rrule = prop("RRULE")?.value
        var starts = if (rrule != null) expandRRule(start, rrule, rangeStart.minusDays(1), rangeEnd.plusDays(1)) else listOf(start)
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
        starts.forEach { occurrence ->
            val occurrenceEnd = if (end != null) {
                val duration = ChronoUnit.MILLIS.between(start.instant, end.instant)
                ParsedDate(occurrence.instant.plusMillis(duration), occurrence.zone)
            } else occurrence
            val localStart = occurrence.instant.atZone(ZoneId.systemDefault())
            val localEnd = occurrenceEnd.instant.atZone(ZoneId.systemDefault())
            if (localStart.toLocalDate() > rangeEnd || localStart.toLocalDate() < rangeStart) return@forEach
            val dateKey = localStart.toLocalDate().toString()
            val startText = if (allDay) "All day" else DateTimeFormatter.ofPattern("h:mm a").format(localStart)
            val endText = if (allDay) "All day" else DateTimeFormatter.ofPattern("h:mm a").format(localEnd)
            val parsedAlarms = alarmBlocks.map { block ->
                alarmTimes(block, occurrence.instant, occurrenceEnd.instant)
            }
            result += CalendarEvent(
                title = summary,
                startTime = startText,
                endTime = endText,
                isAllDay = allDay,
                calendarName = feedName,
                calendarColor = 0xff3f51b5.toInt(),
                isHoliday = false,
                dateKey = dateKey,
                eventId = "$uid-${occurrence.instant}",
                calendarId = "feed:$feedName",
                isRecurring = rrule != null,
                location = location,
                description = description,
                isReadOnly = true,
                startMillis = occurrence.instant.toEpochMilli(),
                endMillis = occurrenceEnd.instant.toEpochMilli(),
                allDayEndDate = if (allDay) {
                    val durationDays = if (end != null) ChronoUnit.DAYS.between(
                        start.instant.atZone(start.zone).toLocalDate(),
                        end.instant.atZone(end.zone).toLocalDate()
                    ) else 1
                    localStart.toLocalDate().plusDays(durationDays).toString()
                } else null,
                reminderMillis = if (alarmBlocks.isEmpty()) null else parsedAlarms.filterNotNull().flatten(),
                unsupportedAlarm = parsedAlarms.any { it == null },
                seriesId = uid
            )
        }

        return result
    }

    private fun alarmTimes(lines: List<String>, start: Instant, end: Instant): List<Long>? {
            val props = lines.mapNotNull(::parseProperty)
            val trigger = props.firstOrNull { it.name == "TRIGGER" } ?: return null
            val first = if (trigger.params["VALUE"].equals("DATE-TIME", ignoreCase = true)) {
                parseDateValue(trigger)?.instant ?: return null
            } else {
                val duration = parseAlarmDuration(trigger.value) ?: return null
                val related = trigger.params["RELATED"]?.uppercase()
                if (related != null && related != "START" && related != "END") return null
                val base = if (trigger.params["RELATED"].equals("END", ignoreCase = true)) end else start
                base.plus(duration)
            }
            val repeatValue = props.firstOrNull { it.name == "REPEAT" }?.value
            val repeat = if (repeatValue == null) 0 else repeatValue.toIntOrNull() ?: return null
            if (repeat !in 0..100) return null
            val interval = if (repeat > 0) {
                props.firstOrNull { it.name == "DURATION" }?.value?.let(::parseAlarmDuration) ?: return null
            } else Duration.ZERO
            if (repeat > 0 && (interval.isNegative || interval.isZero)) return null
            return (0..repeat).map { first.plus(interval.multipliedBy(it.toLong())).toEpochMilli() }
        }

    private fun parseAlarmDuration(value: String): Duration? {
            val weeks = Regex("^([+-]?)P(\\d+)W$", RegexOption.IGNORE_CASE).matchEntire(value)
            if (weeks != null) {
                val count = weeks.groupValues[2].toLongOrNull() ?: return null
                return try {
                    Duration.ofDays(Math.multiplyExact(count, if (weeks.groupValues[1] == "-") -7 else 7))
                } catch (_: ArithmeticException) {
                    null
                }
            }
            return try {
                Duration.parse(value.uppercase())
            } catch (_: java.time.format.DateTimeParseException) {
                null
            }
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
