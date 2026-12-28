/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.backup

import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.RouterProfile
import com.routercontrol.app.domain.model.RouterSchedule
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class RouterBackupPayload(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val profiles: List<RouterProfile>,
    val accessPoints: List<AccessPointNode>,
    val devices: List<ClientDevice>,
    val schedules: List<RouterSchedule>
)

/**
 * Password-protected AES-256-GCM (PBKDF2WithHmacSHA256) offline backup & restore engine.
 * Lets users migrate router/AP profiles, device names, and schedules safely to a new phone.
 */
class EncryptedBackupManager {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val secureRandom = SecureRandom()

    fun encryptBackup(payload: RouterBackupPayload, passphrase: String): String {
        require(passphrase.length >= 6) { "Backup passphrase must be at least 6 characters" }
        val plainBytes = json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8)
        val salt = ByteArray(16).apply { secureRandom.nextBytes(this) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainBytes)

        val out = ByteArray(1 + salt.size + iv.size + cipherBytes.size)
        out[0] = iv.size.toByte()
        System.arraycopy(salt, 0, out, 1, salt.size)
        System.arraycopy(iv, 0, out, 1 + salt.size, iv.size)
        System.arraycopy(cipherBytes, 0, out, 1 + salt.size + iv.size, cipherBytes.size)
        return "RCBK1:" + Base64.getEncoder().encodeToString(out)
    }

    fun decryptBackup(encoded: String, passphrase: String): RouterBackupPayload {
        require(encoded.startsWith("RCBK1:")) { "Invalid Router Control backup format" }
        val raw = Base64.getDecoder().decode(encoded.removePrefix("RCBK1:"))
        val ivSize = raw[0].toInt()
        val salt = raw.copyOfRange(1, 17)
        val iv = raw.copyOfRange(17, 17 + ivSize)
        val cipherBytes = raw.copyOfRange(17 + ivSize, raw.size)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        return json.decodeFromString(plain)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 100_000, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
