package com.example.eventmanagementsystem.data.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserSessionStoreTest {
    @Test
    fun sessionUsesOnlyAnAuthenticatedUserIdAndCanBeCleared() {
        val sessions = UserSessionStore()

        assertNull(sessions.currentUserId())
        sessions.startSession(27L)
        assertEquals(27L, sessions.currentUserId())
        sessions.clear()
        assertNull(sessions.currentUserId())
    }

    @Test(expected = IllegalArgumentException::class)
    fun sessionRejectsInvalidUserIds() {
        UserSessionStore().startSession(0L)
    }
}
