package com.example.eventmanagementsystem.data.local.model

data class RegistrationHistoryItem(
    val registrationId: Long,
    val eventId: Long,
    val eventTitle: String?,
    val eventDate: String?,
    val eventStartTime: String?,
    val eventVenue: String?,
    val participantName: String,
    val participantEmail: String,
    val registrationDate: String,
    val status: String
)
