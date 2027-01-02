package com.example.eventmanagementsystem.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabase.Callback
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.eventmanagementsystem.data.local.dao.EventDao
import com.example.eventmanagementsystem.data.local.dao.RegistrationDao
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import com.example.eventmanagementsystem.data.local.entity.UserEntity
import com.example.eventmanagementsystem.data.security.EmailNormalizer
import com.example.eventmanagementsystem.data.security.PasswordHasher

@Database(entities = [UserEntity::class, EventEntity::class, RegistrationEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun eventDao(): EventDao
    abstract fun registrationDao(): RegistrationDao

    companion object {
        private const val ACTIVE_REGISTRATION_STATUS = "REGISTERED"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val users = db.query(
                    "SELECT userId, fullName, email, password, role FROM users"
                ).use { cursor ->
                    val records = mutableListOf<LegacyUser>()
                    val seenEmails = mutableSetOf<String>()
                    while (cursor.moveToNext()) {
                        val email = EmailNormalizer.normalize(
                            cursor.getString(cursor.getColumnIndexOrThrow("email"))
                        )
                        check(seenEmails.add(email)) {
                            "Account migration stopped: existing email addresses collide after normalization."
                        }
                        records += LegacyUser(
                            userId = cursor.getLong(cursor.getColumnIndexOrThrow("userId")),
                            fullName = cursor.getString(cursor.getColumnIndexOrThrow("fullName")),
                            email = email,
                            password = cursor.getString(cursor.getColumnIndexOrThrow("password")),
                            role = cursor.getString(cursor.getColumnIndexOrThrow("role"))
                        )
                    }
                    records
                }

                db.query("PRAGMA secure_delete = ON").use { }
                db.execSQL(
                    "CREATE TABLE `users_new` (" +
                        "`userId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`fullName` TEXT NOT NULL, " +
                        "`email` TEXT NOT NULL, " +
                        "`passwordHash` BLOB NOT NULL, " +
                        "`passwordSalt` BLOB NOT NULL, " +
                        "`passwordIterations` INTEGER NOT NULL, " +
                        "`role` TEXT NOT NULL)"
                )

                users.forEach { legacyUser ->
                    val digest = PasswordHasher.hash(legacyUser.password)
                    db.execSQL(
                        "INSERT INTO `users_new` " +
                            "(`userId`, `fullName`, `email`, `passwordHash`, `passwordSalt`, `passwordIterations`, `role`) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?)",
                        arrayOf(
                            legacyUser.userId,
                            legacyUser.fullName,
                            legacyUser.email,
                            digest.hash,
                            digest.salt,
                            digest.iterations,
                            legacyUser.role
                        )
                    )
                }

                db.execSQL("DROP TABLE `users`")
                db.execSQL("ALTER TABLE `users_new` RENAME TO `users`")
                db.execSQL(
                    "CREATE UNIQUE INDEX `index_users_email` ON `users` (`email`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val duplicate = db.query(
                    "SELECT userId, eventId FROM registrations " +
                        "WHERE status = '$ACTIVE_REGISTRATION_STATUS' " +
                        "GROUP BY userId, eventId HAVING COUNT(*) > 1 LIMIT 1"
                ).use { it.moveToFirst() }
                check(!duplicate) {
                    "Registration migration stopped: duplicate active registrations exist."
                }
                createActiveRegistrationTriggers(db)
            }
        }

        val REGISTRATION_CONSTRAINTS_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createActiveRegistrationTriggers(db)
            }
        }

        private fun createActiveRegistrationTriggers(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `registrations_active_unique_insert` " +
                    "BEFORE INSERT ON `registrations` " +
                    "WHEN NEW.`status` = '$ACTIVE_REGISTRATION_STATUS' " +
                    "AND EXISTS (SELECT 1 FROM `registrations` " +
                    "WHERE `eventId` = NEW.`eventId` AND `userId` = NEW.`userId` " +
                    "AND `status` = '$ACTIVE_REGISTRATION_STATUS') " +
                    "BEGIN SELECT RAISE(ABORT, 'duplicate active registration'); END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `registrations_active_unique_update` " +
                    "BEFORE UPDATE OF `eventId`, `userId`, `status` ON `registrations` " +
                    "WHEN NEW.`status` = '$ACTIVE_REGISTRATION_STATUS' " +
                    "AND EXISTS (SELECT 1 FROM `registrations` " +
                    "WHERE `eventId` = NEW.`eventId` AND `userId` = NEW.`userId` " +
                    "AND `status` = '$ACTIVE_REGISTRATION_STATUS' " +
                    "AND `registrationId` != OLD.`registrationId`) " +
                    "BEGIN SELECT RAISE(ABORT, 'duplicate active registration'); END"
            )
        }
    }

    private data class LegacyUser(
        val userId: Long,
        val fullName: String,
        val email: String,
        val password: String,
        val role: String
    )
}
