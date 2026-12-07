package com.mctech.screentime.core

import java.security.MessageDigest

object Hashing {
    /** Barcodes are never stored in clear text, only this salted SHA-256. */
    fun barcode(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("screentime:${raw.trim()}".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
