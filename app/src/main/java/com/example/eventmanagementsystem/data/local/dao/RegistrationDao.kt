package com.example.eventmanagementsystem.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import com.example.eventmanagementsystem.data.local.model.RegistrationHistoryItem
import kotlinx.coroutines.flow.Flow

@Dao
interface RegistrationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRegistration(registration: RegistrationEntity): Long

    @Query(
        "UPDATE registrations SET status = '${RegistrationStatus.CANCELLED}' " +
            "WHERE registrationId = :registrationId AND status = '${RegistrationStatus.REGISTERED}'"
    )
    suspend fun cancelActiveRegistration(registrationId: Long): Int

    @Query(
        "SELECT * FROM registrations WHERE userId = :userId " +
            "AND status = '${RegistrationStatus.REGISTERED}' ORDER BY registrationDate DESC, registrationId DESC"
    )
    fun getRegistrationsForUser(userId: Long): Flow<List<RegistrationEntity>>

    @Query(
        "SELECT * FROM registrations WHERE eventId = :eventId " +
            "AND status = '${RegistrationStatus.REGISTERED}' ORDER BY registrationDate ASC, registrationId ASC"
    )
    fun getRegistrationsForEvent(eventId: Long): Flow<List<RegistrationEntity>>

    @Query(
        "SELECT * FROM registrations WHERE userId = :userId " +
            "ORDER BY registrationDate DESC, registrationId DESC"
    )
    fun getRegistrationHistoryForUser(userId: Long): Flow<List<RegistrationEntity>>

    @Query(
        "SELECT * FROM registrations WHERE eventId = :eventId " +
            "ORDER BY registrationDate ASC, registrationId ASC"
    )
    fun getRegistrationHistoryForEvent(eventId: Long): Flow<List<RegistrationEntity>>

    @Query(
        "SELECT r.registrationId, r.eventId, e.title AS eventTitle, e.date AS eventDate, " +
            "e.startTime AS eventStartTime, e.venue AS eventVenue, r.participantName, " +
            "r.participantEmail, r.registrationDate, r.status " +
            "FROM registrations AS r LEFT JOIN events AS e ON e.eventId = r.eventId " +
            "WHERE r.userId = :userId ORDER BY r.registrationDate DESC, r.registrationId DESC"
    )
    fun getRegistrationHistoryItemsForUser(userId: Long): Flow<List<RegistrationHistoryItem>>

    @Query(
        "SELECT r.registrationId, r.eventId, e.title AS eventTitle, e.date AS eventDate, " +
            "e.startTime AS eventStartTime, e.venue AS eventVenue, r.participantName, " +
            "r.participantEmail, r.registrationDate, r.status " +
            "FROM registrations AS r LEFT JOIN events AS e ON e.eventId = r.eventId " +
            "WHERE r.eventId = :eventId AND r.status = '${RegistrationStatus.REGISTERED}' " +
            "ORDER BY r.registrationDate ASC, r.registrationId ASC"
    )
    fun getRegistrationItemsForEvent(eventId: Long): Flow<List<RegistrationHistoryItem>>

    @Query(
        "SELECT r.registrationId, r.eventId, e.title AS eventTitle, e.date AS eventDate, " +
            "e.startTime AS eventStartTime, e.venue AS eventVenue, r.participantName, " +
            "r.participantEmail, r.registrationDate, r.status " +
            "FROM registrations AS r LEFT JOIN events AS e ON e.eventId = r.eventId " +
            "WHERE r.eventId = :eventId ORDER BY r.registrationDate ASC, r.registrationId ASC"
    )
    fun getRegistrationHistoryItemsForEvent(eventId: Long): Flow<List<RegistrationHistoryItem>>

    @Query(
        "SELECT * FROM registrations WHERE userId = :userId AND eventId = :eventId " +
            "AND status = '${RegistrationStatus.REGISTERED}' LIMIT 1"
    )
    suspend fun getActiveRegistrationByUserAndEvent(
        userId: Long,
        eventId: Long
    ): RegistrationEntity?

    @Query(
        "SELECT * FROM registrations WHERE userId = :userId AND eventId = :eventId " +
            "AND status = '${RegistrationStatus.REGISTERED}' LIMIT 1"
    )
    fun observeActiveRegistrationByUserAndEvent(
        userId: Long,
        eventId: Long
    ): Flow<RegistrationEntity?>

    @Query("SELECT * FROM registrations WHERE userId = :userId AND eventId = :eventId LIMIT 1")
    suspend fun getRegistrationByUserAndEvent(userId: Long, eventId: Long): RegistrationEntity?

    @Query("SELECT * FROM registrations WHERE registrationId = :registrationId LIMIT 1")
    suspend fun getRegistrationById(registrationId: Long): RegistrationEntity?

    @Query(
        "SELECT COUNT(*) FROM registrations WHERE eventId = :eventId " +
            "AND status = '${RegistrationStatus.REGISTERED}'"
    )
    suspend fun getActiveRegistrationCountForEvent(eventId: Long): Int

    @Query(
        "SELECT COUNT(*) FROM registrations WHERE eventId = :eventId " +
            "AND status = '${RegistrationStatus.REGISTERED}'"
    )
    fun observeActiveRegistrationCountForEvent(eventId: Long): Flow<Int>
}
