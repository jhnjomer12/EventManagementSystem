package com.example.eventmanagementsystem.data.local.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.example.eventmanagementsystem.data.local.entity.EventEntity

data class EventWithActiveRegistrationCount(
    @Embedded val event: EventEntity,
    @ColumnInfo(name = "activeRegistrationCount")
    val activeRegistrationCount: Int
)
