package com.example.eventmanagementsystem.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.eventmanagementsystem.data.local.AppDatabase
import com.example.eventmanagementsystem.data.local.dao.RegistrationDao
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import com.example.eventmanagementsystem.data.local.entity.UserEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegistrationRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var userDao: UserDao
    private lateinit var registrationDao: RegistrationDao
    private lateinit var repository: RegistrationRepository

    @Before
    fun createDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(AppDatabase.REGISTRATION_CONSTRAINTS_CALLBACK)
            .allowMainThreadQueries()
            .build()
        userDao = database.userDao()
        registrationDao = database.registrationDao()
        repository = RegistrationRepository(
            database,
            database.eventDao(),
            registrationDao,
            userDao
        )
        userDao.insertUser(sampleUser(PARTICIPANT_ID, UserRoles.PARTICIPANT))
        userDao.insertUser(sampleUser(SECOND_PARTICIPANT_ID, UserRoles.PARTICIPANT))
        userDao.insertUser(sampleUser(ADMIN_ID, UserRoles.ADMIN))
        Unit
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun registrationUsesStoredParticipantDetailsAndRejectsDuplicate() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())
        val id = repository.register(PARTICIPANT_ID, eventId)
        val stored = registrationDao.getRegistrationById(id)!!

        assertEquals("Participant $PARTICIPANT_ID", stored.participantName)
        assertEquals("user$PARTICIPANT_ID@example.test", stored.participantEmail)
        assertEquals(RegistrationStatus.REGISTERED, stored.status)
        assertEquals(1, registrationDao.getActiveRegistrationCountForEvent(eventId))

        try {
            repository.register(PARTICIPANT_ID, eventId)
            throw AssertionError("A participant cannot register twice")
        } catch (_: DuplicateActiveRegistrationException) {
        }
        assertEquals(1, registrationDao.getRegistrationHistoryForUser(PARTICIPANT_ID).first().size)
    }

    @Test
    fun registrationRequiresParticipantAndAvailableEvent() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())

        try {
            repository.register(ADMIN_ID, eventId)
            throw AssertionError("Administrators cannot register as participants")
        } catch (_: RegistrationAccessDeniedException) {
        }

        val cancelledId = database.eventDao().insertEvent(
            sampleEvent(title = "Cancelled").copy(status = EventStatus.CANCELLED)
        )
        assertRegistrationRejected<RegistrationUnavailableException> {
            repository.register(PARTICIPANT_ID, cancelledId)
        }

        val fullId = database.eventDao().insertEvent(sampleEvent(title = "Full", capacity = 1))
        repository.register(PARTICIPANT_ID, fullId)
        assertRegistrationRejected<EventAtCapacityException> {
            repository.register(SECOND_PARTICIPANT_ID, fullId)
        }

        val expiredId = database.eventDao().insertEvent(
            sampleEvent(title = "Expired").copy(registrationDeadline = "0001-01-01")
        )
        assertRegistrationRejected<RegistrationDeadlinePassedException> {
            repository.register(PARTICIPANT_ID, expiredId)
        }
    }

    @Test
    fun registrationIsRejectedAfterEventStartDespiteStoredUpcomingStatus() = runBlocking {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val startedId = database.eventDao().insertEvent(
            sampleEvent(title = "Already started").copy(
                date = today,
                startTime = "00:00",
                endTime = "23:59",
                registrationDeadline = today,
                status = EventStatus.UPCOMING
            )
        )

        assertRegistrationRejected<RegistrationUnavailableException> {
            repository.register(PARTICIPANT_ID, startedId)
        }
    }

    @Test
    fun cancellationPreservesHistoryAndAllowsANewRegistration() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())
        val firstId = repository.register(PARTICIPANT_ID, eventId)

        repository.cancel(PARTICIPANT_ID, firstId)
        val secondId = repository.register(PARTICIPANT_ID, eventId)

        val history = registrationDao.getRegistrationHistoryForUser(PARTICIPANT_ID).first()
        assertEquals(2, history.size)
        assertEquals(RegistrationStatus.CANCELLED, registrationDao.getRegistrationById(firstId)?.status)
        assertEquals(RegistrationStatus.REGISTERED, registrationDao.getRegistrationById(secondId)?.status)
        assertEquals(1, registrationDao.getActiveRegistrationCountForEvent(eventId))
    }

    @Test
    fun participantHistoryJoinsEventDetailsAndKeepsCancelledRows() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent(title = "History event"))
        val registrationId = repository.register(PARTICIPANT_ID, eventId)
        repository.cancel(PARTICIPANT_ID, registrationId)

        val history = repository.registrationHistoryForParticipant(PARTICIPANT_ID).first()

        assertEquals(1, history.size)
        assertEquals("History event", history.single().eventTitle)
        assertEquals("9999-12-31", history.single().eventDate)
        assertEquals(RegistrationStatus.CANCELLED, history.single().status)
    }

    @Test
    fun administratorCanMonitorEventHistoryButParticipantsCannot() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent(title = "Monitored event"))
        repository.register(PARTICIPANT_ID, eventId)

        val monitoredHistory =
            repository.registrationHistoryForEvent(ADMIN_ID, eventId).first()

        assertEquals(1, monitoredHistory.size)
        assertEquals("Participant $PARTICIPANT_ID", monitoredHistory.single().participantName)
        assertEquals("user$PARTICIPANT_ID@example.test", monitoredHistory.single().participantEmail)
        assertEquals("Monitored event", monitoredHistory.single().eventTitle)

        try {
            repository.registrationHistoryForEvent(PARTICIPANT_ID, eventId)
            throw AssertionError("Participants cannot read event-wide registration history")
        } catch (_: RegistrationAccessDeniedException) {
        }
    }

    @Test
    fun participantCannotCancelAnotherParticipantsRegistration() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())
        val registrationId = repository.register(PARTICIPANT_ID, eventId)

        try {
            repository.cancel(SECOND_PARTICIPANT_ID, registrationId)
            throw AssertionError("A participant cannot cancel another participant's registration")
        } catch (_: RegistrationOwnershipException) {
        }
        assertEquals(
            RegistrationStatus.REGISTERED,
            registrationDao.getRegistrationById(registrationId)?.status
        )
    }

    @Test
    fun concurrentRegistrationsNeverExceedCapacity() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent(capacity = 1))

        val outcomes = withContext(Dispatchers.IO) {
            listOf(PARTICIPANT_ID, SECOND_PARTICIPANT_ID).map { userId ->
                async { runCatching { repository.register(userId, eventId) }.isSuccess }
            }.awaitAll()
        }

        assertEquals(1, outcomes.count { it })
        assertEquals(1, registrationDao.getActiveRegistrationCountForEvent(eventId))
    }

    @Test
    fun concurrentEventDeletionCannotLeaveAnOrphanRegistration() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())

        val (registrationResult, deletedRows) = withContext(Dispatchers.IO) {
            val registration = async { runCatching { repository.register(PARTICIPANT_ID, eventId) } }
            val deletion = async { database.eventDao().deleteEventIfUnregistered(eventId) }
            registration.await() to deletion.await()
        }

        if (registrationResult.isSuccess) {
            assertEquals(0, deletedRows)
            assertTrue(database.eventDao().getEventById(eventId) != null)
            assertEquals(1, registrationDao.getRegistrationHistoryForEvent(eventId).first().size)
        } else {
            assertEquals(1, deletedRows)
            assertFalse(database.eventDao().getEventById(eventId) != null)
            assertTrue(registrationDao.getRegistrationHistoryForEvent(eventId).first().isEmpty())
        }
    }

    private inline fun <reified T : Throwable> assertRegistrationRejected(action: () -> Unit) {
        try {
            action()
            throw AssertionError("Expected ${T::class.java.simpleName}")
        } catch (error: Throwable) {
            if (error !is T) throw error
        }
    }

    private fun sampleEvent(
        title: String = "Sample event",
        capacity: Int = 40
    ) = EventEntity(
        title = title,
        description = "Event description",
        category = "Community",
        date = "9999-12-31",
        startTime = "10:00",
        endTime = "11:00",
        venue = "Main Hall",
        organizer = "Events Team",
        capacity = capacity,
        registrationDeadline = "9999-12-30",
        status = EventStatus.UPCOMING
    )

    private fun sampleUser(id: Long, role: String) = UserEntity(
        userId = id,
        fullName = "Participant $id",
        email = "user$id@example.test",
        passwordHash = byteArrayOf(1),
        passwordSalt = ByteArray(16),
        passwordIterations = 1000,
        role = role
    )

    private companion object {
        const val PARTICIPANT_ID = 20L
        const val SECOND_PARTICIPANT_ID = 21L
        const val ADMIN_ID = 10L
    }
}
