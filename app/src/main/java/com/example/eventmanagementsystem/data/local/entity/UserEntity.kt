package com.example.eventmanagementsystem.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey(autoGenerate = true)
    val userId: Long = 0L,
    val fullName: String,
    val email: String,
    val password: String,
    val role: String // "ADMIN" or "PARTICIPANT"
)
