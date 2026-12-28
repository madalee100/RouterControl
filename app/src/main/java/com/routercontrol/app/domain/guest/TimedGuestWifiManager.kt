/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.guest

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.routercontrol.app.domain.model.GuestWifiState
import java.security.SecureRandom

enum class GuestPasswordStrength { WEAK, MEDIUM, STRONG }

/**
 * Manages Timed Guest Wi-Fi sessions (auto-shutoff timer, +30m extension,
 * strong WPA2 password generation, and 100% offline ZXing Wi-Fi QR Code generation).
 */
class TimedGuestWifiManager {

    fun generateStrongPassword(length: Int = 14): String {
        val effectiveLength = length.coerceIn(10, 32)
        val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val lower = "abcdefghjkmnpqrstuvwxyz"
        val digits = "23456789"
        val symbols = "@#$!*-_?"
        val all = upper + lower + digits + symbols
        val rng = SecureRandom()
        val chars = ArrayList<Char>(effectiveLength)
        repeat(2) { chars.add(upper[rng.nextInt(upper.length)]) }
        repeat(2) { chars.add(lower[rng.nextInt(lower.length)]) }
        repeat(2) { chars.add(digits[rng.nextInt(digits.length)]) }
        repeat(2) { chars.add(symbols[rng.nextInt(symbols.length)]) }
        while (chars.size < effectiveLength) {
            chars.add(all[rng.nextInt(all.length)])
        }
        for (i in chars.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.joinToString("")
    }

    fun evaluatePasswordStrength(password: String): GuestPasswordStrength {
        val clean = password.trim()
        if (clean.length < 8) return GuestPasswordStrength.WEAK
        var classes = 0
        if (clean.any { it.isUpperCase() }) classes++
        if (clean.any { it.isLowerCase() }) classes++
        if (clean.any { it.isDigit() }) classes++
        if (clean.any { !it.isLetterOrDigit() }) classes++
        return when {
            clean.length >= 12 && classes >= 3 -> GuestPasswordStrength.STRONG
            clean.length >= 10 && classes >= 4 -> GuestPasswordStrength.STRONG
            classes >= 2 -> GuestPasswordStrength.MEDIUM
            else -> GuestPasswordStrength.WEAK
        }
    }

    fun startSession(
        ssid: String,
        password: String,
        durationMinutes: Int = 0,
        clientIsolation: Boolean = true,
        maxSpeedMbps: Int = 0,
        nowMillis: Long = System.currentTimeMillis()
    ): GuestWifiState {
        val effectiveDuration = if (durationMinutes <= 0) 0 else durationMinutes.coerceIn(15, 1440)
        val effectiveSpeed = if (maxSpeedMbps <= 0) 0 else maxSpeedMbps.coerceIn(1, 500)
        return GuestWifiState(
            isEnabled = true,
            ssid = ssid.ifBlank { "Home_Guest" },
            password = password.ifBlank { "Guest2027!" },
            clientIsolation = clientIsolation,
            maxSpeedMbps = effectiveSpeed,
            durationMinutes = effectiveDuration,
            expiresAtMillis = if (effectiveDuration > 0) nowMillis + effectiveDuration * 60_000L else 0L
        )
    }

    fun extendSession(
        current: GuestWifiState,
        extraMinutes: Int = 30,
        nowMillis: Long = System.currentTimeMillis()
    ): GuestWifiState {
        if (!current.isEnabled) return current
        val base = maxOf(current.expiresAtMillis, nowMillis)
        return current.copy(
            durationMinutes = current.durationMinutes + extraMinutes,
            expiresAtMillis = base + extraMinutes * 60_000L
        )
    }

    fun stopSession(current: GuestWifiState): GuestWifiState =
        current.copy(isEnabled = false, expiresAtMillis = 0L)

    fun generateQrBitmap(payload: String, sizePx: Int = 512): Bitmap? {
        return runCatching {
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        }.getOrNull()
    }
}
