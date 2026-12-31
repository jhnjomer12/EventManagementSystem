package com.example.eventmanagementsystem.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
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

@Database(entities = [UserEntity::class, EventEntity::class, RegistrationEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun eventDao(): EventDao
    abstract fun registrationDao(): RegistrationDao

    companion object {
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

                db.execSQL("PRAGMA secure_delete = ON")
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
    }

    private data class LegacyUser(
        val userId: Long,
        val fullName: String,
        val email: String,
        val password: String,
        val role: String
    )
}
