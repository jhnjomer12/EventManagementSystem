package com.example.eventmanagementsystem.data.local.dao

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.eventmanagementsystem.data.local.AppDatabase
import com.example.eventmanagementsystem.data.local.AppDatabase.Companion.REGISTRATION_CONSTRAINTS_CALLBACK
import com.example.eventmanagementsystem.data.local.dao.EventUpdateResult
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventDaoTest {
    private lateinit var database: AppDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(REGISTRATION_CONSTRAINTS_CALLBACK)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun duplicateEventIdInsertAbortsInsteadOfReplacingExistingEvent() = runBlocking {
        val firstId = database.eventDao().insertEvent(sampleEvent())

        try {
            database.eventDao().insertEvent(sampleEvent(eventId = firstId, title = "Replacement"))
            throw AssertionError("A duplicate event ID must abort insertion")
        } catch (_: SQLiteConstraintException) {
        }

        assertEquals("Sample event", database.eventDao().getEventById(firstId)?.title)
    }

    @Test
    fun cancellationPreservesRegistrationAndHistoryBlocksPermanentDelete() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())
        database.registrationDao().insertRegistration(
            RegistrationEntity(
                eventId = eventId,
                userId = 7L,
                participantName = "Participant",
                participantEmail = "participant@example.test",
                registrationDate = "2026-01-01",
                status = "CANCELLED"
            )
        )

        assertEquals(true, database.eventDao().observeHasRegistrationHistory(eventId).first())
        assertEquals(0, database.eventDao().deleteEventIfUnregistered(eventId))
        assertEquals(1, database.eventDao().cancelEvent(eventId))
        assertEquals("CANCELLED", database.eventDao().getEventById(eventId)?.status)
        assertNotNull(
            database.registrationDao().getRegistrationByUserAndEvent(7L, eventId)
        )
    }

    @Test
    fun permanentDeleteSucceedsOnlyWithoutRegistrationHistory() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())

        assertEquals(1, database.eventDao().deleteEventIfUnregistered(eventId))
        assertNull(database.eventDao().getEventById(eventId))
    }

    @Test
    fun updateReturnsAffectedRowsAndCannotUndoCancellation() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())
        assertEquals(1, database.eventDao().cancelEvent(eventId))
        val cancelled = database.eventDao().getEventById(eventId)!!

        assertEquals(
            EventUpdateResult.Updated,
            database.eventDao().updateEvent(cancelled.copy(title = "Updated event", status = "UPCOMING"))
        )
        assertEquals("Updated event", database.eventDao().getEventById(eventId)?.title)
        assertEquals("CANCELLED", database.eventDao().getEventById(eventId)?.status)
        assertEquals(
            EventUpdateResult.NotFound,
            database.eventDao().updateEvent(cancelled.copy(eventId = eventId + 100L))
        )
    }

    @Test
    fun eventCapacityCannotBeReducedBelowActiveRegistrationCount() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())
        database.registrationDao().insertRegistration(
            RegistrationEntity(
                eventId = eventId,
                userId = 7L,
                participantName = "Participant",
                participantEmail = "participant@example.test",
                registrationDate = "2026-01-01",
                status = RegistrationStatus.REGISTERED
            )
        )

        assertEquals(
            EventUpdateResult.CapacityBelowActiveRegistrations(1),
            database.eventDao().updateEvent(sampleEvent(eventId).copy(capacity = 0))
        )
        assertEquals(40, database.eventDao().getEventById(eventId)?.capacity)
    }

    @Test
    fun eventListCountFlowTracksActiveRegistrationChanges() = runBlocking {
        val eventId = database.eventDao().insertEvent(sampleEvent())
        val initialCount = CompletableDeferred<Int>()
        val registeredCount = CompletableDeferred<Int>()
        val cancelledCount = CompletableDeferred<Int>()
        var emissionIndex = 0

        val collection = launch {
            database.eventDao().observeEventsWithActiveRegistrationCounts("", null)
                .take(3)
                .collect { events ->
                    val count = events.single().activeRegistrationCount
                    when (emissionIndex++) {
                        0 -> initialCount.complete(count)
                        1 -> registeredCount.complete(count)
                        2 -> cancelledCount.complete(count)
                    }
                }
        }

        assertEquals(0, withTimeout(5_000) { initialCount.await() })
        val registrationId = database.registrationDao().insertRegistration(
            RegistrationEntity(
                eventId = eventId,
                userId = 7L,
                participantName = "Participant",
                participantEmail = "participant@example.test",
                registrationDate = "2026-01-01",
                status = RegistrationStatus.REGISTERED
            )
        )
        assertEquals(1, withTimeout(5_000) { registeredCount.await() })

        database.registrationDao().cancelActiveRegistration(registrationId)
        assertEquals(0, withTimeout(5_000) { cancelledCount.await() })
        collection.join()
    }

    @Test
    fun eventSearchMatchesTitleAndCategoryAndCombinesWithCategoryFilter() = runBlocking {
        val titleMatch = database.eventDao().insertEvent(
            sampleEvent(title = "Robotics Expo").copy(category = "Science")
        )
        val categoryMatch = database.eventDao().insertEvent(
            sampleEvent(title = "Community Gathering").copy(category = "Robotics")
        )
        val combinedMatch = database.eventDao().insertEvent(
            sampleEvent(title = "Community Meetup").copy(category = "Community")
        )
        database.eventDao().insertEvent(
            sampleEvent(title = "Community Meetup - Arts").copy(category = "Arts")
        )

        assertEquals(
            setOf(titleMatch, categoryMatch),
            database.eventDao()
                .observeEventsWithActiveRegistrationCounts("robotics", null)
                .first()
                .map { it.event.eventId }
                .toSet()
        )
        assertEquals(
            listOf(combinedMatch),
            database.eventDao()
                .observeEventsWithActiveRegistrationCounts("Meetup", "Community")
                .first()
                .map { it.event.eventId }
        )
    }

    private fun sampleEvent(eventId: Long = 0L, title: String = "Sample event") = EventEntity(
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
        status = "UPCOMING"
    )
}
