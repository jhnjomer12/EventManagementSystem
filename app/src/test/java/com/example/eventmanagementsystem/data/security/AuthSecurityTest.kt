package com.example.eventmanagementsystem.data.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthSecurityTest {
    @Test
    fun verifiesStandardPbkdf2HmacSha256Vector() {
        val expectedHash = "e1b08f92be8174d9f442d95d89aa4ccdc311231a4d70d0b854d1548de8fabdfd"
            .chunked(2)
            .map { it.toInt(16).toByte() }
            .toByteArray()

        assertTrue(
            PasswordHasher.verify(
                password = "password",
                expectedHash = expectedHash,
                salt = ByteArray(16) { it.toByte() },
                iterations = 1
            )
        )
    }

    @Test
    fun passwordHashesUseUniqueSaltsAndVerifyOnlyMatchingPasswords() {
        val first = PasswordHasher.hash("test-password")
        val second = PasswordHasher.hash("test-password")

        assertNotEquals(first.salt.toList(), second.salt.toList())
        assertNotEquals(first.hash.toList(), second.hash.toList())
        assertTrue(
            PasswordHasher.verify(
                "test-password",
                first.hash,
                first.salt,
                first.iterations
            )
        )
        assertFalse(
            PasswordHasher.verify(
                "wrong-password",
                first.hash,
                first.salt,
                first.iterations
            )
        )
    }

    @Test
    fun emailNormalizationTrimsAndIgnoresCase() {
        assertTrue(
            EmailNormalizer.normalize("  Person@Example.com ") ==
                EmailNormalizer.normalize("person@example.COM")
        )
    }
}
