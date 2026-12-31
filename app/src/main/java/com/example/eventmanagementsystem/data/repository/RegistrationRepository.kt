package com.example.eventmanagementsystem.data.repository

import androidx.room.withTransaction
import com.example.eventmanagementsystem.data.local.AppDatabase
import com.example.eventmanagementsystem.data.local.dao.EventDao
import com.example.eventmanagementsystem.data.local.dao.RegistrationDao
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.local.model.RegistrationHistoryItem
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

class RegistrationAccessDeniedException :
    SecurityException("The stored account does not have permission for this action")

class RegistrationUserNotFoundException : NoSuchElementException("Account not found")

class RegistrationEventNotFoundException : NoSuchElementException("Event not found")

class RegistrationUnavailableException : IllegalStateException("This event is not available for registration")

class RegistrationDeadlinePassedException : IllegalStateException("The registration deadline has passed")

class EventAtCapacityException : IllegalStateException("This event has reached capacity")

class DuplicateActiveRegistrationException :
    IllegalStateException("You already have an active registration for this event")

class RegistrationNotFoundException : NoSuchElementException("Registration not found")

class RegistrationOwnershipException :
    SecurityException("You can only cancel your own registration")

class RegistrationAlreadyCancelledException :
    IllegalStateException("This registration is already cancelled")

@Singleton
class RegistrationRepository @Inject constructor(
    private val database: AppDatabase,
    private val eventDao: EventDao,
    private val registrationDao: RegistrationDao,
    private val userDao: UserDao,
    private val eventStatusResolver: EventStatusResolver = EventStatusResolver()
) {
    suspend fun register(userId: Long, eventId: Long): Long = database.withTransaction {
        val participant = requireParticipant(userId)
        val event = eventDao.getEventById(eventId) ?: throw RegistrationEventNotFoundException()
        val activeCount = registrationDao.getActiveRegistrationCountForEvent(eventId)
        val now = Date()
        val resolvedStatus = eventStatusResolver.resolve(event, activeCount, now)
        if (resolvedStatus != EventStatus.UPCOMING && resolvedStatus != EventStatus.FULL) {
            throw RegistrationUnavailableException()
        }

        val today = currentDate(now)
        if (!isRegistrationDeadlineOpen(event.registrationDeadline, today)) {
            throw RegistrationDeadlinePassedException()
        }
        if (registrationDao.getActiveRegistrationByUserAndEvent(userId, eventId) != null) {
            throw DuplicateActiveRegistrationException()
        }

        if (resolvedStatus == EventStatus.FULL) {
            throw EventAtCapacityException()
        }

        registrationDao.insertRegistration(
            RegistrationEntity(
                eventId = eventId,
                userId = participant.userId,
                participantName = participant.fullName,
                participantEmail = participant.email,
                registrationDate = today,
                status = RegistrationStatus.REGISTERED
            )
        )
    }

    suspend fun cancel(userId: Long, registrationId: Long) {
        database.withTransaction {
            val participant = requireParticipant(userId)
            val registration = registrationDao.getRegistrationById(registrationId)
                ?: throw RegistrationNotFoundException()
            if (registration.userId != participant.userId) {
                throw RegistrationOwnershipException()
            }
            if (registration.status != RegistrationStatus.REGISTERED) {
                throw RegistrationAlreadyCancelledException()
            }
            if (registrationDao.cancelActiveRegistration(registrationId) == 0) {
                throw RegistrationAlreadyCancelledException()
            }
        }
    }

    suspend fun registrationHistoryForParticipant(userId: Long): Flow<List<RegistrationHistoryItem>> {
        requireParticipant(userId)
        return registrationDao.getRegistrationHistoryItemsForUser(userId)
    }

    suspend fun registrationsForEvent(
        requesterId: Long,
        eventId: Long
    ): Flow<List<RegistrationHistoryItem>> {
        requireAdministrator(requesterId)
        if (eventDao.getEventById(eventId) == null) {
            throw RegistrationEventNotFoundException()
        }
        return registrationDao.getRegistrationItemsForEvent(eventId)
    }

    suspend fun registrationHistoryForEvent(
        requesterId: Long,
        eventId: Long
    ): Flow<List<RegistrationHistoryItem>> {
        requireAdministrator(requesterId)
        if (eventDao.getEventById(eventId) == null) {
            throw RegistrationEventNotFoundException()
        }
        return registrationDao.getRegistrationHistoryItemsForEvent(eventId)
    }

    fun observeActiveCount(eventId: Long): Flow<Int> =
        registrationDao.observeActiveRegistrationCountForEvent(eventId)

    fun isRegistrationDeadlineOpen(deadline: String): Boolean =
        isRegistrationDeadlineOpen(deadline, currentDate())

    suspend fun observeParticipantRegistration(
        userId: Long,
        eventId: Long
    ): Flow<RegistrationEntity?> {
        requireParticipant(userId)
        if (eventDao.getEventById(eventId) == null) {
            throw RegistrationEventNotFoundException()
        }
        return registrationDao.observeActiveRegistrationByUserAndEvent(userId, eventId)
    }

    private suspend fun requireParticipant(userId: Long) =
        userDao.getUserById(userId)?.also {
            if (it.role != UserRoles.PARTICIPANT) {
                throw RegistrationAccessDeniedException()
            }
        } ?: throw RegistrationUserNotFoundException()

    private suspend fun requireAdministrator(userId: Long) {
        if (userDao.getUserById(userId)?.role != UserRoles.ADMIN) {
            throw RegistrationAccessDeniedException()
        }
    }

    private fun currentDate(date: Date = Date()): String =
        SimpleDateFormat(DATE_PATTERN, Locale.US).format(date)

    private fun isRegistrationDeadlineOpen(deadline: String, today: String): Boolean {
        if (deadline.isBlank()) return false
        val formatter = SimpleDateFormat(DATE_PATTERN, Locale.US).apply {
            isLenient = false
        }
        val parsed = formatter.parse(deadline) ?: return false
        return formatter.format(parsed) == deadline && today <= deadline
    }

    private companion object {
        const val DATE_PATTERN = "yyyy-MM-dd"
    }
}
