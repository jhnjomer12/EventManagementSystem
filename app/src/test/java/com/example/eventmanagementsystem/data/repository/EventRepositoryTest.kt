package com.example.eventmanagementsystem.data.repository

import com.example.eventmanagementsystem.data.local.dao.EventDao
import com.example.eventmanagementsystem.data.local.dao.EventUpdateResult
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.UserEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.ui.events.EventAccessState
import com.example.eventmanagementsystem.ui.events.EventOperationState
import com.example.eventmanagementsystem.ui.events.EventViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.lifecycle.ViewModelStore

class EventRepositoryTest {
    @Test
    fun createForcesUpcomingStatusAndNewIdentity() = kotlinx.coroutines.runBlocking {
        val eventDao = FakeEventDao()
        val repository = EventRepository(eventDao, fakeUserDao())

        val id = repository.createEvent(
            ADMIN_ID,
            sampleEvent().copy(eventId = 99L, status = EventStatus.CANCELLED)
        )

        assertEquals(1L, id)
        assertEquals(id, eventDao.getEventById(id)?.eventId)
        assertEquals(EventStatus.UPCOMING, eventDao.getEventById(id)?.status)
    }

    @Test
    fun participantCannotCreateEvents() = kotlinx.coroutines.runBlocking {
        val repository = EventRepository(FakeEventDao(), fakeUserDao())

        try {
            repository.createEvent(PARTICIPANT_ID, sampleEvent())
            throw AssertionError("A participant must not be able to create events")
        } catch (_: EventAccessDeniedException) {
        }
    }

    @Test
    fun registeredEventCanBeCancelledButNotPermanentlyDeleted() = kotlinx.coroutines.runBlocking {
        val eventDao = FakeEventDao()
        val repository = EventRepository(eventDao, fakeUserDao())
        val eventId = eventDao.insertEvent(sampleEvent())
        eventDao.associateRegistration(eventId)

        repository.cancelEvent(ADMIN_ID, eventId)
        assertEquals(EventStatus.CANCELLED, eventDao.getEventById(eventId)?.status)

        try {
            repository.deleteEvent(ADMIN_ID, eventId)
            throw AssertionError("An event with registration history must not be deleted")
        } catch (_: EventHasRegistrationsException) {
        }
        assertEquals(true, eventDao.hasRegistrationHistory(eventId))
        assertTrue(eventDao.getEventById(eventId) != null)
    }

    @Test
    fun updateRequiresAdministratorAndPreservesCancellationStatus() = kotlinx.coroutines.runBlocking {
        val eventDao = FakeEventDao()
        val repository = EventRepository(eventDao, fakeUserDao())
        val eventId = repository.createEvent(ADMIN_ID, sampleEvent())
        repository.cancelEvent(ADMIN_ID, eventId)
        val cancelled = eventDao.getEventById(eventId)!!

        repository.updateEvent(
            ADMIN_ID,
            cancelled.copy(title = "Updated title", status = EventStatus.UPCOMING)
        )
        assertEquals("Updated title", eventDao.getEventById(eventId)?.title)
        assertEquals(EventStatus.CANCELLED, eventDao.getEventById(eventId)?.status)

        try {
            repository.updateEvent(PARTICIPANT_ID, cancelled)
            throw AssertionError("A participant must not be able to edit events")
        } catch (_: EventAccessDeniedException) {
        }
    }

    @Test
    fun eventCapacityCannotBeLoweredBelowActiveRegistrations() = kotlinx.coroutines.runBlocking {
        val eventDao = FakeEventDao()
        val repository = EventRepository(eventDao, fakeUserDao())
        val eventId = repository.createEvent(ADMIN_ID, sampleEvent())
        eventDao.associateRegistration(eventId)

        try {
            repository.updateEvent(
                ADMIN_ID,
                eventDao.getEventById(eventId)!!.copy(capacity = 0)
            )
            throw AssertionError("Capacity cannot be lower than active registrations")
        } catch (_: EventCapacityBelowRegistrationsException) {
        }

        assertEquals(40, eventDao.getEventById(eventId)?.capacity)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun viewModelLoadsRoleAndRejectsParticipantMutation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val eventDao = FakeEventDao()
        val repository = EventRepository(eventDao, fakeUserDao())
        val event = sampleEvent()
        eventDao.insertEvent(event)
        val viewModel = EventViewModel(repository)
        val viewModelStore = ViewModelStore().apply {
            put("event-view-model", viewModel)
        }

        try {
            viewModel.observeEvents(PARTICIPANT_ID)
            advanceUntilIdle()
            assertEquals(
                EventAccessState.Ready(UserRoles.PARTICIPANT),
                viewModel.accessState.value
            )
            assertEquals(1, viewModel.events.value.size)

            viewModel.createEvent(PARTICIPANT_ID, sampleEvent())
            advanceUntilIdle()
            assertTrue(viewModel.operationState.value is EventOperationState.Error)
        } finally {
            viewModelStore.clear()
            Dispatchers.resetMain()
        }
    }

