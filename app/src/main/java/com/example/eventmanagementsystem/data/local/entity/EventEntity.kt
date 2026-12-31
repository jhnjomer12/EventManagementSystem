package com.example.eventmanagementsystem.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true)
    val eventId: Long = 0L,
    val title: String,
    val description: String,
    val category: String,
    val date: String,
    val startTime: String,
    val endTime: String,
    val venue: String,
    val organizer: String,
    val capacity: Int,
    val registrationDeadline: String,
    val status: String, // "UPCOMING", "ONGOING", "COMPLETED", "CANCELLED", "FULL"
    val imageUrl: String? = null
)
