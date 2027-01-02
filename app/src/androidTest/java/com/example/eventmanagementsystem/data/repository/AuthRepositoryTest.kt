package com.example.eventmanagementsystem.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.eventmanagementsystem.data.local.AppDatabase
import com.example.eventmanagementsystem.data.local.entity.UserEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.security.EmailNormalizer
import com.example.eventmanagementsystem.data.security.PasswordHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: AuthRepository

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AuthRepository(database.userDao())
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun concurrentCaseInsensitiveDuplicateRegistrationsAllowOnlyOneAccount() = runBlocking {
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
    }

    @Test
    fun successfulLoginNormalizesEmailAndVerifiesTheStoredHash() = runBlocking {
        val password = "participant-test-password"
        val registration = repository.registerUser(
            "Test Participant",
            " Person@Example.com ",
            password
        )
        assertTrue(registration.isSuccess)

        val stored = database.userDao().getUserByEmail("person@example.com")
        assertNotNull(stored)
        assertTrue(
            PasswordHasher.verify(
                password,
                stored!!.passwordHash,
                stored.passwordSalt,
                stored.passwordIterations
            )
        )

        val login = repository.loginUser("  PERSON@EXAMPLE.COM ", password)

        assertTrue(login.isSuccess)
        assertEquals(registration.getOrThrow().userId, login.getOrThrow().userId)
        assertEquals(UserRoles.PARTICIPANT, login.getOrThrow().role)
    }

    @Test
    fun incorrectPasswordIsRejected() = runBlocking {
        repository.registerUser("Test Participant", "person@example.com", "correct-test-password")

        val result = repository.loginUser("person@example.com", "incorrect-test-password")

        assertFalse(result.isSuccess)
        assertEquals("Incorrect password", result.exceptionOrNull()?.message)
    }

    @Test
    fun unknownEmailIsRejected() = runBlocking {
        val result = repository.loginUser("unknown@example.com", "any-test-password")

        assertFalse(result.isSuccess)
        assertEquals("Account not found with this email", result.exceptionOrNull()?.message)
    }

    @Test
    fun registrationRejectsBlankEmailAndTooShortPassword() = runBlocking {
        val blankEmail = repository.registerUser("Test Participant", "  ", "valid-test-password")
        val shortPassword = repository.registerUser("Test Participant", "person@example.com", "short")

        assertFalse(blankEmail.isSuccess)
        assertEquals("Email is required", blankEmail.exceptionOrNull()?.message)
        assertFalse(shortPassword.isSuccess)
        assertEquals(
            "Password must be at least 8 characters",
            shortPassword.exceptionOrNull()?.message
        )
    }

    @Test
    fun loginPreservesProvisionedAdministratorRole() = runBlocking {
        val password = "administrator-test-password"
        val digest = PasswordHasher.hash(password)
        val adminId = database.userDao().insertUser(
            UserEntity(
                fullName = "Test Administrator",
                email = EmailNormalizer.normalize(" Admin@Example.com "),
                passwordHash = digest.hash,
                passwordSalt = digest.salt,
                passwordIterations = digest.iterations,
                role = UserRoles.ADMIN
            )
        )

        val result = repository.loginUser("admin@example.COM", password)

        assertTrue(result.isSuccess)
        assertEquals(adminId, result.getOrThrow().userId)
        assertEquals(UserRoles.ADMIN, result.getOrThrow().role)
    }
}
