package com.example.eventmanagementsystem.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.UserEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.security.EmailNormalizer
import com.example.eventmanagementsystem.data.security.PasswordHasher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val userDao: UserDao
) {
    suspend fun registerUser(fullName: String, email: String, password: String): Result<UserEntity> {
        return try {
            if (password.length < MIN_PASSWORD_LENGTH) {
                return Result.failure(
                    IllegalArgumentException("Password must be at least $MIN_PASSWORD_LENGTH characters")
                )
            }
            val normalizedEmail = EmailNormalizer.normalize(email)
            if (normalizedEmail.isEmpty()) {
                return Result.failure(IllegalArgumentException("Email is required"))
            }
            val digest = withContext(Dispatchers.Default) { PasswordHasher.hash(password) }
            val user = UserEntity(
                fullName = fullName,
                email = normalizedEmail,
                passwordHash = digest.hash,
                passwordSalt = digest.salt,
                passwordIterations = digest.iterations,
                role = UserRoles.PARTICIPANT
            )
            val id = userDao.insertUser(user)
            Result.success(user.copy(userId = id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteConstraintException) {
            Result.failure(IllegalArgumentException("Email is already registered", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loginUser(email: String, password: String): Result<UserEntity> {
        return try {
            val user = userDao.getUserByEmail(EmailNormalizer.normalize(email))
            if (user == null) {
                Result.failure(IllegalArgumentException("Account not found with this email"))
            } else if (!withContext(Dispatchers.Default) {
                    PasswordHasher.verify(
                        password = password,
                        expectedHash = user.passwordHash,
                        salt = user.passwordSalt,
                        iterations = user.passwordIterations
                    )
                }
            ) {
                Result.failure(IllegalArgumentException("Incorrect password"))
            } else {
                Result.success(user)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}
