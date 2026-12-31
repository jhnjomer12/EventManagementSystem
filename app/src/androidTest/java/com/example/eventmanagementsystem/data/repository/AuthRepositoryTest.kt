package com.example.eventmanagementsystem.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.eventmanagementsystem.data.local.AppDatabase
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthRepositoryTest {
    @Test
    fun concurrentCaseInsensitiveDuplicateRegistrationsAllowOnlyOneAccount() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val repository = AuthRepository(database.userDao())
            val attempts = listOf(
                async(Dispatchers.IO) {
                    repository.registerUser("First Person", " Person@Example.com ", "test-password")
                },
                async(Dispatchers.IO) {
                    repository.registerUser("Second Person", "person@example.COM", "test-password")
                }
            ).map { it.await() }

            assertEquals(1, attempts.count { it.isSuccess })
            assertEquals(1, attempts.count { it.isFailure })
            val stored = database.userDao().getUserByEmail("person@example.com")
            assertNotNull(stored)
            assertEquals(UserRoles.PARTICIPANT, stored?.role)
        } finally {
            database.close()
        }
    }
}
