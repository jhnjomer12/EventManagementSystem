package com.example.eventmanagementsystem.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import com.example.eventmanagementsystem.data.local.model.EventWithActiveRegistrationCount
import kotlinx.coroutines.flow.Flow

sealed class EventUpdateResult {
    object Updated : EventUpdateResult()
    object NotFound : EventUpdateResult()
    data class CapacityBelowActiveRegistrations(val activeCount: Int) : EventUpdateResult()
}

@Dao
interface EventDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvent(event: EventEntity): Long

    @Query(
        "UPDATE events SET title = :title, description = :description, category = :category, " +
            "date = :date, startTime = :startTime, endTime = :endTime, venue = :venue, " +
            "organizer = :organizer, capacity = :capacity, registrationDeadline = :registrationDeadline, " +
            "imageUrl = :imageUrl WHERE eventId = :eventId"
    )
    suspend fun updateEventFields(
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
    ): Int

    @Transaction
    suspend fun updateEvent(event: EventEntity): EventUpdateResult {
        if (getEventById(event.eventId) == null) {
            return EventUpdateResult.NotFound
        }
        val activeCount = getActiveRegistrationCountForEvent(event.eventId)
        if (event.capacity < activeCount) {
            return EventUpdateResult.CapacityBelowActiveRegistrations(activeCount)
        }
        return if (
            updateEventFields(
                eventId = event.eventId,
                title = event.title,
                description = event.description,
                category = event.category,
                date = event.date,
                startTime = event.startTime,
                endTime = event.endTime,
                venue = event.venue,
                organizer = event.organizer,
                capacity = event.capacity,
                registrationDeadline = event.registrationDeadline,
                imageUrl = event.imageUrl
            ) == 0
        ) {
            EventUpdateResult.NotFound
        } else {
            EventUpdateResult.Updated
        }
    }

    @Query(
        "DELETE FROM events WHERE eventId = :eventId " +
            "AND NOT EXISTS (SELECT 1 FROM registrations WHERE eventId = :eventId)"
    )
    suspend fun deleteEventIfUnregistered(eventId: Long): Int

    @Query("UPDATE events SET status = 'CANCELLED' WHERE eventId = :eventId")
    suspend fun cancelEvent(eventId: Long): Int

    @Query("SELECT * FROM events ORDER BY date ASC, startTime ASC")
    fun getAllEvents(): Flow<List<EventEntity>>

    @Query(
        "SELECT events.*, COUNT(registrations.registrationId) AS activeRegistrationCount " +
            "FROM events LEFT JOIN registrations ON registrations.eventId = events.eventId " +
            "AND registrations.status = '${RegistrationStatus.REGISTERED}' " +
            "WHERE (:query = '' OR events.title LIKE '%' || :query || '%' " +
            "OR events.category LIKE '%' || :query || '%') " +
            "AND (:category IS NULL OR events.category = :category) " +
            "GROUP BY events.eventId ORDER BY events.date ASC, events.startTime ASC"
    )
    fun observeEventsWithActiveRegistrationCounts(
        query: String,
        category: String?
    ): Flow<List<EventWithActiveRegistrationCount>>

    @Query(
        "SELECT DISTINCT category FROM events WHERE TRIM(category) != '' " +
            "ORDER BY category COLLATE NOCASE"
    )
    fun observeEventCategories(): Flow<List<String>>

    @Query("SELECT * FROM events WHERE eventId = :eventId LIMIT 1")
    suspend fun getEventById(eventId: Long): EventEntity?

    @Query(
        "SELECT COUNT(*) FROM registrations WHERE eventId = :eventId " +
            "AND status = '${RegistrationStatus.REGISTERED}'"
    )
    suspend fun getActiveRegistrationCountForEvent(eventId: Long): Int

    @Query("SELECT * FROM events WHERE eventId = :eventId LIMIT 1")
    fun observeEventById(eventId: Long): Flow<EventEntity?>

    @Query(
        "SELECT events.*, COUNT(registrations.registrationId) AS activeRegistrationCount " +
            "FROM events LEFT JOIN registrations ON registrations.eventId = events.eventId " +
            "AND registrations.status = '${RegistrationStatus.REGISTERED}' " +
            "WHERE events.eventId = :eventId GROUP BY events.eventId LIMIT 1"
    )
    fun observeEventWithActiveRegistrationCount(
        eventId: Long
    ): Flow<EventWithActiveRegistrationCount?>

    @Query("SELECT EXISTS (SELECT 1 FROM registrations WHERE eventId = :eventId)")
    fun observeHasRegistrationHistory(eventId: Long): Flow<Boolean>

    @Query("SELECT * FROM events WHERE title LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%'")
    fun searchEvents(query: String): Flow<List<EventEntity>>
}
