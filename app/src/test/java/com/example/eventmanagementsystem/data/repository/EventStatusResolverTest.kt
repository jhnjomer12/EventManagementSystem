package com.example.eventmanagementsystem.data.repository

import com.example.eventmanagementsystem.data.local.entity.EventEntity
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class EventStatusResolverTest {
    private val resolver = EventStatusResolver()
    private val timeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun returnsUpcomingWhenEventHasNotStartedAndHasCapacity() {
        val status = resolveAt("2026-12-31 09:59", activeRegistrations = 2)

        assertEquals(EventStatus.UPCOMING, status)
    }

    @Test
    fun returnsFullWhenUpcomingEventHasReachedCapacity() {
        val status = resolveAt("2026-12-31 09:59", activeRegistrations = 3)

        assertEquals(EventStatus.FULL, status)
    }

    @Test
    fun returnsOngoingAtExactStartTime() {
        val status = resolveAt("2026-12-31 10:00")

        assertEquals(EventStatus.ONGOING, status)
    }

    @Test
    fun returnsOngoingBeforeEndTime() {
        val status = resolveAt("2026-12-31 10:59")

        assertEquals(EventStatus.ONGOING, status)
    }

    @Test
    fun returnsCompletedAtExactEndTime() {
        val status = resolveAt("2026-12-31 11:00")

        assertEquals(EventStatus.COMPLETED, status)
    }

    @Test
    fun cancellationTakesPriorityOverTimeAndCapacity() {
        val event = sampleEvent().copy(status = EventStatus.CANCELLED)
        val now = parseDateTime("2026-12-31 12:00")

        val status = resolver.resolve(
            event = event,
            activeRegistrationCount = event.capacity,
            now = now,
            timeZone = timeZone
        )

        assertEquals(EventStatus.CANCELLED, status)
    }

    @Test
    fun statusChangesFromFullToUpcomingWhenCapacityBecomesAvailable() {
        val event = sampleEvent()
        val now = parseDateTime("2026-12-31 09:59")

        val fullStatus = resolver.resolve(event, event.capacity, now, timeZone)
        val availableStatus = resolver.resolve(event, event.capacity - 1, now, timeZone)

        assertEquals(EventStatus.FULL, fullStatus)
        assertEquals(EventStatus.UPCOMING, availableStatus)
    }

    private fun resolveAt(value: String, activeRegistrations: Int = 0): String =
        resolver.resolve(
            event = sampleEvent(),
            activeRegistrationCount = activeRegistrations,
            now = parseDateTime(value),
            timeZone = timeZone
        )

    private fun parseDateTime(value: String) =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            isLenient = false
            timeZone = this@EventStatusResolverTest.timeZone
        }.parse(value)!!

    private fun sampleEvent() = EventEntity(
        title = "Community gathering",
        description = "A local event",
        category = "Community",
        date = "2026-12-31",
        startTime = "10:00",
        endTime = "11:00",
        venue = "Main Hall",
        organizer = "Events Team",
        capacity = 3,
        registrationDeadline = "2026-12-30",
        status = EventStatus.UPCOMING
    )
}
