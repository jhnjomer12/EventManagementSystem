package com.example.eventmanagementsystem.data.security

import java.util.Locale

object EmailNormalizer {
    fun normalize(email: String): String = email.trim().lowercase(Locale.ROOT)
}
