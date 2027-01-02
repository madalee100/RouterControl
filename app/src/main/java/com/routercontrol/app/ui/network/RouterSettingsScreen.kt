/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.network

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Share2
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
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.ltrIsolate
import com.routercontrol.app.ui.theme.CalmTone
import java.util.Locale

private enum class DnsFilterTab {
    ALL, SPEED, AD_BLOCK, FAMILY, SECURITY
}

private data class DnsRowModel(
    val name: String,
    val primaryIp: String,
    val secondaryIp: String,
    val latencyMs: Int?,
    val tagEn: String,
    val tagAr: String
)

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
    canRenewWanIp: Boolean = false,
    isRenewingWanIp: Boolean = false,
    onRenewWanIp: () -> Unit = {},
    bottomSpacerDp: Int = 96
) {
    val p = calm()
    val context = LocalContext.current
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val clipboard = LocalClipboardManager.current

    val benchmarkByPrimary = remember(dnsBenchmarks) {
        dnsBenchmarks.associateBy { it.primaryIp }
    }
    val fastestDns = remember(dnsBenchmarks) {
        RouterAuditorEngine.pickFastestStandardDns(dnsBenchmarks)
    }

    // DNS state
    var dnsFilter by remember { mutableStateOf(DnsFilterTab.ALL) }
    var primaryDnsInput by remember(routerConfig.currentDnsPrimary, fastestDns?.primaryIp) {
        mutableStateOf(fastestDns?.primaryIp ?: routerConfig.currentDnsPrimary)
    }
    var secondaryDnsInput by remember(routerConfig.currentDnsSecondary, fastestDns?.secondaryIp) {
        mutableStateOf(fastestDns?.secondaryIp ?: routerConfig.currentDnsSecondary)
    }
    var selectedDnsLabel by remember(fastestDns?.name) { mutableStateOf(fastestDns?.name ?: "") }
    var showAllDns by remember { mutableStateOf(false) }

    // Channel state
    var selectedCh24 by remember(routerConfig.wifiChannel24, routerConfig.autoChannel24) {
        mutableIntStateOf(if (routerConfig.autoChannel24) 0 else routerConfig.wifiChannel24.coerceIn(0, 13))
    }
    var selectedCh5 by remember(routerConfig.wifiChannel5, routerConfig.autoChannel5) {
        mutableIntStateOf(if (routerConfig.autoChannel5) 0 else routerConfig.wifiChannel5.coerceIn(0, 165))
    }

    // Wi-Fi SSID & Password state
    var editing5Ghz by remember { mutableStateOf(false) }
    var showWifiEditor by remember { mutableStateOf(false) }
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
    var copiedWifiField by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onRefreshSettings()
    }
    LaunchedEffect(copiedWifiField) {
        if (copiedWifiField != null) {
            kotlinx.coroutines.delay(1600L)
            copiedWifiField = null
        }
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

    val dnsRows = remember(dnsBenchmarks, fastestDns) {
        val presets = RouterAuditorEngine.GLOBAL_DNS_PRESETS
        val presetByIp = presets.associateBy { it.primaryIp }
        val rows = mutableListOf<DnsRowModel>()
        val seen = mutableSetOf<String>()
        val candidates = buildList {
            fastestDns?.let { add(it) }
            addAll(dnsBenchmarks.filter { it.latencyMs > 0 }.sortedBy { it.latencyMs })
            presets.forEach { pres ->
                val b = dnsBenchmarks.firstOrNull { it.primaryIp == pres.primaryIp }
                add(
                    b ?: DnsBenchmarkResult(
                        name = pres.name,
                        primaryIp = pres.primaryIp,
                        secondaryIp = pres.secondaryIp,
                        latencyMs = 0,
                        isFamilySafe = pres.isFamilySafe,
                        blocksAds = pres.blocksAds
                    )
                )
            }
        }
        candidates.forEach { c ->
            if (rows.size < 2 && seen.add(c.primaryIp)) {
                val pres = presetByIp[c.primaryIp]
                rows += DnsRowModel(
                    name = pres?.name ?: c.name,
                    primaryIp = c.primaryIp,
                    secondaryIp = c.secondaryIp,
                    latencyMs = c.latencyMs.takeIf { it > 0 },
                    tagEn = pres?.tagEn ?: "",
                    tagAr = pres?.tagAr ?: ""
                )
            }
        }
        rows
    }

    val primaryValid = RouterAuditorEngine.isValidIpv4(primaryDnsInput)
    val secondaryValid = secondaryDnsInput.isBlank() || RouterAuditorEngine.isValidIpv4(secondaryDnsInput)
    val activeSsid = if (editing5Ghz) ssid5Input else ssid24Input
    val activePass = if (editing5Ghz) pass5Input else pass24Input
    val ssidError = RouterAuditorEngine.validateWifiSsid(activeSsid)
    val passError = RouterAuditorEngine.validateWifiPassword(activePass)
    val applyDnsName = selectedDnsLabel.ifBlank {
        RouterAuditorEngine.GLOBAL_DNS_PRESETS.firstOrNull { it.primaryIp == primaryDnsInput.trim() }?.name
            ?: stringResource(R.string.rs_dns_title)
    }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Best DNS card
        CalmCard(contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Globe,
                    tone = p.blue,
                    size = 34.dp,
                    corner = 12.dp,
                    iconSize = 17.dp
                )
                Spacer(modifier = Modifier.width(9.dp))
                Text(
                    text = stringResource(R.string.calm_net_dns_title),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    modifier = Modifier.weight(1f)
                )
                if (dnsBenchmarks.isNotEmpty()) {
                    MiniTag(
                        text = stringResource(R.string.calm_net_dns_measured),
                        tone = p.green
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                }
                IconButton(
                    onClick = onBenchmarkDns,
                    enabled = !isBenchmarkingDns && !isApplying,
                    modifier = Modifier.size(48.dp)
                ) {
                    if (isBenchmarkingDns) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = p.sageDeep
                        )
                    } else {
                        Icon(
                            imageVector = Lucide.Gauge,
                            contentDescription = stringResource(R.string.rs_dns_find_best),
                            tint = p.sageText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (isBenchmarkingDns) {
                Text(
                    text = stringResource(R.string.rs_dns_testing),
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.sageText,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))

            dnsRows.forEachIndexed { idx, row ->
                if (idx > 0) HorizontalDivider(color = p.border)
                val selected = primaryDnsInput.trim() == row.primaryIp
                val isFastest = row.primaryIp == fastestDns?.primaryIp
                val bg by animateColorAsState(
                    targetValue = if (selected) p.sageSoft else Color.Transparent,
                    label = "dnsRowBg"
                )
                DnsCompactRow(
                    icon = if (isFastest) Lucide.Cloud else Lucide.Search,
                    iconTone = if (isFastest) p.blue else p.orange,
                    name = row.name,
                    subText = row.primaryIp,
                    subIsLtr = true,
                    latencyMs = row.latencyMs,
                    tag = if (isFastest) stringResource(R.string.calm_net_dns_fastest) else null,
                    selected = selected,
                    bg = bg,
                    onClick = {
                        primaryDnsInput = row.primaryIp
                        secondaryDnsInput = row.secondaryIp
                        selectedDnsLabel = row.name
                    }
                )
            }

            // Router / ISP current DNS row
            HorizontalDivider(color = p.border)
            val routerDnsIp = routerConfig.currentDnsPrimary.trim()
            val routerSelected = routerDnsIp.isNotBlank() && primaryDnsInput.trim() == routerDnsIp
            val routerLatency = benchmarkByPrimary[routerDnsIp]?.latencyMs?.takeIf { it > 0 }
            val routerBg by animateColorAsState(
                targetValue = if (routerSelected) p.sageSoft else Color.Transparent,
                label = "routerDnsRowBg"
            )
            DnsCompactRow(
                icon = Lucide.Router,
                iconTone = p.sand,
                name = stringResource(R.string.calm_net_dns_router),
                subText = if (routerDnsIp.isNotBlank()) {
                    ltrIsolate(routerDnsIp)
                } else {
                    stringResource(R.string.calm_net_dns_auto)
                },
                subIsLtr = false,
                latencyMs = routerLatency,
                tag = null,
                selected = routerSelected,
                bg = routerBg,
                onClick = {
                    primaryDnsInput = routerConfig.currentDnsPrimary
                    secondaryDnsInput = routerConfig.currentDnsSecondary
                    selectedDnsLabel = ""
                }
            )

            Spacer(modifier = Modifier.height(6.dp))
            CalmSoftButton(
                text = stringResource(
                    R.string.calm_net_dns_apply,
                    ltrIsolate(applyDnsName)
                ),
                icon = Lucide.Check,
                tone = CalmTone(soft = p.sage, text = Color.White, border = p.sage),
                enabled = primaryValid && secondaryValid && !isApplying,
                onClick = {
                    onApplyDns(
                        primaryDnsInput.trim(),
                        secondaryDnsInput.trim(),
                        applyDnsName
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            // Expandable full DNS list & custom DNS
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showAllDns = !showAllDns }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.calm_net_dns_all),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.sageText,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showAllDns) Lucide.ChevronUp else Lucide.ChevronDown,
                        contentDescription = null,
                        tint = p.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = showAllDns,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column {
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
                    Spacer(modifier = Modifier.height(6.dp))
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.rs_dns_custom_label),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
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
                }
            }
        }

        // 2. Wi-Fi channels card
        val report = channelScanReport
        val scanOk = report?.scanSucceeded == true
        val suggested24 = report?.takeIf { it.scanSucceeded }?.recommendedChannel24
        val suggested5 = report?.takeIf { it.scanSucceeded }?.recommendedChannel5
        val fallback24 = remember {
            listOf(34, 52, 74, 46, 96, 62, 38, 86, 54, 72, 42, 60, 32).map { it / 100f }
        }
        val fallback5 = remember {
            listOf(24, 88, 30, 26, 22, 34, 28, 24, 30, 22, 26, 20, 24).map { it / 100f }
        }
        val channels24 = remember { (1..13).toList() }
        val channels5 = remember { RouterAuditorEngine.CHANNELS_5_NON_DFS.take(13) }
        val heights24 = remember(report) {
            spectrumHeights(report?.channelCounts24 ?: emptyMap(), channels24, fallback24)
        }
        val heights5 = remember(report) {
            spectrumHeights(report?.channelCounts5 ?: emptyMap(), channels5, fallback5)
        }
        val pick24 = suggested24 ?: if (selectedCh24 == 0) 0 else selectedCh24
        val pick5 = suggested5 ?: if (selectedCh5 == 0) 0 else selectedCh5
        val highlight24 = when {
            pick24 != 0 -> pick24
            routerConfig.autoChannel24 -> routerConfig.wifiChannel24
            else -> routerConfig.wifiChannel24
        }
        val highlight5 = when {
            pick5 != 0 -> pick5
            else -> routerConfig.wifiChannel5
        }
        val applyLabel24 = if (selectedCh24 == 0) stringResource(R.string.rs_auto_short) else selectedCh24.toString()
        val applyLabel5 = if (selectedCh5 == 0) stringResource(R.string.rs_auto_short) else selectedCh5.toString()

        CalmCard(contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Radio,
                    tone = p.orange,
                    size = 34.dp,
                    corner = 12.dp,
                    iconSize = 17.dp
                )
                Spacer(modifier = Modifier.width(9.dp))
                Text(
                    text = stringResource(R.string.calm_net_channels_title),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    modifier = Modifier.weight(1f)
                )
                MiniTag(
                    text = stringResource(R.string.calm_net_channels_auto),
                    tone = p.green
                )
                Spacer(modifier = Modifier.width(2.dp))
                IconButton(
                    onClick = onScanChannels,
                    enabled = !isScanningChannels && !isApplying,
                    modifier = Modifier.size(48.dp)
                ) {
                    if (isScanningChannels) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = p.sageDeep
                        )
                    } else {
                        Icon(
                            imageVector = Lucide.Sparkles,
                            contentDescription = stringResource(R.string.rs_channels_assist),
                            tint = p.sageText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (isScanningChannels) {
                Text(
                    text = stringResource(R.string.rs_channels_scanning),
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.sageText,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))

            ChannelSpectrumRow(
                bandLabel = "2.4 GHz",
                statusLabel = stringResource(
                    if (heights24.average() > 0.6) R.string.calm_net_band_crowded else R.string.calm_net_band_calm
                ),
                heights = heights24,
                highlightIndex = channels24.indexOf(highlight24),
                accent = p.orange.text,
                pickText = if (pick24 == 0) stringResource(R.string.rs_auto_short) else pick24.toString(),
                pickTag = stringResource(R.string.calm_net_channel_suggested),
                pickTagColor = p.orange.text,
                selected = suggested24 != null && selectedCh24 == suggested24,
                onClick = {
                    val target = suggested24 ?: if (selectedCh24 == 0) routerConfig.wifiChannel24 else selectedCh24
                    selectedCh24 = target
                }
            )
            HorizontalDivider(color = p.border)
            ChannelSpectrumRow(
                bandLabel = "5 GHz",
                statusLabel = stringResource(
                    if (heights5.average() > 0.6) R.string.calm_net_band_crowded else R.string.calm_net_band_calm
                ),
                heights = heights5,
                highlightIndex = channels5.indexOf(highlight5),
                accent = p.blue.text,
                pickText = if (pick5 == 0) stringResource(R.string.rs_auto_short) else pick5.toString(),
                pickTag = stringResource(R.string.calm_net_channel_ideal),
                pickTagColor = p.sageText,
                selected = suggested5 != null && selectedCh5 == suggested5,
                onClick = {
                    val target = suggested5 ?: if (selectedCh5 == 0) routerConfig.wifiChannel5 else selectedCh5
                    selectedCh5 = target
                }
            )

            if (report != null) {
                Spacer(modifier = Modifier.height(4.dp))
                if (scanOk) {
                    Text(
                        text = stringResource(
                            R.string.rs_channels_scan_summary,
                            report.totalNetworks24,
                            report.totalNetworks5
                        ),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.muted
                    )
                } else {
                    Text(
                        text = stringResource(R.string.rs_channels_scan_empty),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.orange.text
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalmSoftButton(
                    text = stringResource(R.string.rs_apply_ch24, applyLabel24),
                    icon = Lucide.Check,
                    tone = p.orange,
                    enabled = !isApplying,
                    onClick = { onApplyChannel(false, selectedCh24) },
                    modifier = Modifier.weight(1f)
                )
                CalmSoftButton(
                    text = stringResource(R.string.rs_apply_ch5, applyLabel5),
                    icon = Lucide.Check,
                    tone = p.blue,
                    enabled = !isApplying,
                    onClick = { onApplyChannel(true, selectedCh5) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Main router Wi-Fi credentials card
        CalmCard(contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Lock,
                    tone = p.green,
                    size = 34.dp,
                    corner = 12.dp,
                    iconSize = 17.dp
                )
                Spacer(modifier = Modifier.width(9.dp))
                Text(
                    text = stringResource(R.string.calm_net_main_wifi_title),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefreshSettings,
                    enabled = !isLoadingSettings && !isApplying,
                    modifier = Modifier.size(48.dp)
                ) {
                    if (isLoadingSettings) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = p.sageDeep
                        )
                    } else {
                        Icon(
                            imageVector = Lucide.RefreshCw,
                            contentDescription = stringResource(R.string.rs_refresh_from_router),
                            tint = p.sageText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showWifiEditor = !showWifiEditor },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (showWifiEditor) Lucide.Check else Lucide.Pencil,
                        contentDescription = stringResource(R.string.calm_net_wifi_edit),
                        tint = if (showWifiEditor) p.sageText else p.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (routerModel.isNotBlank() || gatewayIp.isNotBlank()) {
                Row(
                    modifier = Modifier.padding(bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (routerModel.isNotBlank()) {
                        CalmLtrText(
                            text = routerModel,
                            style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                            color = p.muted
                        )
                    }
                    if (gatewayIp.isNotBlank()) {
                        CalmLtrText(
                            text = gatewayIp,
                            style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                            color = p.muted
                        )
                    }
                }
            }

            // Band toggle (2.4 / 5 GHz)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.cardSoft)
                    .border(1.dp, p.border, RoundedCornerShape(14.dp))
                    .padding(3.dp),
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

            Spacer(modifier = Modifier.height(4.dp))

            val shownSsid = if (editing5Ghz) ssid5Input else ssid24Input
            val shownPass = if (editing5Ghz) pass5Input else pass24Input
            val shownSsidText = shownSsid.ifBlank {
                if (editing5Ghz) wifiSettings.radio5.ssid else wifiSettings.radio24.ssid
            }
            val shownPassText = shownPass.ifBlank {
                if (editing5Ghz) wifiSettings.radio5.password else wifiSettings.radio24.password
            }

            // Network name row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.calm_net_wifi_name),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.muted
                    )
                    CalmLtrText(
                        text = shownSsidText.ifBlank { "—" },
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = p.text,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(shownSsidText))
                        copiedWifiField = "ssid"
                    },
                    enabled = shownSsidText.isNotBlank(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (copiedWifiField == "ssid") Lucide.Check else Lucide.Copy,
                        contentDescription = stringResource(R.string.settings_copy),
                        tint = if (copiedWifiField == "ssid") p.sageText else p.muted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            HorizontalDivider(color = p.border)
            // Password row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.calm_net_wifi_password),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.muted
                    )
                    if (showPassword) {
                        CalmLtrText(
                            text = shownPassText.ifBlank { "—" },
                            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                            color = p.text,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    } else {
                        Text(
                            text = "•".repeat(shownPassText.length.coerceIn(8, 14)),
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showPassword = !showPassword },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (showPassword) Lucide.EyeOff else Lucide.Eye,
                        contentDescription = stringResource(R.string.guest_toggle_password_visibility),
                        tint = p.muted,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(shownPassText))
                        copiedWifiField = "pass"
                    },
                    enabled = shownPassText.isNotBlank(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (copiedWifiField == "pass") Lucide.Check else Lucide.Copy,
                        contentDescription = stringResource(R.string.rs_copy_password),
                        tint = if (copiedWifiField == "pass") p.sageText else p.muted,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Wi-Fi QR & Share (matches Guest Wi-Fi card; requires password so QR is never invalid nopass)
            if (shownSsidText.isNotBlank() && shownPassText.isNotBlank()) {
                val activeBandLabel = if (editing5Ghz) "5 GHz" else "2.4 GHz"
                val qrPayload = remember(shownSsidText, shownPassText) {
                    val escapedSsid = shownSsidText.replace(";", "\\;").replace(":", "\\:")
                    val escapedPass = shownPassText.replace(";", "\\;").replace(":", "\\:")
                    "WIFI:T:WPA;S:$escapedSsid;P:$escapedPass;;"
                }
                val wifiQrBitmap = remember(qrPayload) {
                    guestManager.generateQrBitmap(qrPayload, 440)
                }
                HorizontalDivider(color = p.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    wifiQrBitmap?.let { bmp ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .border(1.dp, p.border, RoundedCornerShape(18.dp))
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.guest_qr_cd),
                                modifier = Modifier.size(86.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.calm_net_main_wifi_qr_title),
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.calm_net_guest_qr_sub),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = p.muted,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        CalmSoftButton(
                            text = stringResource(R.string.guest_share),
                            tone = p.blue,
                            icon = Lucide.Share2,
                            onClick = {
                                val shareText = context.getString(
                                    R.string.calm_net_main_wifi_share_body,
                                    activeBandLabel,
                                    shownSsidText,
                                    shownPassText
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            }
                        )
                    }
                }
            }

            // Expandable Wi-Fi editor
            AnimatedVisibility(
                visible = showWifiEditor,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = p.border)
                    val bandLabel = if (editing5Ghz) "5 GHz" else "2.4 GHz"
                    val ssidVal = if (editing5Ghz) ssid5Input else ssid24Input
                    val passVal = if (editing5Ghz) pass5Input else pass24Input
                    val byteCount = ssidVal.trim().toByteArray(Charsets.UTF_8).size
                    OutlinedTextField(
                        value = ssidVal,
                        onValueChange = { updated ->
                            if (editing5Ghz) ssid5Input = updated else ssid24Input = updated
                        },
                        label = { Text(stringResource(R.string.rs_wifi_ssid_label, bandLabel)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Lucide.Wifi,
                                contentDescription = null,
                                tint = p.sageDeep,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        supportingText = {
                            val msg = when (RouterAuditorEngine.validateWifiSsid(ssidVal)) {
                                "empty" -> if (ssidVal.isNotEmpty()) stringResource(R.string.rs_err_ssid_empty) else "$byteCount / 32"
                                "too_long" -> stringResource(R.string.rs_err_ssid_long)
                                "invalid_chars" -> stringResource(R.string.rs_err_ssid_chars)
                                else -> "$byteCount / 32"
                            }
                            Text(msg, fontSize = 11.sp, lineHeight = 14.sp)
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
                            if (editing5Ghz) pass5Input = updated else pass24Input = updated
                        },
                        label = { Text(stringResource(R.string.rs_wifi_pass_label, bandLabel)) },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(
                                    enabled = passVal.isNotEmpty(),
                                    onClick = {
                                        clipboard.setText(AnnotatedString(passVal))
                                        copiedWifiField = "pass"
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Lucide.Copy,
                                        contentDescription = stringResource(R.string.rs_copy_password),
                                        tint = p.muted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showPassword = !showPassword },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showPassword) Lucide.EyeOff else Lucide.Eye,
                                        contentDescription = stringResource(R.string.guest_toggle_password_visibility),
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
                            Text(msg, fontSize = 11.sp, lineHeight = 14.sp)
                        },
                        isError = passVal.isNotEmpty() && RouterAuditorEngine.validateWifiPassword(passVal) != null,
                        singleLine = true,
                        colors = textFieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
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
                            icon = Lucide.Check,
                            tone = CalmTone(soft = p.sage, text = Color.White, border = p.sage),
                            enabled = ssidError == null && passError == null && !isApplying,
                            onClick = { confirmWifiSaveBand5 = editing5Ghz },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = stringResource(R.string.rs_wifi_reconnect_note),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = p.muted
                    )
                }
            }

            if (!showWifiEditor) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showWifiEditor = true }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Lucide.Pencil,
                            contentDescription = null,
                            tint = p.sageText,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.calm_net_wifi_edit),
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.sageText
                        )
                    }
                }
            }

            if (canRenewWanIp) {
                Spacer(modifier = Modifier.height(4.dp))
                CalmSoftButton(
                    text = stringResource(
                        if (isRenewingWanIp) R.string.rs_renewing_wan_ip else R.string.rs_renew_wan_ip
                    ),
                    icon = Lucide.RefreshCw,
                    tone = p.green,
                    enabled = !isRenewingWanIp && !isApplying,
                    onClick = onRenewWanIp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            CalmSoftButton(
                text = stringResource(R.string.calm_net_open_admin),
                icon = Lucide.ExternalLink,
                tone = p.blue,
                onClick = onOpenAdminPage,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(bottomSpacerDp.dp))
    }
}

