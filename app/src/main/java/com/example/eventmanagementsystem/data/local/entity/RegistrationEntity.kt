package com.example.eventmanagementsystem.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

object RegistrationStatus {
    const val REGISTERED = "REGISTERED"
    const val CANCELLED = "CANCELLED"
}

@Entity(tableName = "registrations")
data class RegistrationEntity(
    @PrimaryKey(autoGenerate = true)
    val registrationId: Long = 0L,
    val eventId: Long,
    val userId: Long,
    val participantName: String,
    val participantEmail: String,
    val registrationDate: String,
    val status: String
)
