package com.example.eventmanagementsystem.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.security.PasswordHasher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AppDatabaseRegistrationMigrationTest {
    private lateinit var context: Context
    private lateinit var databaseName: String
    private var database: AppDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        databaseName = "registration-migration-${UUID.randomUUID()}.db"
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun migrationOneToTwoPreservesAccountsNormalizesEmailsAndHashesPasswords() = runBlocking {
        val participantPassword = "legacy-participant-password"
        val administratorPassword = "legacy-administrator-password"
        createVersionOneDatabase(
            listOf(
                legacyUser(
                    id = PARTICIPANT_USER_ID,
                    fullName = "Legacy Participant",
                    email = " Participant@Example.com ",
                    password = participantPassword,
                    role = UserRoles.PARTICIPANT
                ),
                legacyUser(
                    id = ADMIN_USER_ID,
                    fullName = "Legacy Administrator",
                    email = "ADMIN@Example.com",
                    password = administratorPassword,
                    role = UserRoles.ADMIN
                )
            )
        )

        val upgraded = openCurrentDatabase()
        val participant = upgraded.userDao().getUserById(PARTICIPANT_USER_ID)
        val administrator = upgraded.userDao().getUserById(ADMIN_USER_ID)

        assertNotNull(participant)
        assertNotNull(administrator)
        assertEquals(UserRoles.PARTICIPANT, participant?.role)
        assertEquals(UserRoles.ADMIN, administrator?.role)
        assertEquals("participant@example.com", participant?.email)
        assertEquals("admin@example.com", administrator?.email)
        assertEquals(32, participant?.passwordHash?.size)
        assertEquals(16, participant?.passwordSalt?.size)
        assertEquals(PasswordHasher.ITERATIONS, participant?.passwordIterations)
        assertEquals(32, administrator?.passwordHash?.size)
        assertEquals(16, administrator?.passwordSalt?.size)
        assertEquals(PasswordHasher.ITERATIONS, administrator?.passwordIterations)
        assertTrue(
            PasswordHasher.verify(
                participantPassword,
                participant!!.passwordHash,
                participant.passwordSalt,
                participant.passwordIterations
            )
        )
        assertTrue(
            PasswordHasher.verify(
                administratorPassword,
                administrator!!.passwordHash,
                administrator.passwordSalt,
                administrator.passwordIterations
            )
        )
        assertFalse(
            PasswordHasher.verify(
                participantPassword,
                administrator.passwordHash,
                administrator.passwordSalt,
                administrator.passwordIterations
            )
        )
        assertEquals(3, upgraded.openHelper.writableDatabase.version)
    }

    @Test
    fun migrationOneToTwoRejectsNormalizedEmailCollisionsWithoutChangingLegacyAccounts() {
        createVersionOneDatabase(
            listOf(
                legacyUser(
                    id = PARTICIPANT_USER_ID,
                    fullName = "First Legacy Account",
                    email = "Person@Example.com",
                    password = "first-synthetic-password",
                    role = UserRoles.PARTICIPANT
                ),
                legacyUser(
                    id = ADMIN_USER_ID,
                    fullName = "Second Legacy Account",
                    email = " person@example.COM ",
                    password = "second-synthetic-password",
                    role = UserRoles.ADMIN
                )
            )
        )

        val attemptedUpgrade = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .addCallback(AppDatabase.REGISTRATION_CONSTRAINTS_CALLBACK)
            .allowMainThreadQueries()
            .build()
        database = attemptedUpgrade

        val failure = runCatching { attemptedUpgrade.openHelper.writableDatabase }.exceptionOrNull()
        assertNotNull(failure)
        assertTrue(
            generateSequence(failure) { it.cause }
                .mapNotNull { it.message }
                .any { it.contains("collide after normalization") }
        )

        attemptedUpgrade.close()
        database = null

        val legacy = SQLiteDatabase.openDatabase(
            context.getDatabasePath(databaseName).path,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        try {
            assertEquals(1, legacy.version)
            val accounts = mutableListOf<String>()
            legacy.rawQuery(
                "SELECT userId, fullName, email, role FROM users ORDER BY userId",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    accounts += listOf(
                        cursor.getLong(0).toString(),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3)
                    ).joinToString("|")
                }
            }
            assertEquals(
                listOf(
                    "$PARTICIPANT_USER_ID|First Legacy Account|Person@Example.com|${UserRoles.PARTICIPANT}",
                    "$ADMIN_USER_ID|Second Legacy Account| person@example.COM |${UserRoles.ADMIN}"
                ),
                accounts
            )

            val userColumns = mutableSetOf<String>()
            legacy.rawQuery("PRAGMA table_info(users)", null).use { cursor ->
                while (cursor.moveToNext()) userColumns += cursor.getString(1)
            }
            assertTrue(userColumns.contains("password"))
            assertFalse(userColumns.contains("passwordHash"))
        } finally {
            legacy.close()
        }
    }

    @Test
    fun migrationPreservesRegistrationFieldsAndIdsAndAddsInsertUpdateGuards() = runBlocking {
        createVersionTwoDatabase(
            listOf(
                legacyRegistration(41L, RegistrationStatus.REGISTERED),
                legacyRegistration(42L, RegistrationStatus.CANCELLED)
            )
        )
        val upgraded = openCurrentDatabase()

        val history = upgraded.registrationDao().getRegistrationHistoryForUser(USER_ID).first()
        assertEquals(listOf(42L, 41L), history.map { it.registrationId })
        assertEquals(RegistrationStatus.REGISTERED, history.last().status)
        assertEquals("Participant", history.last().participantName)
        assertEquals("participant@example.test", history.last().participantEmail)
        assertEquals("2026-01-02", history.last().registrationDate)

        assertConstraintFailure {
            runBlocking {
                upgraded.registrationDao().insertRegistration(
                    legacyRegistration(0L, RegistrationStatus.REGISTERED)
                )
            }
        }

        assertConstraintFailure {
            upgraded.openHelper.writableDatabase.execSQL(
                "UPDATE registrations SET status = '${RegistrationStatus.REGISTERED}' " +
                    "WHERE registrationId = 42"
            )
        }
        assertEquals(
            RegistrationStatus.CANCELLED,
            upgraded.registrationDao().getRegistrationById(42L)?.status
        )
    }

    @Test
    fun cancellationKeepsHistoryAndAllowsANewActiveRegistration() = runBlocking {
        createVersionTwoDatabase(listOf(legacyRegistration(41L, RegistrationStatus.REGISTERED)))
        val upgraded = openCurrentDatabase()

        assertEquals(1, upgraded.registrationDao().cancelActiveRegistration(41L))
        val newId = upgraded.registrationDao().insertRegistration(
            legacyRegistration(0L, RegistrationStatus.REGISTERED)
        )

        val history = upgraded.registrationDao().getRegistrationHistoryForUser(USER_ID).first()
        assertEquals(2, history.size)
        assertTrue(history.any {
            it.registrationId == 41L && it.status == RegistrationStatus.CANCELLED
        })
        assertTrue(history.any {
            it.registrationId == newId && it.status == RegistrationStatus.REGISTERED
        })
        assertEquals(1, upgraded.registrationDao().getActiveRegistrationCountForEvent(EVENT_ID))
    }

    @Test
    fun duplicateActiveRowsAbortMigrationWithoutChangingLegacyRecords() {
        createVersionTwoDatabase(
            listOf(
                legacyRegistration(41L, RegistrationStatus.REGISTERED),
                legacyRegistration(42L, RegistrationStatus.REGISTERED)
            )
        )

        val attemptedUpgrade = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .addCallback(AppDatabase.REGISTRATION_CONSTRAINTS_CALLBACK)
            .allowMainThreadQueries()
            .build()
        database = attemptedUpgrade

        try {
            attemptedUpgrade.openHelper.writableDatabase
            throw AssertionError("Migration must reject pre-existing active duplicates")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("duplicate active registrations"))
        } finally {
            attemptedUpgrade.close()
            database = null
        }

        val legacy = SQLiteDatabase.openDatabase(
            context.getDatabasePath(databaseName).path,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        try {
            assertEquals(2, legacy.version)
            legacy.rawQuery(
                "SELECT registrationId FROM registrations ORDER BY registrationId",
                null
            ).use { cursor ->
                val ids = mutableListOf<Long>()
                while (cursor.moveToNext()) ids += cursor.getLong(0)
                assertEquals(listOf(41L, 42L), ids)
            }
        } finally {
            legacy.close()
        }
    }

    private fun openCurrentDatabase(): AppDatabase {
        val opened = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .addCallback(AppDatabase.REGISTRATION_CONSTRAINTS_CALLBACK)
            .allowMainThreadQueries()
            .build()
        database = opened
        opened.openHelper.writableDatabase
        return opened
    }

    private fun createVersionTwoDatabase(registrations: List<RegistrationEntity>) {
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        val legacy = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            legacy.execSQL(
                "CREATE TABLE `users` (`userId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`fullName` TEXT NOT NULL, `email` TEXT NOT NULL, `passwordHash` BLOB NOT NULL, " +
                    "`passwordSalt` BLOB NOT NULL, `passwordIterations` INTEGER NOT NULL, `role` TEXT NOT NULL)"
            )
            legacy.execSQL("CREATE UNIQUE INDEX `index_users_email` ON `users` (`email`)")
            legacy.execSQL(
                "CREATE TABLE `events` (`eventId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                    "`date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, " +
                    "`venue` TEXT NOT NULL, `organizer` TEXT NOT NULL, `capacity` INTEGER NOT NULL, " +
                    "`registrationDeadline` TEXT NOT NULL, `status` TEXT NOT NULL, `imageUrl` TEXT)"
            )
            legacy.execSQL(
                "CREATE TABLE `registrations` (`registrationId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`eventId` INTEGER NOT NULL, `userId` INTEGER NOT NULL, " +
                    "`participantName` TEXT NOT NULL, `participantEmail` TEXT NOT NULL, " +
                    "`registrationDate` TEXT NOT NULL, `status` TEXT NOT NULL)"
            )
            legacy.insertOrThrow(
                "users",
                null,
                ContentValues().apply {
                    put("userId", USER_ID)
                    put("fullName", "Participant")
                    put("email", "participant@example.test")
                    put("passwordHash", byteArrayOf(1))
                    put("passwordSalt", ByteArray(16))
                    put("passwordIterations", 1000)
                    put("role", "PARTICIPANT")
                }
            )
            legacy.insertOrThrow(
                "events",
                null,
                ContentValues().apply {
                    put("eventId", EVENT_ID)
                    put("title", "Legacy event")
                    put("description", "Legacy")
                    put("category", "Community")
                    put("date", "9999-12-31")
                    put("startTime", "10:00")
                    put("endTime", "11:00")
                    put("venue", "Main Hall")
                    put("organizer", "Events Team")
                    put("capacity", 10)
                    put("registrationDeadline", "9999-12-30")
                    put("status", "UPCOMING")
                }
            )
            registrations.forEach { registration ->
                legacy.insertOrThrow(
                    "registrations",
                    null,
                    ContentValues().apply {
                        put("registrationId", registration.registrationId)
                        put("eventId", registration.eventId)
                        put("userId", registration.userId)
                        put("participantName", registration.participantName)
                        put("participantEmail", registration.participantEmail)
                        put("registrationDate", registration.registrationDate)
                        put("status", registration.status)
                    }
                )
            }
            legacy.version = 2
        } finally {
            legacy.close()
        }
    }

    private fun createVersionOneDatabase(users: List<LegacyUser>) {
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        val legacy = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            legacy.execSQL(
                "CREATE TABLE `users` (`userId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`fullName` TEXT NOT NULL, `email` TEXT NOT NULL, `password` TEXT NOT NULL, " +
                    "`role` TEXT NOT NULL)"
            )
            legacy.execSQL(
                "CREATE TABLE `events` (`eventId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `description` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                    "`date` TEXT NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, " +
                    "`venue` TEXT NOT NULL, `organizer` TEXT NOT NULL, `capacity` INTEGER NOT NULL, " +
                    "`registrationDeadline` TEXT NOT NULL, `status` TEXT NOT NULL, `imageUrl` TEXT)"
            )
            legacy.execSQL(
                "CREATE TABLE `registrations` (`registrationId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`eventId` INTEGER NOT NULL, `userId` INTEGER NOT NULL, " +
                    "`participantName` TEXT NOT NULL, `participantEmail` TEXT NOT NULL, " +
                    "`registrationDate` TEXT NOT NULL, `status` TEXT NOT NULL)"
            )
            users.forEach { user ->
                legacy.insertOrThrow(
                    "users",
                    null,
                    ContentValues().apply {
                        put("userId", user.userId)
                        put("fullName", user.fullName)
                        put("email", user.email)
                        put("password", user.password)
                        put("role", user.role)
                    }
                )
            }
            legacy.version = 1
        } finally {
            legacy.close()
        }
    }

    private fun legacyUser(
        id: Long,
        fullName: String,
        email: String,
        password: String,
        role: String
    ) = LegacyUser(id, fullName, email, password, role)

    private fun legacyRegistration(id: Long, status: String) = RegistrationEntity(
        registrationId = id,
        eventId = EVENT_ID,
        userId = USER_ID,
        participantName = "Participant",
        participantEmail = "participant@example.test",
        registrationDate = "2026-01-02",
        status = status
    )

    private fun assertConstraintFailure(action: () -> Unit) {
        try {
            action()
            throw AssertionError("Expected SQLite constraint to reject the operation")
        } catch (_: SQLiteConstraintException) {
        }
    }

    private companion object {
        const val USER_ID = 7L
        const val EVENT_ID = 9L
        const val PARTICIPANT_USER_ID = 71L
        const val ADMIN_USER_ID = 72L
    }
}

private data class LegacyUser(
    val userId: Long,
    val fullName: String,
    val email: String,
    val password: String,
    val role: String
)
