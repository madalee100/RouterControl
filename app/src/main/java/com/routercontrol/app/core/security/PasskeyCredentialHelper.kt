/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.security

import android.content.Context
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential

data class VaultCredential(
    val username: String,
    val hostHint: String,
    val password: String
)

/**
 * Integrates with Android Credential Manager so Router and Access Point logins
 * automatically offer to save & autofill via Google Password Manager, Samsung Pass,
 * and Passkey-compatible password providers (while keeping local AES-256-GCM Keystore active offline).
 */
object PasskeyCredentialHelper {

    fun formatAccountId(username: String, hostOrIp: String): String {
        val cleanUser = username.trim().ifBlank { "admin" }
        val cleanHost = hostOrIp.trim()
        return if (cleanHost.isNotBlank()) "$cleanUser@$cleanHost" else cleanUser
    }

    fun parseAccountId(accountId: String): Pair<String, String> {
        val idx = accountId.lastIndexOf('@')
        return if (idx > 0 && idx < accountId.lastIndex) {
            accountId.substring(0, idx) to accountId.substring(idx + 1)
        } else {
            accountId to ""
        }
    }

    suspend fun savePasswordToSystemVault(
        activityContext: Context,
        username: String,
        hostOrIp: String,
        password: String
    ): Result<Unit> = runCatching {
        if (password.isBlank()) return@runCatching
        val credentialManager = CredentialManager.create(activityContext)
        val request = CreatePasswordRequest(
            id = formatAccountId(username, hostOrIp),
            password = password
        )
        credentialManager.createCredential(
            context = activityContext,
            request = request
        )
    }

    suspend fun requestSavedPassword(activityContext: Context): Result<VaultCredential> = runCatching {
        val credentialManager = CredentialManager.create(activityContext)
        val request = GetCredentialRequest(
            credentialOptions = listOf(GetPasswordOption())
        )
        val response = credentialManager.getCredential(
            context = activityContext,
            request = request
        )
        val cred = response.credential as? PasswordCredential
            ?: error("Unsupported credential type")
        val (user, host) = parseAccountId(cred.id)
        VaultCredential(username = user, hostHint = host, password = cred.password)
    }
}
