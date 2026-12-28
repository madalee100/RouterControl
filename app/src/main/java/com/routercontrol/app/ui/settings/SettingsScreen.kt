/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CloudDownload
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Fingerprint
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.ShieldCheck
import com.routercontrol.app.BuildConfig
import com.routercontrol.app.R
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.core.updater.GitHubReleaseUpdater
import com.routercontrol.app.core.updater.UpdateCheckResult
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.RemoteAccessMode
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterProfile
import com.routercontrol.app.ui.components.CalmAnimatedUpdateBar
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.theme.CalmTone
import kotlinx.coroutines.launch
import java.util.Locale

enum class SettingsSection {
    ALL,
    ROUTER,
    UPDATES,
    GENERAL
}

/**
 * Redesigned Settings Hub using the Calm Home visual system.
 *
 * Duplicated controls removed:
 * - Appearance & Language live exclusively in the global PreferencesBottomSheet (opened via 1 clean row).
 * - Monthly Quota Cap lives exclusively in More → Monthly Plan sheet.
 * - Remote Access lives cleanly inside the Router & Connection group (collapsed when disabled).
 */
@Composable
fun SettingsScreen(
    profile: RouterProfile,
    savedUsername: String,
    hasSavedPassword: Boolean,
    routerAuthMessage: String,
    isRouterAuthenticated: Boolean,
    themeMode: AppThemeMode,
    accentSeedArgb: Long,
    biometricEnabled: Boolean,
    notifyAllConnections: Boolean = true,
    liveGuardEnabled: Boolean = false,
    speedThresholdMbps: Double,
    availableUpdateHint: GitHubReleaseInfo? = null,
    initialSection: SettingsSection = SettingsSection.ALL,
    updater: GitHubReleaseUpdater,
    onAutoDetectIp: suspend () -> String,
    onSaveProfile: (String, String, RouterDriverType, String, String, RemoteAccessMode, String) -> Unit,
    onOpenRouterAdmin: () -> Unit,
    onOpenPreferencesSheet: () -> Unit,
    onBiometricChange: (Boolean) -> Unit,
    onNotifyAllConnectionsChange: (Boolean) -> Unit = {},
    onLiveGuardChange: (Boolean) -> Unit = {},
    onSpeedThresholdChange: (Double) -> Unit,
    onExportBackup: suspend (String) -> String,
    onImportBackup: suspend (String, String) -> Result<Unit>
) {
    val p = calm()
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var routerExpanded by remember(initialSection) {
        mutableStateOf(initialSection == SettingsSection.ROUTER)
    }
    var remoteExpanded by remember(profile.remoteMode) {
        mutableStateOf(profile.remoteMode != RemoteAccessMode.DISABLED)
    }
    var updatesExpanded by remember(initialSection, availableUpdateHint) {
        mutableStateOf(initialSection == SettingsSection.UPDATES || availableUpdateHint != null)
    }
    var backupExpanded by remember { mutableStateOf(false) }

    var gatewayIp by remember(profile.gatewayIp) { mutableStateOf(profile.gatewayIp) }
    var driverType by remember(profile.driverType) { mutableStateOf(profile.driverType) }
    var username by remember(savedUsername) { mutableStateOf(savedUsername) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var saveToSystemPass by remember { mutableStateOf(true) }
    var remoteMode by remember(profile.remoteMode) { mutableStateOf(profile.remoteMode) }
    var remoteEndpoint by remember(profile.remoteEndpoint) { mutableStateOf(profile.remoteEndpoint) }
    var thresholdSlider by remember(speedThresholdMbps) { mutableFloatStateOf(speedThresholdMbps.toFloat()) }

    var updateStatus by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember(availableUpdateHint) { mutableStateOf(availableUpdateHint) }
    var downloadProgress by remember { mutableFloatStateOf(-1f) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

    var backupPass by remember { mutableStateOf("") }
    var showBackupPass by remember { mutableStateOf(false) }
    var backupBlob by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var backupError by remember { mutableStateOf(false) }
    var copiedBackup by remember { mutableStateOf(false) }

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = p.sageDeep,
        uncheckedThumbColor = p.muted,
        uncheckedTrackColor = p.cardSoft,
        uncheckedBorderColor = p.border
    )

    val themeLabel = when (themeMode) {
        AppThemeMode.LIGHT -> stringResource(R.string.theme_light)
        AppThemeMode.DARK -> stringResource(R.string.theme_dark)
        AppThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    }
    val langLabel = if (isArabic) "العربية" else "English"
    val hexColor = remember(accentSeedArgb) {
        String.format("#%06X", (accentSeedArgb.toInt() and 0xFFFFFF))
    }

    val showRouterGroup = initialSection == SettingsSection.ALL || initialSection == SettingsSection.ROUTER
    val showGeneralGroups = initialSection == SettingsSection.ALL || initialSection == SettingsSection.GENERAL
    val showUpdatesGroup = initialSection == SettingsSection.ALL || initialSection == SettingsSection.UPDATES || initialSection == SettingsSection.GENERAL

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // =====================================================================
        // 1. Router & Connection (Collapsible Summary Card + Remote Access)
        // =====================================================================
        if (showRouterGroup) {
            SettingsSectionLabel(
                title = if (isArabic) "الراوتر والاتصال" else "ROUTER & CONNECTION",
                color = p.muted
            )
            CalmCard(
                borderColor = if (isRouterAuthenticated) p.green.border else p.orange.border,
                contentPadding = PaddingValues(15.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { routerExpanded = !routerExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmIconBox(
                        icon = Lucide.Router,
                        tone = if (isRouterAuthenticated) p.green else p.orange,
                        size = 40.dp,
                        corner = 14.dp
                    )
                    Spacer(modifier = Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.router_profile),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = "${profile.gatewayIp} • ${profile.driverType.name}",
                            fontSize = 11.5.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CalmPill(
                        text = if (isRouterAuthenticated) {
                            if (isArabic) "متصل ✓" else "Connected ✓"
                        } else {
                            if (isArabic) "يحتاج إعداد" else "Setup"
                        },
                        tone = if (isRouterAuthenticated) p.green else p.orange
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (routerExpanded) Lucide.ChevronUp else Lucide.ChevronDown,
                        contentDescription = null,
                        tint = p.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = routerExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = p.border)

                        if (routerAuthMessage.isNotBlank()) {
                            Text(
                                text = routerAuthMessage,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isRouterAuthenticated) p.green.text else p.orange.text
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = gatewayIp,
                                onValueChange = { gatewayIp = it },
                                label = { Text(stringResource(R.string.router_ip)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            CalmSoftButton(
                                text = if (isArabic) "تلقائي" else "Auto",
                                tone = p.blue,
                                onClick = { scope.launch { gatewayIp = onAutoDetectIp() } }
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.router_driver),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.muted
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RouterDriverType.entries.forEach { d ->
                                    CalmChip(
                                        text = d.name.replace("_", " "),
                                        selected = driverType == d,
                                        onClick = { driverType = d }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(stringResource(R.string.username)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = {
                                Text(
                                    if (hasSavedPassword && password.isBlank()) {
                                        if (isArabic) "كلمة المرور محفوظة (اتركها فارغة للإبقاء)" else "Saved & encrypted (leave blank to keep)"
                                    } else {
                                        stringResource(R.string.password)
                                    }
                                )
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Lucide.EyeOff else Lucide.Eye,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = p.muted
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.save_to_passkey),
                                fontSize = 12.5.sp,
                                color = p.text,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = saveToSystemPass,
                                onCheckedChange = { saveToSystemPass = it },
                                colors = switchColors
                            )
                        }

                        // Opt-In Remote Access nested cleanly inside Router & Connection
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.cardSoft)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { remoteExpanded = !remoteExpanded },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Lucide.Globe,
                                        contentDescription = null,
                                        tint = if (remoteMode != RemoteAccessMode.DISABLED) p.orange.text else p.muted,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.remote_access_title),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = p.text
                                        )
                                        Text(
                                            text = remoteMode.name.replace("_", " "),
                                            fontSize = 10.5.sp,
                                            color = p.muted
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (remoteExpanded) Lucide.ChevronUp else Lucide.ChevronDown,
                                    contentDescription = null,
                                    tint = p.faint,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            AnimatedVisibility(visible = remoteExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.remote_access_warning),
                                        fontSize = 11.sp,
                                        color = p.muted
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        RemoteAccessMode.entries.forEach { m ->
                                            CalmChip(
                                                text = m.name.replace("_", " "),
                                                selected = remoteMode == m,
                                                onClick = { remoteMode = m }
                                            )
                                        }
                                    }
                                    if (remoteMode != RemoteAccessMode.DISABLED) {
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
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CalmSoftButton(
                                text = stringResource(R.string.autofill_passkey),
                                tone = p.purple,
                                icon = Lucide.KeyRound,
                                onClick = {
                                    scope.launch {
                                        PasskeyCredentialHelper.requestSavedPassword(context).onSuccess { cred ->
                                            username = cred.username
                                            password = cred.password
                                            if (cred.hostHint.isNotBlank()) gatewayIp = cred.hostHint
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            CalmSoftButton(
                                text = stringResource(R.string.open_router_admin),
                                tone = p.sand,
                                icon = Lucide.ExternalLink,
                                onClick = onOpenRouterAdmin,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = {
                                onSaveProfile(profile.name, gatewayIp, driverType, username, password, remoteMode, remoteEndpoint)
                                if (saveToSystemPass && password.isNotBlank()) {
                                    scope.launch {
                                        PasskeyCredentialHelper.savePasswordToSystemVault(context, username, gatewayIp, password)
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.sageDeep)
                        ) {
                            Text(
                                text = stringResource(R.string.test_and_save),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 2. App Preferences & Security (NO duplicate theme/lang controls!)
        // =====================================================================
        if (showGeneralGroups) {
            SettingsSectionLabel(
                title = if (isArabic) "التفضيلات والأمان" else "PREFERENCES & SECURITY",
                color = p.muted
            )
            CalmCard(contentPadding = PaddingValues(horizontal = 15.dp, vertical = 6.dp)) {
                SettingsNavRow(
                    icon = Lucide.Palette,
                    tone = p.green,
                    title = if (isArabic) "المظهر واللغة والألوان" else "Appearance, language & colors",
                    subtitle = "$themeLabel • $langLabel • $hexColor",
                    onClick = onOpenPreferencesSheet,
                    showDivider = false
                )
                HorizontalDivider(color = p.border)
                SettingsSwitchRow(
                    icon = Lucide.Fingerprint,
                    tone = p.blue,
                    title = stringResource(R.string.biometric_lock),
                    subtitle = if (isArabic) "طلب البصمة أو الوجه عند فتح التطبيق" else "Require fingerprint or face unlock to open app",
                    checked = biometricEnabled,
                    onCheckedChange = onBiometricChange,
                    switchColors = switchColors
                )
            }

            // =================================================================
            // 3. Alerts & Background Monitoring (Monthly Quota removed — lives in More)
            // =================================================================
            SettingsSectionLabel(
                title = if (isArabic) "التنبيهات والمراقبة" else "ALERTS & MONITORING",
                color = p.muted
            )
            CalmCard(contentPadding = PaddingValues(horizontal = 15.dp, vertical = 6.dp)) {
                SettingsSwitchRow(
                    icon = Lucide.Bell,
                    tone = p.purple,
                    title = if (isArabic) "تنبيه عند اتصال أي جهاز" else "Alert when any device joins",
                    subtitle = if (isArabic) "إشعار فوري فور دخول أي جهاز للشبكة" else "Notify immediately when a device connects",
                    checked = notifyAllConnections,
                    onCheckedChange = onNotifyAllConnectionsChange,
                    switchColors = switchColors
                )
                HorizontalDivider(color = p.border)
                SettingsSwitchRow(
                    icon = Lucide.Activity,
                    tone = p.orange,
                    title = if (isArabic) "مراقبة الشبكة في الخلفية" else "Background Live Guard",
                    subtitle = if (isArabic) "استمرار التنبيهات حتى والتطبيق مغلق" else "Keep monitoring alerts while app is closed",
                    checked = liveGuardEnabled,
                    onCheckedChange = onLiveGuardChange,
                    switchColors = switchColors
                )
                HorizontalDivider(color = p.border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            CalmIconBox(icon = Lucide.Gauge, tone = p.sand, size = 36.dp, corner = 12.dp, iconSize = 18.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isArabic) "حد تنبيه السرعة العالية" else "Speed anomaly threshold",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = p.text
                            )
                        }
                        CalmLtrText(
                            text = "${thresholdSlider.toInt()} Mbps",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                            color = p.sageText
                        )
                    }
                    Slider(
                        value = thresholdSlider,
                        onValueChange = { thresholdSlider = it },
                        valueRange = 5f..100f,
                        onValueChangeFinished = { onSpeedThresholdChange(thresholdSlider.toDouble()) },
                        colors = SliderDefaults.colors(
                            thumbColor = p.sageDeep,
                            activeTrackColor = p.sageDeep,
                            inactiveTrackColor = p.cardSoft
                        )
                    )
                }
            }
        }

        // =====================================================================
        // 4. Updates & Encrypted Offline Backup
        // =====================================================================
        if (showUpdatesGroup) {
            SettingsSectionLabel(
                title = if (isArabic) "التحديثات والنسخ الاحتياطي" else "UPDATES & BACKUP",
                color = p.muted
            )
            CalmCard(
                borderColor = if (availableRelease != null) p.green.border else p.border,
                contentPadding = PaddingValues(15.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { updatesExpanded = !updatesExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmIconBox(icon = Lucide.CloudDownload, tone = p.blue, size = 40.dp, corner = 14.dp)
                    Spacer(modifier = Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.github_updates),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} • ${BuildConfig.GITHUB_REPO}",
                            fontSize = 11.5.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (availableRelease != null) {
                        CalmPill(text = availableRelease!!.tagName, tone = p.green)
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = if (updatesExpanded) Lucide.ChevronUp else Lucide.ChevronDown,
                        contentDescription = null,
                        tint = p.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = updatesExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(color = p.border)
                        CalmSoftButton(
                            text = if (isCheckingUpdate) {
                                if (isArabic) "جاري الفحص..." else "Checking..."
                            } else {
                                stringResource(R.string.check_updates)
                            },
                            tone = p.blue,
                            icon = Lucide.CloudDownload,
                            enabled = !isCheckingUpdate,
                            onClick = {
                                scope.launch {
                                    isCheckingUpdate = true
                                    updateStatus = if (isArabic) "جاري الفحص من GitHub..." else "Checking GitHub Releases..."
                                    when (val res = updater.checkForUpdate()) {
                                        is UpdateCheckResult.UpdateAvailable -> {
                                            availableRelease = res.release
                                            updateStatus = if (isArabic) {
                                                "يتوفر إصدار جديد ${res.release.tagName}"
                                            } else {
                                                "New version ${res.release.tagName} available!"
                                            }
                                        }
                                        is UpdateCheckResult.UpToDate -> {
                                            availableRelease = null
                                            updateStatus = if (isArabic) {
                                                "لديك أحدث إصدار (v${res.currentVersion})"
                                            } else {
                                                "Up to date (v${res.currentVersion})"
                                            }
                                        }
                                        is UpdateCheckResult.Error -> {
                                            updateStatus = "Error: ${res.message}"
                                        }
                                    }
                                    isCheckingUpdate = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        updateStatus?.let {
                            Text(it, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = p.blue.text)
                        }
                        availableRelease?.let { rel ->
                            Button(
                                onClick = {
                                    if (!updater.canRequestPackageInstalls()) {
                                        updater.openInstallPermissionSettings()
                                    } else {
                                        scope.launch {
                                            downloadProgress = 0f
                                            val res = updater.downloadAndVerifyApk(rel) { pr -> downloadProgress = pr }
                                            downloadProgress = -1f
                                            res.onSuccess { apkFile -> updater.launchInPlaceInstaller(apkFile) }
                                                .onFailure { err -> updateStatus = "Update failed: ${err.message}" }
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = p.sageDeep)
                            ) {
                                Text(
                                    "${stringResource(R.string.update_now)} (${rel.tagName})",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        if (downloadProgress >= 0f) {
                            Spacer(modifier = Modifier.height(4.dp))
                            CalmAnimatedUpdateBar(
                                progress = downloadProgress,
                                label = stringResource(
                                    R.string.home_update_installing,
                                    (downloadProgress * 100).toInt()
                                )
                            )
                        }
                    }
                }
            }
        }

        if (showGeneralGroups) {
            CalmCard(contentPadding = PaddingValues(15.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { backupExpanded = !backupExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmIconBox(icon = Lucide.Archive, tone = p.purple, size = 40.dp, corner = 14.dp)
                    Spacer(modifier = Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.encrypted_backup),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = if (isArabic) "AES-256-GCM • محلي بدون سحابة" else "AES-256-GCM • Local offline export",
                            fontSize = 11.5.sp,
                            color = p.muted
                        )
                    }
                    Icon(
                        imageVector = if (backupExpanded) Lucide.ChevronUp else Lucide.ChevronDown,
                        contentDescription = null,
                        tint = p.faint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = backupExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(color = p.border)
                        OutlinedTextField(
                            value = backupPass,
                            onValueChange = { backupPass = it },
                            label = {
                                Text(if (isArabic) "كلمة سر النسخة المشفّرة (6+ أحرف)" else "Backup Passphrase (6+ chars)")
                            },
                            visualTransformation = if (showBackupPass) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showBackupPass = !showBackupPass }) {
                                    Icon(
                                        imageVector = if (showBackupPass) Lucide.EyeOff else Lucide.Eye,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = p.muted
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CalmSoftButton(
                                text = if (isArabic) "تصدير" else "Export",
                                tone = p.green,
                                onClick = {
                                    scope.launch {
                                        runCatching { onExportBackup(backupPass) }
                                            .onSuccess {
                                                backupBlob = it
                                                copiedBackup = false
                                                backupError = false
                                                backupStatus = if (isArabic) {
                                                    "تم إنشاء نسخة مشفّرة (${it.length} حرف)"
                                                } else {
                                                    "Encrypted backup generated (${it.length} chars)"
                                                }
                                            }
                                            .onFailure {
                                                backupError = true
                                                backupStatus = it.message
                                            }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            CalmSoftButton(
                                text = if (isArabic) "استيراد" else "Restore",
                                tone = p.blue,
                                onClick = {
                                    scope.launch {
                                        val r = onImportBackup(backupBlob, backupPass)
                                        backupError = r.isFailure
                                        backupStatus = if (r.isSuccess) {
                                            if (isArabic) "تم الاستيراد بنجاح ✓" else "Restored successfully ✓"
                                        } else {
                                            r.exceptionOrNull()?.message
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (backupBlob.isNotBlank()) {
                            OutlinedTextField(
                                value = backupBlob,
                                onValueChange = { backupBlob = it },
                                label = { Text(if (isArabic) "محتوى النسخة المشفّرة" else "Encrypted Backup Payload") },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 3,
                                shape = RoundedCornerShape(14.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CalmSoftButton(
                                    text = if (copiedBackup) (if (isArabic) "تم النسخ" else "Copied")
                                    else (if (isArabic) "نسخ" else "Copy"),
                                    tone = p.sand,
                                    icon = if (copiedBackup) Lucide.Check else Lucide.Copy,
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("RouterControl Backup", backupBlob))
                                        copiedBackup = true
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                CalmSoftButton(
                                    text = if (isArabic) "مشاركة" else "Share",
                                    tone = p.purple,
                                    icon = Lucide.Share2,
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, backupBlob)
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(share, null)) }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        backupStatus?.let {
                            Text(
                                text = it,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (backupError) p.orange.text else p.green.text
                            )
                        }
                    }
                }
            }

            // =================================================================
            // 5. About & Open Source License
            // =================================================================
            SettingsSectionLabel(
                title = if (isArabic) "حول التطبيق" else "ABOUT",
                color = p.muted
            )
            CalmCard(contentPadding = PaddingValues(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalmIconBox(icon = Lucide.Info, tone = p.sand, size = 40.dp, corner = 14.dp)
                    Spacer(modifier = Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Router Control v${BuildConfig.VERSION_NAME}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = "Copyright © 2026 ${BuildConfig.COPYRIGHT_HOLDER}",
                            fontSize = 11.5.sp,
                            color = p.sageText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    CalmIconBox(icon = Lucide.ShieldCheck, tone = p.green, size = 34.dp, corner = 11.dp, iconSize = 17.dp)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${BuildConfig.LICENSE_NAME} • Offline-First Privacy • github.com/${BuildConfig.GITHUB_REPO}",
                    fontSize = 11.sp,
                    color = p.muted
                )
            }
        }

        Spacer(modifier = Modifier.height(88.dp))
    }
}

@Composable
private fun SettingsSectionLabel(title: String, color: Color) {
    Text(
        text = title,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        color = color,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean
) {
    val p = calm()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column {
        if (showDivider) HorizontalDivider(color = p.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmIconBox(icon = icon, tone = tone, size = 36.dp, corner = 12.dp, iconSize = 18.dp)
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (isRtl) Lucide.ChevronLeft else Lucide.ChevronRight,
                contentDescription = null,
                tint = p.faint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchColors: androidx.compose.material3.SwitchColors
) {
    val p = calm()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 62.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(icon = icon, tone = tone, size = 36.dp, corner = 12.dp, iconSize = 18.dp)
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = p.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = switchColors
        )
    }
}