    private fun fakeUserDao(): UserDao = FakeUserDao(
        listOf(
            sampleUser(ADMIN_ID, UserRoles.ADMIN),
            sampleUser(PARTICIPANT_ID, UserRoles.PARTICIPANT)
        )
    )

    private companion object {
        const val ADMIN_ID = 10L
        const val PARTICIPANT_ID = 20L
    }
}

private fun sampleEvent(
    eventId: Long = 0L,
    title: String = "Sample event",
    status: String = EventStatus.UPCOMING
) = EventEntity(
    eventId = eventId,
    title = title,
    description = "Event description",
    category = "Community",
    date = "2026-12-31",
    startTime = "10:00",
    endTime = "11:00",
    venue = "Main Hall",
    organizer = "Events Team",
    capacity = 40,
    registrationDeadline = "2026-12-30",
    status = status
)

private fun sampleUser(id: Long, role: String) = UserEntity(
    userId = id,
    fullName = "Test User",
    email = "user$id@example.test",
    passwordHash = byteArrayOf(1),
    passwordSalt = ByteArray(16),
    passwordIterations = 1,
    role = role
)

private class FakeUserDao(users: List<UserEntity>) : UserDao {
    private val byId = users.associateBy { it.userId }

    override suspend fun insertUser(user: UserEntity): Long =
        throw UnsupportedOperationException("Not needed by this test")

    override suspend fun getUserByEmail(email: String): UserEntity? =
        byId.values.firstOrNull { it.email == email }

    override suspend fun getUserById(userId: Long): UserEntity? = byId[userId]
}

private class FakeEventDao : EventDao {
    private val mutableEvents = MutableStateFlow<List<EventEntity>>(emptyList())
    private val registeredEventIds = MutableStateFlow<Set<Long>>(emptySet())
    private var nextId = 1L

    override suspend fun insertEvent(event: EventEntity): Long {
        val created = event.copy(eventId = nextId++)
        mutableEvents.value = mutableEvents.value + created
        return created.eventId
    }

    override suspend fun updateEventFields(
        eventId: Long,
        title: String,
        description: String,
        category: String,
        date: String,
        startTime: String,
        endTime: String,
        venue: String,
        organizer: String,
        capacity: Int,
        registrationDeadline: String,
        imageUrl: String?
    ): Int {
        val current = getEventById(eventId) ?: return 0
        val updated = current.copy(
            title = title,
            description = description,
            category = category,
            date = date,
            startTime = startTime,
            endTime = endTime,
            venue = venue,
            organizer = organizer,
            capacity = capacity,
            registrationDeadline = registrationDeadline,
            imageUrl = imageUrl
        )
        mutableEvents.value = mutableEvents.value.map { if (it.eventId == eventId) updated else it }
        return 1
    }

    override suspend fun getActiveRegistrationCountForEvent(eventId: Long): Int =
        if (registeredEventIds.value.contains(eventId)) 1 else 0

    override suspend fun deleteEventIfUnregistered(eventId: Long): Int {
        if (getEventById(eventId) == null || registeredEventIds.value.contains(eventId)) return 0
        mutableEvents.value = mutableEvents.value.filterNot { it.eventId == eventId }
        return 1
    }

    override suspend fun cancelEvent(eventId: Long): Int {
        if (getEventById(eventId) == null) return 0
        mutableEvents.value = mutableEvents.value.map {
            if (it.eventId == eventId) it.copy(status = EventStatus.CANCELLED) else it
        }
        return 1
    }

    override fun getAllEvents(): Flow<List<EventEntity>> = mutableEvents

    override suspend fun getEventById(eventId: Long): EventEntity? =
        mutableEvents.value.firstOrNull { it.eventId == eventId }

    override fun observeEventById(eventId: Long): Flow<EventEntity?> =
        mutableEvents.map { events -> events.firstOrNull { it.eventId == eventId } }

    override fun observeHasRegistrationHistory(eventId: Long): Flow<Boolean> =
        registeredEventIds.map { ids -> ids.contains(eventId) }

    override fun searchEvents(query: String): Flow<List<EventEntity>> =
        mutableEvents.map { events ->
            events.filter { it.title.contains(query, ignoreCase = true) }
        }

    fun associateRegistration(eventId: Long) {
        registeredEventIds.value = registeredEventIds.value + eventId
    }

    fun hasRegistrationHistory(eventId: Long): Boolean =
        registeredEventIds.value.contains(eventId)
}

