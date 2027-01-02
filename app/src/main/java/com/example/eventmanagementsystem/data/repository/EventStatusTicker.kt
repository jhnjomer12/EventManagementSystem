package com.example.eventmanagementsystem.data.repository

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

interface EventStatusTicker {
    fun ticks(): Flow<Date>
}

@Singleton
class SystemEventStatusTicker @Inject constructor() : EventStatusTicker {
    override fun ticks(): Flow<Date> = flow {
        while (true) {
            emit(Date())
            delay(STATUS_REFRESH_INTERVAL_MILLIS)
        }
    }

    private companion object {
        const val STATUS_REFRESH_INTERVAL_MILLIS = 30_000L
    }
}
