package com.example.eventmanagementsystem.data.repository

import com.example.eventmanagementsystem.data.local.dao.EventDao
import com.example.eventmanagementsystem.data.local.dao.EventUpdateResult
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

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
    private val userDao: UserDao
) {
    fun observeEvents(query: String = ""): Flow<List<EventEntity>> {
        return if (query.isBlank()) {
            eventDao.getAllEvents()
        } else {
            eventDao.searchEvents(query.trim())
        }
    }

    fun observeEvent(eventId: Long): Flow<EventEntity?> = eventDao.observeEventById(eventId)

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
}
