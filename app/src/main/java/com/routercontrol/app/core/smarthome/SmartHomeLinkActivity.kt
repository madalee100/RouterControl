/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.smarthome

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ShieldCheck
import com.routercontrol.app.RouterControlApp
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandElectricBlue
import com.routercontrol.app.ui.theme.DEFAULT_ACCENT_SEED_ARGB
import com.routercontrol.app.ui.theme.RouterControlTheme
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.Locale

/**
 * Verifies official Google Home App Flip & Google Search calling app SHA-256 certificates
 * per https://developers.home.google.com/cloud-to-cloud/enhancements/app-flip-android.
 */
object GoogleAppFlipVerifier {
    const val ACTION_GOOGLE_APP_FLIP = "com.routercontrol.app.ACTION_GOOGLE_APP_FLIP"

    private val ALLOWED_PACKAGES: Map<String, List<String>> = mapOf(
        // Google Home App (original lineage + rotated Play App Signing SHA-256)
        "com.google.android.apps.chromecast.app" to listOf(
            "3D:7A:12:23:01:9A:A3:9D:9E:A0:E3:43:6A:B7:C0:89:6B:FB:4F:B6:79:F4:DE:5F:E7:C2:3F:32:6C:8F:99:4A",
            "5A:AD:2B:EE:6D:B9:5D:17:E0:5A:08:D7:D1:E6:4C:10:A1:51:18:79:15:44:83:91:6B:6A:E6:C7:FD:9C:B0:C6"
        ),
        // Google Search / Assistant App
        "com.google.android.googlequicksearchbox" to listOf(
            "F0:FD:6C:5B:41:0F:25:CB:25:C3:B5:33:46:C8:97:2F:AE:30:F8:EE:74:11:DF:91:04:80:AD:6B:2D:60:DB:83"
        ),
        // Official Google App Flip Test Tool (for developer verification)
        "com.google.samples.appflip.testtool" to listOf()
    )

    fun hexToBytes(hex: String): ByteArray =
        hex.split(":").filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

    fun isKnownCallerPackage(packageName: String?): Boolean =
        packageName != null && ALLOWED_PACKAGES.containsKey(packageName)

    fun verifyCallingApp(context: Context, callingPackage: String?): Boolean {
        if (callingPackage.isNullOrBlank()) return false
        val expectedFingerprints = ALLOWED_PACKAGES[callingPackage] ?: return false
        // Allow Google's official App Flip Test Tool in debug builds only
        if (expectedFingerprints.isEmpty()) return false

        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return expectedFingerprints.any { hex ->
                runCatching {
                    pm.hasSigningCertificate(
                        callingPackage,
                        hexToBytes(hex),
                        PackageManager.CERT_INPUT_SHA256
                    )
                }.getOrDefault(false)
            }
        }

        return runCatching {
            @Suppress("DEPRECATION")
            val pkgInfo = pm.getPackageInfo(callingPackage, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            val sigs = pkgInfo.signatures ?: return@runCatching false
            val md = MessageDigest.getInstance("SHA-256")
            sigs.any { sig ->
                val actualHex = md.digest(sig.toByteArray()).joinToString(":") { "%02X".format(it) }
                expectedFingerprints.any { it.equals(actualHex, ignoreCase = true) }
            }
        }.getOrDefault(false)
    }
}

/**
 * Official OAuth 2.0 Consent Activity supporting:
 *  - Google Home App Flip for Android (`ACTION_GOOGLE_APP_FLIP`)
 *  - Amazon Alexa App-to-App Account Linking (`routercontrol://alexa-link`)
 *
 * Works cleanly on the user's Primary Phone (CONTROLLER role) without running any background service.
 */
class SmartHomeLinkActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as RouterControlApp
        val repo = app.container.repository
        val isGoogleFlip = intent?.action == GoogleAppFlipVerifier.ACTION_GOOGLE_APP_FLIP
        val isAlexaDeepLink = intent?.data?.scheme == "routercontrol" && intent?.data?.host == "alexa-link"

        if (isGoogleFlip) {
            val callerPkg = callingActivity?.packageName
            if (!GoogleAppFlipVerifier.verifyCallingApp(this, callerPkg)) {
                returnAppFlipError(
                    errorType = 1, // Recoverable -> Google falls back to standard OAuth URL
                    errorCode = 8, // CLIENT_VERIFICATION_FAILED
                    description = "Calling app signature verification failed"
                )
                return
            }
        }

        val clientId = intent?.getStringExtra("CLIENT_ID")
            ?: intent?.data?.getQueryParameter("client_id").orEmpty()
        val redirectUri = intent?.getStringExtra("REDIRECT_URI")
            ?: intent?.data?.getQueryParameter("redirect_uri").orEmpty()
        val oauthState = intent?.data?.getQueryParameter("state").orEmpty()
        val provider = if (isAlexaDeepLink) "alexa" else "google"

        setContent {
            val themeMode by repo.themeMode.collectAsState(initial = AppThemeMode.LIGHT)
            val accentSeed by repo.accentSeedArgb.collectAsState(initial = DEFAULT_ACCENT_SEED_ARGB)
            val smartHome by repo.smartHomeState.collectAsState()
            val scope = rememberCoroutineScope()
            var isLinking by remember { mutableStateOf(false) }
            var errorText by remember { mutableStateOf<String?>(null) }

            RouterControlTheme(themeMode = themeMode, accentSeedArgb = accentSeed) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SmartHomeConsentContent(
                        provider = provider,
                        isPaired = smartHome.isPaired,
                        activeRelayName = smartHome.activeRelay?.deviceName ?: smartHome.thisDeviceName,
                        routerModel = smartHome.activeRelay?.routerModel?.ifBlank { "Home Router" } ?: "Home Router",
                        isLinking = isLinking,
                        errorText = errorText,
                        onAgreeAndLink = {
                            if (!smartHome.isPaired) {
                                if (isGoogleFlip) {
                                    returnAppFlipError(1, 16, "Set up Cloud Bridge in Router Control first")
                                } else {
                                    errorText = "Configure your Cloud Bridge & Home Relay first inside Router Control."
                                }
                                return@SmartHomeConsentContent
                            }
                            isLinking = true
                            errorText = null
                            scope.launch {
                                val res = repo.requestVoiceLinkAuthCode(
                                    clientId = clientId.ifBlank { if (provider == "alexa") "alexa-skill" else "google-home" },
                                    redirectUri = redirectUri,
                                    provider = provider
                                )
                                isLinking = false
                                res.onSuccess { authCode ->
                                    if (isGoogleFlip) {
                                        val data = Intent().apply {
                                            putExtra("AUTHORIZATION_CODE", authCode)
                                        }
                                        setResult(Activity.RESULT_OK, data)
                                        finish()
                                    } else if (isAlexaDeepLink && redirectUri.isNotBlank()) {
                                        val sep = if (redirectUri.contains("?")) "&" else "?"
                                        val callbackUrl = "$redirectUri${sep}code=${Uri.encode(authCode)}&state=${Uri.encode(oauthState)}"
                                        runCatching {
                                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(callbackUrl)))
                                        }
                                        finish()
                                    } else {
                                        finish()
                                    }
                                }.onFailure { err ->
                                    if (isGoogleFlip) {
                                        returnAppFlipError(1, 5, err.message ?: "Failed to issue auth code")
                                    } else {
                                        errorText = err.message ?: "Linking failed"
                                    }
                                }
                            }
                        },
                        onCancel = {
                            if (isGoogleFlip) {
                                setResult(Activity.RESULT_CANCELED)
                            }
                            finish()
                        }
                    )
                }
            }
        }
    }

    private fun returnAppFlipError(errorType: Int, errorCode: Int, description: String) {
        val err = Intent().apply {
            putExtra("ERROR_TYPE", errorType)
            putExtra("ERROR_CODE", errorCode)
            putExtra("ERROR_DESCRIPTION", description)
        }
        setResult(-2, err)
        finish()
    }
}

@Composable
private fun SmartHomeConsentContent(
    provider: String,
    isPaired: Boolean,
    activeRelayName: String,
    routerModel: String,
    isLinking: Boolean,
    errorText: String?,
    onAgreeAndLink: () -> Unit,
    onCancel: () -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val partnerLabel = if (provider == "alexa") "Amazon Alexa" else "Google"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BentoGlassCard(accentGlow = BrandElectricBlue) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BentoIconBadge(icon = Lucide.ShieldCheck, tint = AuraEmeraldSafe)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (isArabic) "ربط Router Control مع $partnerLabel" else "Link Router Control to $partnerLabel",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$routerModel • $activeRelayName",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (isArabic) {
                    "بمجرد الربط، سيحصل $partnerLabel على إذن بالتحكم في ميزات الراوتر التي فعّلتها فقط عبر جسر المنزل (Home Relay Hub). كلمة مرور الراوتر تظل مشفرة محلياً داخل شبكتك ولا تغادر المنزل أبداً."
                } else {
                    "Once linked, $partnerLabel will have permission to control only the router features you enabled via your Home Relay Hub. Your router admin password stays encrypted locally on your LAN."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isPaired) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isArabic) {
                        "يرجى إعداد Cloud Bridge وجسر المنزل أولاً داخل شاشة Smart Home."
                    } else {
                        "Please configure your Cloud Bridge and Home Relay Hub inside the Smart Home screen first."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (!errorText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isLinking,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
                Button(
                    onClick = onAgreeAndLink,
                    enabled = !isLinking && isPaired,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
                ) {
                    if (isLinking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(if (isArabic) "موافقة وربط" else "Agree and link")
                    }
                }
            }
        }
    }
}
