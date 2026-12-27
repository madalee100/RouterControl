/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.horizontalScroll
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
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import androidx.compose.material3.Icon
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.routercontrol.app.BuildConfig
import com.routercontrol.app.R
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.core.updater.GitHubReleaseUpdater
import com.routercontrol.app.core.updater.UpdateCheckResult
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.RemoteAccessMode
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterProfile
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SettingsScreen(
    profile: RouterProfile,
    savedUsername: String,
    hasSavedPassword: Boolean,
    routerAuthMessage: String,
    isRouterAuthenticated: Boolean,
    themeMode: AppThemeMode,
    biometricEnabled: Boolean,
    notifyAllConnections: Boolean = true,
    liveGuardEnabled: Boolean = false,
    speedThresholdMbps: Double,
    quota: QuotaState,
    updater: GitHubReleaseUpdater,
    onAutoDetectIp: suspend () -> String,
    onSaveProfile: (String, String, RouterDriverType, String, String, RemoteAccessMode, String) -> Unit,
    onOpenRouterAdmin: () -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onBiometricChange: (Boolean) -> Unit,
    onNotifyAllConnectionsChange: (Boolean) -> Unit = {},
    onLiveGuardChange: (Boolean) -> Unit = {},
    onSpeedThresholdChange: (Double) -> Unit,
    onQuotaChange: (Double, Int) -> Unit,
    onExportBackup: suspend (String) -> String,
    onImportBackup: suspend (String, String) -> Result<Unit>
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var gatewayIp by remember(profile.gatewayIp) { mutableStateOf(profile.gatewayIp) }
    var driverType by remember(profile.driverType) { mutableStateOf(profile.driverType) }
    var username by remember(savedUsername) { mutableStateOf(savedUsername) }
    var password by remember { mutableStateOf("") }
    var saveToSystemPass by remember { mutableStateOf(true) }
    var remoteMode by remember(profile.remoteMode) { mutableStateOf(profile.remoteMode) }
    var remoteEndpoint by remember(profile.remoteEndpoint) { mutableStateOf(profile.remoteEndpoint) }
    var thresholdSlider by remember(speedThresholdMbps) { mutableFloatStateOf(speedThresholdMbps.toFloat()) }
    var quotaCapInput by remember(quota.monthlyCapGb) { mutableStateOf(quota.monthlyCapGb.toInt().toString()) }

    var updateStatus by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(-1f) }

    var backupPass by remember { mutableStateOf("") }
    var backupBlob by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Router Connection Profile + Auto Gateway IP + Encrypted Credentials
        BentoGlassCard(accentGlow = BrandElectricBlue) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.router_profile), style = MaterialTheme.typography.titleMedium)
                SignalBadgePill(
                    text = if (isRouterAuthenticated) "${profile.driverType.name} ✓" else profile.driverType.name,
                    color = if (isRouterAuthenticated) AuraEmeraldSafe else AuraAmberWarn
                )
            }
            if (routerAuthMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = routerAuthMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isRouterAuthenticated) AuraEmeraldSafe else AuraAmberWarn
                )
            }
            if (hasSavedPassword) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isArabic) "كلمة المرور محفوظة ومشفّرة (اترك الحقل فارغاً للإبقاء عليها)" else "Password saved & encrypted (leave blank to keep current)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = gatewayIp,
                    onValueChange = { gatewayIp = it },
                    label = { Text(stringResource(R.string.router_ip)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedButton(onClick = {
                    scope.launch { gatewayIp = onAutoDetectIp() }
                }) {
                    Text(if (isArabic) "تلقائي" else "Auto")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.router_driver), style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RouterDriverType.entries.forEach { d ->
                    FilterChip(
                        selected = driverType == d,
                        onClick = { driverType = d },
                        label = { Text(d.name) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(stringResource(R.string.username)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.password)) },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.save_to_passkey),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = saveToSystemPass, onCheckedChange = { saveToSystemPass = it })
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    scope.launch {
                        PasskeyCredentialHelper.requestSavedPassword(context).onSuccess { cred ->
                            username = cred.username
                            password = cred.password
                            if (cred.hostHint.isNotBlank()) gatewayIp = cred.hostHint
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.autofill_passkey), maxLines = 1)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    onSaveProfile(profile.name, gatewayIp, driverType, username, password, remoteMode, remoteEndpoint)
                    if (saveToSystemPass && password.isNotBlank()) {
                        scope.launch {
                            PasskeyCredentialHelper.savePasswordToSystemVault(context, username, gatewayIp, password)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(stringResource(R.string.test_and_save), maxLines = 1)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenRouterAdmin,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.open_router_admin), maxLines = 1)
            }
        }

        // 2. Opt-In Remote Access (From Work / 4G-5G)
        BentoGlassCard(accentGlow = if (remoteMode != RemoteAccessMode.DISABLED) AuraAmberWarn else null) {
            Text(stringResource(R.string.remote_access_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.remote_access_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RemoteAccessMode.entries.forEach { m ->
                    FilterChip(
                        selected = remoteMode == m,
                        onClick = { remoteMode = m },
                        label = { Text(m.name.replace("_", " ")) }
                    )
                }
            }
            if (remoteMode != RemoteAccessMode.DISABLED) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = remoteEndpoint,
                    onValueChange = { remoteEndpoint = it },
                    label = {
                        Text(
                            when (remoteMode) {
                                RemoteAccessMode.VPN_TUNNEL -> "WireGuard / Tailscale IP (e.g. 100.64.0.1)"
                                RemoteAccessMode.HTTPS_DDNS -> "HTTPS DDNS (e.g. https://home.duckdns.org:8443)"
                                else -> "Home Hub Relay URL"
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        }

        // 3. Appearance (Light / OLED Dark / System) & Instant Language (AR / EN)
        BentoGlassCard {
            Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = themeMode == AppThemeMode.SYSTEM,
                    onClick = { onThemeChange(AppThemeMode.SYSTEM) },
                    label = { Text(stringResource(R.string.theme_system)) }
                )
                FilterChip(
                    selected = themeMode == AppThemeMode.LIGHT,
                    onClick = { onThemeChange(AppThemeMode.LIGHT) },
                    label = { Text(stringResource(R.string.theme_light)) }
                )
                FilterChip(
                    selected = themeMode == AppThemeMode.DARK,
                    onClick = { onThemeChange(AppThemeMode.DARK) },
                    label = { Text(stringResource(R.string.theme_dark)) }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Lucide.Languages, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("English")
                }
                OutlinedButton(
                    onClick = {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Lucide.Globe, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("العربية")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.biometric_lock), style = MaterialTheme.typography.titleMedium)
                Switch(checked = biometricEnabled, onCheckedChange = onBiometricChange)
            }
        }

        // 4. Alerts, Background Guard & Monthly Quota Cap
        BentoGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "تنبيه عند اتصال أي جهاز" else "Alert When Any Device Joins",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (isArabic) {
                            "يصلك إشعار فور اتصال أي جهاز بأي شبكة من شبكاتك"
                        } else {
                            "Get notified whenever a device connects to any of your networks"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(checked = notifyAllConnections, onCheckedChange = onNotifyAllConnectionsChange)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "مراقبة الشبكة في الخلفية" else "Background Live Guard",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (isArabic) {
                            "استمرار الإشعارات ومتابعة الأجهزة حتى والتطبيق مغلق"
                        } else {
                            "Keep checking connections and timers even when the app is closed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(checked = liveGuardEnabled, onCheckedChange = onLiveGuardChange)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (isArabic) {
                    "حد تنبيه السرعة غير الطبيعية: ${thresholdSlider.toInt()} Mbps"
                } else {
                    "Abnormal Speed Alert Threshold: ${thresholdSlider.toInt()} Mbps"
                },
                style = MaterialTheme.typography.titleMedium
            )
            Slider(
                value = thresholdSlider,
                onValueChange = { thresholdSlider = it },
                valueRange = 5f..100f,
                onValueChangeFinished = { onSpeedThresholdChange(thresholdSlider.toDouble()) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = quotaCapInput,
                    onValueChange = { quotaCapInput = it },
                    label = { Text(if (isArabic) "حجم الباقة الشهرية (GB)" else "Monthly Quota Cap (GB)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(onClick = {
                    val cap = quotaCapInput.toDoubleOrNull() ?: 250.0
                    onQuotaChange(cap, quota.renewalDayOfMonth)
                }) {
                    Text(stringResource(R.string.save))
                }
            }
        }

        // 5. Live In-Place Updates from GitHub Releases (madalee100/RouterControl)
        BentoGlassCard(accentGlow = AuraEmeraldSafe) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(stringResource(R.string.github_updates), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} • ${BuildConfig.GITHUB_REPO}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SignalBadgePill("In-Place APK", AuraEmeraldSafe)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        updateStatus = if (isArabic) "جاري الفحص من GitHub..." else "Checking GitHub Releases..."
                        when (val res = updater.checkForUpdate()) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                availableRelease = res.release
                                updateStatus = "New version ${res.release.tagName} available!"
                            }
                            is UpdateCheckResult.UpToDate -> {
                                availableRelease = null
                                updateStatus = if (isArabic) "لديك أحدث إصدار (v${res.currentVersion})" else "Up to date (v${res.currentVersion})"
                            }
                            is UpdateCheckResult.Error -> {
                                updateStatus = "Error: ${res.message}"
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.check_updates))
            }
            updateStatus?.let {
                Spacer(modifier = Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = BrandCyanGlow)
            }
            availableRelease?.let { rel ->
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (!updater.canRequestPackageInstalls()) {
                            updater.openInstallPermissionSettings()
                        } else {
                            scope.launch {
                                downloadProgress = 0f
                                val res = updater.downloadAndVerifyApk(rel) { p -> downloadProgress = p }
                                downloadProgress = -1f
                                res.onSuccess { apkFile -> updater.launchInPlaceInstaller(apkFile) }
                                    .onFailure { err -> updateStatus = "Update failed: ${err.message}" }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AuraEmeraldSafe)
                ) {
                    Text("${stringResource(R.string.update_now)} (${rel.tagName})")
                }
            }
            if (downloadProgress >= 0f) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
            }
        }

        // 6. Encrypted Offline Backup & Restore (AES-256-GCM)
        BentoGlassCard {
            Text(stringResource(R.string.encrypted_backup), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = backupPass,
                onValueChange = { backupPass = it },
                label = { Text(if (isArabic) "كلمة سر النسخة المشفّرة (6+ أحرف)" else "Backup Passphrase (6+ chars)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching { onExportBackup(backupPass) }
                                .onSuccess {
                                    backupBlob = it
                                    backupStatus = "Encrypted backup generated (${it.length} chars)"
                                }
                                .onFailure { backupStatus = it.message }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isArabic) "تصدير" else "Export")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val r = onImportBackup(backupBlob, backupPass)
                            backupStatus = if (r.isSuccess) "Restored successfully!" else r.exceptionOrNull()?.message
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isArabic) "استيراد" else "Restore")
                }
            }
            if (backupBlob.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = backupBlob,
                    onValueChange = { backupBlob = it },
                    label = { Text("Encrypted Backup Payload") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
            backupStatus?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = AuraEmeraldSafe)
            }
        }

        // 7. About & GNU GPLv3 Copyright License
        BentoGlassCard {
            Text(stringResource(R.string.about_license), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Router Control v${BuildConfig.VERSION_NAME}",
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Copyright © 2026 ${BuildConfig.COPYRIGHT_HOLDER}",
                style = MaterialTheme.typography.bodyMedium,
                color = BrandCyanGlow
            )
            Text(
                text = "Licensed under ${BuildConfig.LICENSE_NAME} • 100% Offline Privacy • github.com/${BuildConfig.GITHUB_REPO}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
