package com.example.eventmanagementsystem.data.session

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserSessionStore @Inject constructor() {
    @Volatile
    private var authenticatedUserId: Long? = null

    fun startSession(userId: Long) {
        require(userId > INVALID_USER_ID)
        authenticatedUserId = userId
    }

    fun currentUserId(): Long? = authenticatedUserId

    fun clear() {
        authenticatedUserId = null
    }

    private companion object {
        const val INVALID_USER_ID = 0L
    }
}
