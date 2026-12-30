/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.network

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.audit.RouterAuditorEngine
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.model.DnsBenchmarkResult
import com.routercontrol.app.domain.model.DnsPresetCategory
import com.routercontrol.app.domain.model.GlobalDnsPreset
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterWifiSettings
import com.routercontrol.app.domain.model.WifiChannelScanReport
import com.routercontrol.app.ui.components.BentoHero3DCard
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.WifiChannelGraph
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.theme.CalmTone
import com.routercontrol.app.ui.theme.LocalCalmPalette
import java.util.Locale

private enum class DnsFilterTab {
    ALL, SPEED, AD_BLOCK, FAMILY, SECURITY
}

@Composable
fun RouterSettingsScreen(
    routerModel: String,
    gatewayIp: String,
    routerConfig: RouterConfigSnapshot,
    wifiSettings: RouterWifiSettings,
    dnsBenchmarks: List<DnsBenchmarkResult>,
    channelScanReport: WifiChannelScanReport?,
    guestManager: TimedGuestWifiManager,
    isLoadingSettings: Boolean,
    isBenchmarkingDns: Boolean,
    isScanningChannels: Boolean,
    isApplying: Boolean,
    onRefreshSettings: () -> Unit,
    onBenchmarkDns: () -> Unit,
    onApplyDns: (primary: String, secondary: String, label: String) -> Unit,
    onScanChannels: () -> Unit,
    onApplyChannel: (is5Ghz: Boolean, channel: Int) -> Unit,
    onSaveWifiCredentials: (is5Ghz: Boolean, ssid: String, password: String) -> Unit,
    onOpenAdminPage: () -> Unit,
    bottomSpacerDp: Int = 96
) {
    val p = calm()
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val clipboard = LocalClipboardManager.current

    // DNS state
    var dnsFilter by remember { mutableStateOf(DnsFilterTab.ALL) }
    var primaryDnsInput by remember(routerConfig.currentDnsPrimary) {
        mutableStateOf(routerConfig.currentDnsPrimary)
    }
    var secondaryDnsInput by remember(routerConfig.currentDnsSecondary) {
        mutableStateOf(routerConfig.currentDnsSecondary)
    }
    var selectedDnsLabel by remember { mutableStateOf("") }

    // Channel state
    var selectedCh24 by remember(routerConfig.wifiChannel24, routerConfig.autoChannel24) {
        mutableIntStateOf(if (routerConfig.autoChannel24) 0 else routerConfig.wifiChannel24.coerceIn(0, 13))
    }
    var selectedCh5 by remember(routerConfig.wifiChannel5, routerConfig.autoChannel5) {
        mutableIntStateOf(if (routerConfig.autoChannel5) 0 else routerConfig.wifiChannel5.coerceIn(0, 165))
    }

    // Wi-Fi SSID & Password state
    var editing5Ghz by remember { mutableStateOf(false) }
    var ssid24Input by remember(wifiSettings.radio24.ssid) {
        mutableStateOf(wifiSettings.radio24.ssid)
    }
    var pass24Input by remember(wifiSettings.radio24.password) {
        mutableStateOf(wifiSettings.radio24.password)
    }
    var ssid5Input by remember(wifiSettings.radio5.ssid) {
        mutableStateOf(wifiSettings.radio5.ssid)
    }
    var pass5Input by remember(wifiSettings.radio5.password) {
        mutableStateOf(wifiSettings.radio5.password)
    }
    var showPassword by remember { mutableStateOf(false) }
    var confirmWifiSaveBand5 by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        onRefreshSettings()
    }

    val benchmarkByPrimary = remember(dnsBenchmarks) {
        dnsBenchmarks.associateBy { it.primaryIp }
    }
    val fastestDns = remember(dnsBenchmarks) {
        RouterAuditorEngine.pickFastestStandardDns(dnsBenchmarks)
    }

    val filteredPresets = remember(dnsFilter, benchmarkByPrimary) {
        val base = when (dnsFilter) {
            DnsFilterTab.ALL -> RouterAuditorEngine.GLOBAL_DNS_PRESETS
            DnsFilterTab.SPEED -> RouterAuditorEngine.GLOBAL_DNS_PRESETS.filter { it.category == DnsPresetCategory.SPEED }
            DnsFilterTab.AD_BLOCK -> RouterAuditorEngine.GLOBAL_DNS_PRESETS.filter { it.blocksAds }
            DnsFilterTab.FAMILY -> RouterAuditorEngine.GLOBAL_DNS_PRESETS.filter { it.isFamilySafe }
            DnsFilterTab.SECURITY -> RouterAuditorEngine.GLOBAL_DNS_PRESETS.filter {
                it.category == DnsPresetCategory.SECURITY || it.category == DnsPresetCategory.PRIVACY
            }
        }
        // Sort by measured latency when benchmarks exist (reachable fastest first)
        if (benchmarkByPrimary.isEmpty()) base
        else base.sortedWith(
            compareBy<GlobalDnsPreset> {
                val ms = benchmarkByPrimary[it.primaryIp]?.latencyMs ?: 0
                ms <= 0
            }.thenBy {
                val ms = benchmarkByPrimary[it.primaryIp]?.latencyMs ?: Int.MAX_VALUE
                if (ms > 0) ms else Int.MAX_VALUE
            }
        )
    }

    val primaryValid = RouterAuditorEngine.isValidIpv4(primaryDnsInput)
    val secondaryValid = secondaryDnsInput.isBlank() || RouterAuditorEngine.isValidIpv4(secondaryDnsInput)
    val activeSsid = if (editing5Ghz) ssid5Input else ssid24Input
    val activePass = if (editing5Ghz) pass5Input else pass24Input
    val ssidError = RouterAuditorEngine.validateWifiSsid(activeSsid)
    val passError = RouterAuditorEngine.validateWifiPassword(activePass)

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = p.sageDeep,
        unfocusedBorderColor = p.border,
        focusedTextColor = p.text,
        unfocusedTextColor = p.text,
        focusedLabelColor = p.sageDeep,
        unfocusedLabelColor = p.muted,
        cursorColor = p.sageDeep
    )

    if (confirmWifiSaveBand5 != null) {
        val is5 = confirmWifiSaveBand5 == true
        val bandName = if (is5) "5 GHz" else "2.4 GHz"
        val newSsid = (if (is5) ssid5Input else ssid24Input).trim()
        val newPass = if (is5) pass5Input else pass24Input
        AlertDialog(
            onDismissRequest = { confirmWifiSaveBand5 = null },
            containerColor = p.card,
            titleContentColor = p.text,
            textContentColor = p.muted,
            title = {
                Text(
                    text = stringResource(R.string.rs_wifi_confirm_title, bandName),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.rs_wifi_confirm_body, bandName, newSsid),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmWifiSaveBand5 = null
                        onSaveWifiCredentials(is5, newSsid, newPass)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.rs_wifi_confirm_apply),
                        color = p.sageDeep,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmWifiSaveBand5 = null }) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        color = p.muted
                    )
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 6.dp,
            bottom = bottomSpacerDp.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Hero 3D Router Settings Card
        item(key = "rs_hero") {
            BentoHero3DCard(
                drawableRes = R.drawable.img_hero_router_3d,
                visualDescription = stringResource(R.string.network_router_settings_title),
                glowColor = p.sage,
                isScanning = isLoadingSettings || isBenchmarkingDns || isScanningChannels,
                startContent = {
                    Text(
                        text = stringResource(R.string.network_router_settings_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = routerModel.ifBlank { stringResource(R.string.network_main_router) },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    CalmLtrText(
                        text = gatewayIp,
                        style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                },
                bottomContent = {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HeroMiniBadge(
                            label = "DNS ${routerConfig.currentDnsPrimary.ifBlank { "—" }}"
                        )
                        HeroMiniBadge(
                            label = "2.4G CH ${if (routerConfig.autoChannel24) stringResource(R.string.rs_auto_short) else routerConfig.wifiChannel24}"
                        )
                        HeroMiniBadge(
                            label = "5G CH ${if (routerConfig.autoChannel5) stringResource(R.string.rs_auto_short) else routerConfig.wifiChannel5}"
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalmSoftButton(
                            text = if (isLoadingSettings) {
                                stringResource(R.string.rs_reading)
                            } else {
                                stringResource(R.string.rs_refresh_from_router)
                            },
                            icon = Lucide.RefreshCw,
                            tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder).copy(
                                soft = Color.White.copy(alpha = 0.16f),
                                border = Color.White.copy(alpha = 0.28f),
                                text = Color.White
                            ),
                            enabled = !isLoadingSettings && !isApplying,
                            onClick = onRefreshSettings,
                            modifier = Modifier.weight(1f)
                        )
                        CalmSoftButton(
                            text = stringResource(R.string.rs_open_router_page),
                            icon = Lucide.ExternalLink,
                            tone = p.blue.copy(
                                soft = Color.White.copy(alpha = 0.10f),
                                border = Color.White.copy(alpha = 0.22f),
                                text = Color.White
                            ),
                            onClick = onOpenAdminPage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            )
        }

        // 2. DNS Configuration & Global DNS Finder
        item(key = "rs_dns") {
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CalmIconBox(icon = Lucide.Globe, tone = p.blue, size = 40.dp, iconSize = 20.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.rs_dns_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.rs_dns_subtitle),
                            fontSize = 12.sp,
                            color = p.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CalmPill(
                        text = routerConfig.currentDnsPrimary.ifBlank { "—" },
                        tone = p.blue,
                        ltrText = true
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Find Best DNS Assist Button
                CalmSoftButton(
                    text = if (isBenchmarkingDns) {
                        stringResource(R.string.rs_dns_testing)
                    } else {
                        stringResource(R.string.rs_dns_find_best)
                    },
                    icon = Lucide.Gauge,
                    tone = p.green,
                    enabled = !isBenchmarkingDns && !isApplying,
                    onClick = onBenchmarkDns,
                    modifier = Modifier.fillMaxWidth()
                )

                if (fastestDns != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.green.soft)
                            .border(1.dp, p.green.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Sparkles,
                            contentDescription = null,
                            tint = p.green.text,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.rs_dns_best_banner, fastestDns.name, fastestDns.latencyMs),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.green.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            CalmLtrText(
                                text = "${fastestDns.primaryIp} / ${fastestDns.secondaryIp}",
                                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                color = p.green.text.copy(alpha = 0.85f)
                            )
                        }
                        TextButton(
                            enabled = !isApplying,
                            onClick = {
                                primaryDnsInput = fastestDns.primaryIp
                                secondaryDnsInput = fastestDns.secondaryIp
                                selectedDnsLabel = fastestDns.name
                                onApplyDns(fastestDns.primaryIp, fastestDns.secondaryIp, fastestDns.name)
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.rs_dns_use_best),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = p.green.text
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CalmChip(
                        text = stringResource(R.string.rs_filter_all),
                        selected = dnsFilter == DnsFilterTab.ALL,
                        onClick = { dnsFilter = DnsFilterTab.ALL },
                        tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder)
                    )
                    CalmChip(
                        text = stringResource(R.string.rs_filter_speed),
                        selected = dnsFilter == DnsFilterTab.SPEED,
                        onClick = { dnsFilter = DnsFilterTab.SPEED },
                        tone = p.blue
                    )
                    CalmChip(
                        text = stringResource(R.string.rs_filter_adblock),
                        selected = dnsFilter == DnsFilterTab.AD_BLOCK,
                        onClick = { dnsFilter = DnsFilterTab.AD_BLOCK },
                        tone = p.orange
                    )
                    CalmChip(
                        text = stringResource(R.string.rs_filter_family),
                        selected = dnsFilter == DnsFilterTab.FAMILY,
                        onClick = { dnsFilter = DnsFilterTab.FAMILY },
                        tone = p.green
                    )
                    CalmChip(
                        text = stringResource(R.string.rs_filter_security),
                        selected = dnsFilter == DnsFilterTab.SECURITY,
                        onClick = { dnsFilter = DnsFilterTab.SECURITY },
                        tone = p.blue
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Global DNS preset selector list
                filteredPresets.forEachIndexed { idx, preset ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = p.border.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    val bench = benchmarkByPrimary[preset.primaryIp]
                    val isSelected = primaryDnsInput.trim() == preset.primaryIp
                    val isActiveOnRouter = routerConfig.currentDnsPrimary.trim() == preset.primaryIp
                    val isBest = fastestDns?.primaryIp == preset.primaryIp

                    DnsPresetRow(
                        preset = preset,
                        isArabic = isArabic,
                        benchmark = bench,
                        selected = isSelected,
                        activeOnRouter = isActiveOnRouter,
                        isBest = isBest,
                        onClick = {
                            primaryDnsInput = preset.primaryIp
                            secondaryDnsInput = preset.secondaryIp
                            selectedDnsLabel = preset.name
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Manual / Custom DNS inputs
                Text(
                    text = stringResource(R.string.rs_dns_custom_label),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.muted
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = primaryDnsInput,
                        onValueChange = {
                            primaryDnsInput = it
                            selectedDnsLabel = ""
                        },
                        label = { Text(stringResource(R.string.rs_dns_primary)) },
                        singleLine = true,
                        isError = primaryDnsInput.isNotBlank() && !primaryValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = textFieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = secondaryDnsInput,
                        onValueChange = {
                            secondaryDnsInput = it
                            selectedDnsLabel = ""
                        },
                        label = { Text(stringResource(R.string.rs_dns_secondary)) },
                        singleLine = true,
                        isError = secondaryDnsInput.isNotBlank() && !secondaryValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = textFieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                CalmSoftButton(
                    text = stringResource(R.string.rs_dns_apply),
                    icon = Lucide.Check,
                    tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder),
                    enabled = primaryValid && secondaryValid && !isApplying,
                    onClick = {
                        onApplyDns(
                            primaryDnsInput.trim(),
                            secondaryDnsInput.trim(),
                            selectedDnsLabel
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 3. Wi-Fi Channels (2.4 GHz & 5 GHz)
        item(key = "rs_channels") {
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CalmIconBox(icon = Lucide.Radio, tone = p.orange, size = 40.dp, iconSize = 20.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.rs_channels_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.rs_channels_subtitle),
                            fontSize = 12.sp,
                            color = p.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                CalmSoftButton(
                    text = if (isScanningChannels) {
                        stringResource(R.string.rs_channels_scanning)
                    } else {
                        stringResource(R.string.rs_channels_assist)
                    },
                    icon = Lucide.Sparkles,
                    tone = p.orange,
                    enabled = !isScanningChannels && !isApplying,
                    onClick = onScanChannels,
                    modifier = Modifier.fillMaxWidth()
                )

                if (channelScanReport != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (channelScanReport.scanSucceeded) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(p.green.soft)
                                .border(1.dp, p.green.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.rs_channels_scan_summary,
                                    channelScanReport.totalNetworks24,
                                    channelScanReport.totalNetworks5
                                ),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.green.text,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    selectedCh24 = channelScanReport.recommendedChannel24
                                    selectedCh5 = channelScanReport.recommendedChannel5
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.rs_channels_pick_best),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = p.green.text
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.rs_channels_scan_empty),
                            fontSize = 12.sp,
                            color = p.orange.text
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2.4 GHz Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.rs_ch24_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    channelScanReport?.takeIf { it.scanSucceeded }?.let { rep ->
                        CalmPill(
                            text = stringResource(R.string.rs_ch_best_badge, rep.recommendedChannel24),
                            tone = p.green
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                WifiChannelGraph(
                    channelCounts = channelScanReport?.channelCounts24 ?: emptyMap(),
                    recommendedChannel = channelScanReport?.recommendedChannel24 ?: 11
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val rec24 = channelScanReport?.takeIf { it.scanSucceeded }?.recommendedChannel24
                    CalmChip(
                        text = stringResource(R.string.rs_auto_short),
                        selected = selectedCh24 == 0,
                        onClick = { selectedCh24 = 0 },
                        tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder)
                    )
                    RouterAuditorEngine.CHANNELS_24.forEach { ch ->
                        val isRec = rec24 == ch
                        CalmChip(
                            text = if (isRec) "★ $ch" else "$ch",
                            selected = selectedCh24 == ch,
                            onClick = { selectedCh24 = ch },
                            tone = if (isRec) p.green else CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                CalmSoftButton(
                    text = stringResource(
                        R.string.rs_apply_ch24,
                        if (selectedCh24 == 0) stringResource(R.string.rs_auto_short) else "$selectedCh24"
                    ),
                    icon = Lucide.Check,
                    tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder),
                    enabled = !isApplying,
                    onClick = { onApplyChannel(false, selectedCh24) },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = p.border.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(14.dp))

                // 5 GHz Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.rs_ch5_title),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    channelScanReport?.takeIf { it.scanSucceeded }?.let { rep ->
                        CalmPill(
                            text = stringResource(R.string.rs_ch_best_badge, rep.recommendedChannel5),
                            tone = p.green
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Channel5GhzBarChart(
                    channelCounts5 = channelScanReport?.channelCounts5 ?: emptyMap(),
                    recommendedChannel = channelScanReport?.recommendedChannel5 ?: 36
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val rec5 = channelScanReport?.takeIf { it.scanSucceeded }?.recommendedChannel5
                    CalmChip(
                        text = stringResource(R.string.rs_auto_short),
                        selected = selectedCh5 == 0,
                        onClick = { selectedCh5 = 0 },
                        tone = p.blue
                    )
                    RouterAuditorEngine.CHANNELS_5_NON_DFS.forEach { ch ->
                        val isRec = rec5 == ch
                        CalmChip(
                            text = if (isRec) "★ $ch" else "$ch",
                            selected = selectedCh5 == ch,
                            onClick = { selectedCh5 = ch },
                            tone = if (isRec) p.green else p.blue
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                CalmSoftButton(
                    text = stringResource(
                        R.string.rs_apply_ch5,
                        if (selectedCh5 == 0) stringResource(R.string.rs_auto_short) else "$selectedCh5"
                    ),
                    icon = Lucide.Check,
                    tone = p.blue,
                    enabled = !isApplying,
                    onClick = { onApplyChannel(true, selectedCh5) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 4. Wi-Fi Name (SSID) & Password for 2.4 GHz & 5 GHz
        item(key = "rs_wifi_creds") {
            CalmCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CalmIconBox(icon = Lucide.KeyRound, tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder), size = 40.dp, iconSize = 20.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.rs_wifi_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.rs_wifi_subtitle),
                            fontSize = 12.sp,
                            color = p.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2.4 GHz / 5 GHz Switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.cardSoft)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BandTogglePill(
                        label = "2.4 GHz",
                        selected = !editing5Ghz,
                        onClick = { editing5Ghz = false },
                        modifier = Modifier.weight(1f)
                    )
                    BandTogglePill(
                        label = "5 GHz",
                        selected = editing5Ghz,
                        onClick = { editing5Ghz = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                AnimatedContent(
                    targetState = editing5Ghz,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "wifiBandFields"
                ) { is5 ->
                    val ssidVal = if (is5) ssid5Input else ssid24Input
                    val passVal = if (is5) pass5Input else pass24Input
                    val bandLabel = if (is5) "5 GHz" else "2.4 GHz"
                    val byteCount = ssidVal.trim().toByteArray(Charsets.UTF_8).size

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = ssidVal,
                            onValueChange = { updated ->
                                if (is5) ssid5Input = updated else ssid24Input = updated
                            },
                            label = { Text(stringResource(R.string.rs_wifi_ssid_label, bandLabel)) },
                            leadingIcon = {
                                Icon(Lucide.Wifi, contentDescription = null, tint = p.sageDeep, modifier = Modifier.size(18.dp))
                            },
                            supportingText = {
                                val msg = when (RouterAuditorEngine.validateWifiSsid(ssidVal)) {
                                    "empty" -> if (ssidVal.isNotEmpty()) stringResource(R.string.rs_err_ssid_empty) else "$byteCount / 32"
                                    "too_long" -> stringResource(R.string.rs_err_ssid_long)
                                    "invalid_chars" -> stringResource(R.string.rs_err_ssid_chars)
                                    else -> "$byteCount / 32"
                                }
                                Text(msg, fontSize = 11.sp)
                            },
                            isError = ssidVal.isNotEmpty() && RouterAuditorEngine.validateWifiSsid(ssidVal) != null,
                            singleLine = true,
                            colors = textFieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = passVal,
                            onValueChange = { updated ->
                                if (is5) pass5Input = updated else pass24Input = updated
                            },
                            label = { Text(stringResource(R.string.rs_wifi_pass_label, bandLabel)) },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row {
                                    IconButton(
                                        enabled = passVal.isNotEmpty(),
                                        onClick = { clipboard.setText(AnnotatedString(passVal)) }
                                    ) {
                                        Icon(
                                            Lucide.Copy,
                                            contentDescription = stringResource(R.string.rs_copy_password),
                                            tint = p.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            if (showPassword) Lucide.EyeOff else Lucide.Eye,
                                            contentDescription = null,
                                            tint = p.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            supportingText = {
                                val msg = when (RouterAuditorEngine.validateWifiPassword(passVal)) {
                                    "too_short" -> stringResource(R.string.rs_err_pass_short)
                                    "too_long" -> stringResource(R.string.rs_err_pass_long)
                                    "invalid_chars" -> stringResource(R.string.rs_err_pass_chars)
                                    else -> stringResource(R.string.rs_pass_rule_hint)
                                }
                                Text(msg, fontSize = 11.sp)
                            },
                            isError = passVal.isNotEmpty() && RouterAuditorEngine.validateWifiPassword(passVal) != null,
                            singleLine = true,
                            colors = textFieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalmSoftButton(
                        text = stringResource(R.string.rs_generate_password),
                        icon = Lucide.Sparkles,
                        tone = p.blue,
                        onClick = {
                            val generated = guestManager.generateStrongPassword()
                            if (editing5Ghz) pass5Input = generated else pass24Input = generated
                            showPassword = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                    CalmSoftButton(
                        text = stringResource(
                            R.string.rs_save_wifi_btn,
                            if (editing5Ghz) "5G" else "2.4G"
                        ),
                        icon = Lucide.ShieldCheck,
                        tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder),
                        enabled = ssidError == null && passError == null && !isApplying,
                        onClick = { confirmWifiSaveBand5 = editing5Ghz },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.rs_wifi_reconnect_note),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = p.muted
                )
            }
        }
    }
}

@Composable
private fun HeroMiniBadge(label: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        CalmLtrText(
            text = label,
            style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
            color = Color.White
        )
    }
}

@Composable
private fun DnsPresetRow(
    preset: GlobalDnsPreset,
    isArabic: Boolean,
    benchmark: DnsBenchmarkResult?,
    selected: Boolean,
    activeOnRouter: Boolean,
    isBest: Boolean,
    onClick: () -> Unit
) {
    val p = calm()
    val bg by animateColorAsState(
        targetValue = if (selected) p.sageSoft else Color.Transparent,
        label = "dnsRowBg"
    )
    val latencyMs = benchmark?.latencyMs
    val latencyTone = when {
        latencyMs == null || latencyMs == 0 -> p.blue
        latencyMs < 0 -> p.danger
        latencyMs <= 30 -> p.green
        latencyMs <= 65 -> p.blue
        else -> p.orange
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) p.sageDeep else p.cardSoft)
                .border(1.dp, if (selected) p.sageDeep else p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Lucide.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = preset.name,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isBest) {
                    CalmPill(stringResource(R.string.rs_dns_best_chip), p.green)
                } else if (activeOnRouter) {
                    CalmPill(stringResource(R.string.rs_dns_active_chip), CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder))
                }
            }
            Text(
                text = if (isArabic) preset.tagAr else preset.tagEn,
                fontSize = 11.sp,
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            CalmLtrText(
                text = "${preset.primaryIp} / ${preset.secondaryIp}",
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = p.text.copy(alpha = 0.78f)
            )
        }

        if (latencyMs != null && latencyMs != 0) {
            CalmPill(
                text = if (latencyMs > 0) "${latencyMs} ms" else stringResource(R.string.rs_dns_unreachable),
                tone = latencyTone,
                ltrText = latencyMs > 0
            )
        }
    }
}

@Composable
private fun Channel5GhzBarChart(
    channelCounts5: Map<Int, Int>,
    recommendedChannel: Int
) {
    val p = LocalCalmPalette.current
    val channels = RouterAuditorEngine.CHANNELS_5_NON_DFS
    val maxCount = (channelCounts5.values.maxOrNull() ?: 3).coerceAtLeast(3)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(94.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(p.cardSoft)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        channels.forEach { ch ->
            val count = channelCounts5[ch] ?: 0
            val targetRatio = ((count.toFloat() / maxCount.toFloat()) * 0.78f).coerceAtLeast(0.10f)
            val animRatio by animateFloatAsState(
                targetValue = targetRatio,
                animationSpec = tween(420),
                label = "ch5_$ch"
            )
            val isRec = ch == recommendedChannel
            val barColor = when {
                isRec -> p.green.text
                count >= 3 -> p.danger.text
                count >= 2 -> p.orange.text
                else -> p.blue.text
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                if (count > 0) {
                    Text(
                        text = "$count",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.muted
                    )
                }
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height((animRatio * 56f).dp.coerceAtLeast(6.dp))
                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                        .background(barColor.copy(alpha = if (isRec) 0.95f else 0.72f))
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$ch",
                    fontSize = 9.5.sp,
                    fontWeight = if (isRec) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (isRec) p.green.text else p.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun BandTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val bg by animateColorAsState(if (selected) p.sageDeep else Color.Transparent, label = "bandBg")
    val fg by animateColorAsState(if (selected) Color.White else p.muted, label = "bandFg")
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CalmLtrText(
            text = label,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = fg
        )
    }
}
