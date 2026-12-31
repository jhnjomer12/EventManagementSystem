package com.example.eventmanagementsystem.data.repository

import com.example.eventmanagementsystem.data.local.entity.EventEntity
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

/**
 * Resolves the current event status using the device's local timezone.
 *
 * EventEntity does not store a timezone, so an event's local date and time are interpreted in the
 * device timezone. Viewing the same stored event while using a device configured for another
 * timezone can therefore change its interpreted instant. Supporting an event-specific timezone
 * would require storing that timezone with the event.
 */
class EventStatusResolver @Inject constructor() {
    fun resolve(
        event: EventEntity,
        activeRegistrationCount: Int,
        now: Date = Date(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (event.status == EventStatus.CANCELLED) {
            return EventStatus.CANCELLED
        }

        require(event.capacity > 0) { "Event capacity must be greater than zero" }
        require(activeRegistrationCount >= 0) {
            "Active registration count cannot be negative"
        }

        val start = parseDateTime(event.date, event.startTime, timeZone)
        val end = parseDateTime(event.date, event.endTime, timeZone)
        require(end.after(start)) { "Event end time must be after its start time" }

        return when {
            !now.before(end) -> EventStatus.COMPLETED
            !now.before(start) -> EventStatus.ONGOING
            activeRegistrationCount >= event.capacity -> EventStatus.FULL
            else -> EventStatus.UPCOMING
        }
    }

    private fun parseDateTime(date: String, time: String, timeZone: TimeZone): Date {
        val value = "$date $time"
        val formatter = SimpleDateFormat(DATE_TIME_PATTERN, Locale.US).apply {
            isLenient = false
            this.timeZone = timeZone
        }
        val position = ParsePosition(0)
        val parsed = formatter.parse(value, position)
        require(parsed != null && position.index == value.length) {
            "Invalid event date or time: $value"
        }
        return parsed
    }

    private companion object {
        const val DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm"
    }
}
