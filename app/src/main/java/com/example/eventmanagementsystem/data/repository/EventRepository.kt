package com.example.eventmanagementsystem.data.repository

import com.example.eventmanagementsystem.data.local.dao.EventDao
import com.example.eventmanagementsystem.data.local.dao.EventUpdateResult
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.local.model.EventWithActiveRegistrationCount
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton
import java.util.Date
import java.util.TimeZone

object EventStatus {
    const val UPCOMING = "UPCOMING"
    const val ONGOING = "ONGOING"
    const val COMPLETED = "COMPLETED"
    const val CANCELLED = "CANCELLED"
    const val FULL = "FULL"
}

class EventAccessDeniedException : SecurityException("Administrator access required")

class EventNotFoundException : NoSuchElementException("Event not found")

class EventHasRegistrationsException :
    IllegalStateException("Events with registration history cannot be permanently deleted")

class EventCapacityBelowRegistrationsException(activeCount: Int) :
    IllegalArgumentException("Capacity cannot be lower than the $activeCount active registrations")

@Singleton
class EventRepository @Inject constructor(
    private val eventDao: EventDao,
    private val userDao: UserDao,
    private val eventStatusResolver: EventStatusResolver = EventStatusResolver()
) {
    fun observeEvents(query: String = ""): Flow<List<EventEntity>> =
        observeEvents(query, null, null)

    fun observeEvents(
        query: String,
        categoryFilter: String?,
        statusFilter: String?
    ): Flow<List<EventEntity>> =
        combine(
            eventDao.observeEventsWithActiveRegistrationCounts(
                query = query.trim(),
                category = categoryFilter
            ),
            statusRefreshFlow()
        ) { events, now ->
            val timeZone = TimeZone.getDefault()
            events.map { it.withResolvedStatus(now, timeZone) }
                .filter { statusFilter.isNullOrBlank() || it.status == statusFilter }
        }

    fun observeCategories(): Flow<List<String>> = eventDao.observeEventCategories()

    fun observeEvent(eventId: Long): Flow<EventEntity?> =
        combine(
            eventDao.observeEventWithActiveRegistrationCount(eventId),
            statusRefreshFlow()
        ) { event, now ->
            event?.withResolvedStatus(now, TimeZone.getDefault())
        }

    fun observeHasRegistrationHistory(eventId: Long): Flow<Boolean> =
        eventDao.observeHasRegistrationHistory(eventId)

    suspend fun getUserRole(userId: Long): String? = userDao.getUserById(userId)?.role

    suspend fun createEvent(requesterId: Long, event: EventEntity): Long {
        requireAdministrator(requesterId)
        return eventDao.insertEvent(
            event.copy(
                eventId = 0L,
                status = EventStatus.UPCOMING
            )
        )
    }

    suspend fun updateEvent(requesterId: Long, event: EventEntity) {
        requireAdministrator(requesterId)
        when (val result = eventDao.updateEvent(event)) {
            EventUpdateResult.Updated -> Unit
            EventUpdateResult.NotFound -> throw EventNotFoundException()
            is EventUpdateResult.CapacityBelowActiveRegistrations ->
                throw EventCapacityBelowRegistrationsException(result.activeCount)
        }
    }

    suspend fun cancelEvent(requesterId: Long, eventId: Long) {
        requireAdministrator(requesterId)
        if (eventDao.cancelEvent(eventId) == 0) {
            throw EventNotFoundException()
        }
    }

    suspend fun deleteEvent(requesterId: Long, eventId: Long) {
        requireAdministrator(requesterId)
        if (eventDao.deleteEventIfUnregistered(eventId) == 0) {
            if (eventDao.getEventById(eventId) == null) {
                throw EventNotFoundException()
            }
            throw EventHasRegistrationsException()
        }
    }

    private suspend fun requireAdministrator(userId: Long) {
        if (userDao.getUserById(userId)?.role != UserRoles.ADMIN) {
            throw EventAccessDeniedException()
        }
    }

    private fun EventWithActiveRegistrationCount.withResolvedStatus(
        now: Date,
        timeZone: TimeZone
    ): EventEntity = event.copy(
        status = eventStatusResolver.resolve(
            event = event,
            activeRegistrationCount = activeRegistrationCount,
            now = now,
            timeZone = timeZone
        )
    )

    private fun statusRefreshFlow(): Flow<Date> = flow {
        while (true) {
            emit(Date())
            delay(STATUS_REFRESH_INTERVAL_MILLIS)
        }
    }

    private companion object {
        const val STATUS_REFRESH_INTERVAL_MILLIS = 30_000L
    }
}
