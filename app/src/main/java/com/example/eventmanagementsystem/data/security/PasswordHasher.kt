package com.example.eventmanagementsystem.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class PasswordDigest(
    val hash: ByteArray,
    val salt: ByteArray,
    val iterations: Int
)

object PasswordHasher {
    const val ITERATIONS = 600_000
    private const val SALT_LENGTH = 16
    private const val HASH_LENGTH = 32
    private const val MAX_VERIFY_ITERATIONS = 2_000_000

    private val secureRandom = SecureRandom()

    fun hash(password: String): PasswordDigest {
        val salt = ByteArray(SALT_LENGTH).also(secureRandom::nextBytes)
        return PasswordDigest(
            hash = derive(password, salt, ITERATIONS),
            salt = salt,
            iterations = ITERATIONS
        )
    }

    fun verify(
        password: String,
        expectedHash: ByteArray,
        salt: ByteArray,
        iterations: Int
    ): Boolean {
        if (expectedHash.size != HASH_LENGTH ||
            salt.size != SALT_LENGTH ||
            iterations !in 1..MAX_VERIFY_ITERATIONS
        ) {
            return false
        }
        return MessageDigest.isEqual(expectedHash, derive(password, salt, iterations))
    }

    private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            val firstBlock = ByteArray(salt.size + 4)
            salt.copyInto(firstBlock)
            firstBlock[firstBlock.lastIndex] = 1

            var u = mac.doFinal(firstBlock)
            val result = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (index in result.indices) {
                    result[index] = (result[index].toInt() xor u[index].toInt()).toByte()
                }
            }
            return result
        } finally {
            passwordBytes.fill(0)
        }
    }
}
