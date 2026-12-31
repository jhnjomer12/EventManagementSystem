package com.example.eventmanagementsystem.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RegistrationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRegistration(registration: RegistrationEntity): Long

    @Update
    suspend fun updateRegistration(registration: RegistrationEntity)

    @Query("SELECT * FROM registrations WHERE userId = :userId AND status = 'REGISTERED'")
    fun getRegistrationsForUser(userId: Long): Flow<List<RegistrationEntity>>

    @Query("SELECT * FROM registrations WHERE eventId = :eventId AND status = 'REGISTERED'")
    fun getRegistrationsForEvent(eventId: Long): Flow<List<RegistrationEntity>>

    @Query("SELECT * FROM registrations WHERE userId = :userId AND eventId = :eventId LIMIT 1")
    suspend fun getRegistrationByUserAndEvent(userId: Long, eventId: Long): RegistrationEntity?
}
