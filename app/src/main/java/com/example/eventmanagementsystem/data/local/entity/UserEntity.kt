package com.example.eventmanagementsystem.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object UserRoles {
    const val ADMIN = "ADMIN"
    const val PARTICIPANT = "PARTICIPANT"
}

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true)
    val userId: Long = 0L,
    val fullName: String,
    val email: String,
    val passwordHash: ByteArray,
    val passwordSalt: ByteArray,
    val passwordIterations: Int,
    val role: String
)