private fun spectrumHeights(
    counts: Map<Int, Int>,
    channels: List<Int>,
    fallback: List<Float>
): List<Float> {
    val values = channels.map { counts[it] ?: 0 }
    val max = values.maxOrNull() ?: 0
    if (max <= 0) return fallback
    return values.map { v ->
        ((20f + (v.toFloat() / max.toFloat()) * 80f).coerceIn(20f, 100f)) / 100f
    }
}

@Composable
private fun DnsCompactRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTone: CalmTone,
    name: String,
    subText: String,
    subIsLtr: Boolean,
    latencyMs: Int?,
    tag: String?,
    selected: Boolean,
    bg: Color,
    onClick: () -> Unit
) {
    val p = calm()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(
            icon = icon,
            tone = iconTone,
            size = 30.dp,
            corner = 11.dp,
            iconSize = 14.dp
        )
        Spacer(modifier = Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = name,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                if (tag != null) {
                    MiniTag(text = tag, tone = p.green)
                }
            }
            if (subIsLtr) {
                CalmLtrText(
                    text = subText,
                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = p.muted,
                    modifier = Modifier.padding(top = 1.dp)
                )
            } else {
                Text(
                    text = subText,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.muted,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
        if (latencyMs != null) {
            Text(
                text = ltrIsolate("$latencyMs ms"),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                color = p.text,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (selected) p.sageDeep else Color.Transparent)
                .border(1.5.dp, if (selected) p.sageDeep else p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Lucide.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun ChannelSpectrumRow(
    bandLabel: String,
    statusLabel: String,
    heights: List<Float>,
    highlightIndex: Int,
    accent: Color,
    pickText: String,
    pickTag: String,
    pickTagColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val p = calm()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.width(54.dp)) {
            CalmLtrText(
                text = bandLabel,
                style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                color = p.text,
                textAlign = TextAlign.Start
            )
            Text(
                text = statusLabel,
                fontSize = 8.5.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.muted
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .height(24.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            heights.forEachIndexed { idx, h ->
                val isHi = idx == highlightIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(h.coerceIn(0.15f, 1f))
                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                        .background(if (isHi) accent else p.border)
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Column(
            modifier = Modifier
                .width(58.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) p.sageSoft else Color.Transparent)
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CalmLtrText(
                text = pickText,
                style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Black),
                color = p.text,
                textAlign = TextAlign.Center
            )
            Text(
                text = pickTag,
                fontSize = 8.5.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                color = pickTagColor,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MiniTag(text: String, tone: CalmTone) {
    Text(
        text = text,
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.Bold,
        color = tone.text,
        modifier = Modifier
            .clip(CircleShape)
            .background(tone.soft)
            .border(1.dp, tone.border, CircleShape)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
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
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isBest) {
                    MiniTag(text = stringResource(R.string.rs_dns_best_chip), tone = p.green)
                } else if (activeOnRouter) {
                    MiniTag(
                        text = stringResource(R.string.rs_dns_active_chip),
                        tone = CalmTone(soft = p.sageSoft, text = p.sageText, border = p.sageBorder)
                    )
                }
            }
            Text(
                text = if (isArabic) preset.tagAr else preset.tagEn,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = p.muted
            )
            CalmLtrText(
                text = "${preset.primaryIp} / ${preset.secondaryIp}",
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = p.text.copy(alpha = 0.78f)
            )
        }

        if (latencyMs != null && latencyMs != 0) {
            MiniTag(
                text = if (latencyMs > 0) ltrIsolate("$latencyMs ms")
                else stringResource(R.string.rs_dns_unreachable),
                tone = latencyTone
            )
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
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CalmLtrText(
            text = label,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = fg,
            textAlign = TextAlign.Center
        )
    }
}
