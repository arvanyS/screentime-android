package com.mctech.screentime.core

import java.security.MessageDigest

object Hashing {
    /** Salted barcode hash */
    fun barcode(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("screentime:${raw.trim()}".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
