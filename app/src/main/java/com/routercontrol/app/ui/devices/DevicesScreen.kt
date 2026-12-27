/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.AuraVioletGaming
import com.routercontrol.app.ui.theme.BrandCyanGlow
import java.util.Locale

@Composable
fun DevicesScreen(
    devices: List<ClientDevice>,
    onToggleBlock: (String, Boolean) -> Unit,
    onTrustDevice: (String) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onAssignParentalGroup: (String, String?) -> Unit,
    onToggleParentalGroup: (String, Boolean) -> Unit,
    onWakeOnLan: (String) -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    var selectedFilter by remember { mutableStateOf("ALL") }
    var editingDevice by remember { mutableStateOf<ClientDevice?>(null) }

    val filtered = remember(devices, selectedFilter) {
        when (selectedFilter) {
            "ONLINE" -> devices.filter { it.isOnline && !it.isBlocked }
            "BLOCKED" -> devices.filter { it.isBlocked }
            "UNKNOWN" -> devices.filter { !it.isTrusted }
            else -> devices
        }
    }

    val groups = remember(devices) {
        devices.mapNotNull { it.parentalGroup?.takeIf { g -> g.isNotBlank() } }.distinct()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.devices_title),
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedFilter == "ALL",
                    onClick = { selectedFilter = "ALL" },
                    label = { Text("${stringResource(R.string.filter_all)} (${devices.size})") }
                )
                FilterChip(
                    selected = selectedFilter == "ONLINE",
                    onClick = { selectedFilter = "ONLINE" },
                    label = { Text(stringResource(R.string.filter_online)) }
                )
                FilterChip(
                    selected = selectedFilter == "BLOCKED",
                    onClick = { selectedFilter = "BLOCKED" },
                    label = { Text(stringResource(R.string.filter_blocked)) }
                )
                FilterChip(
                    selected = selectedFilter == "UNKNOWN",
                    onClick = { selectedFilter = "UNKNOWN" },
                    label = { Text(stringResource(R.string.filter_unknown)) }
                )
            }
        }

        // Parental Groups Bar
        if (groups.isNotEmpty()) {
            item {
                BentoGlassCard(accentGlow = AuraAmberWarn) {
                    Text(stringResource(R.string.parental_groups), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    groups.forEach { groupName ->
                        val count = devices.count { it.parentalGroup == groupName }
                        val allPaused = devices.filter { it.parentalGroup == groupName }.all { it.isBlocked }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$groupName ($count)", fontWeight = FontWeight.SemiBold)
                            Button(
                                onClick = { onToggleParentalGroup(groupName, !allPaused) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (allPaused) AuraEmeraldSafe else AuraAmberWarn
                                )
                            ) {
                                Text(
                                    if (allPaused) stringResource(R.string.resume_group)
                                    else stringResource(R.string.pause_group)
                                )
                            }
                        }
                    }
                }
            }
        }

        items(filtered, key = { it.mac }) { dev ->
            val glow = when {
                dev.isBlocked -> AuraCoralDanger
                !dev.isTrusted -> AuraAmberWarn
                dev.isGamingConsole -> AuraVioletGaming
                else -> null
            }
            BentoGlassCard(accentGlow = glow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = dev.displayLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { editingDevice = dev }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                            }
                        }
                        Text(
                            text = "${dev.ip} • ${dev.mac}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${dev.vendor} • ${dev.band} • ${"%.1f".format(dev.totalConsumedGb)} GB",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        SignalBadgePill(
                            text = if (dev.isBlocked) {
                                if (isArabic) "محظور" else "Blocked"
                            } else {
                                "↓ ${"%.1f".format(dev.downloadMbps)} Mbps"
                            },
                            color = if (dev.isBlocked) AuraCoralDanger else BrandCyanGlow
                        )
                        if (dev.isGamingConsole) {
                            Spacer(modifier = Modifier.height(4.dp))
                            SignalBadgePill("Console", AuraVioletGaming)
                        } else if (!dev.isTrusted) {
                            Spacer(modifier = Modifier.height(4.dp))
                            SignalBadgePill(if (isArabic) "غير معروف" else "Unknown", AuraAmberWarn)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onToggleBlock(dev.mac, !dev.isBlocked) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (dev.isBlocked) AuraEmeraldSafe else AuraCoralDanger
                        )
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (dev.isBlocked) stringResource(R.string.unblock_device)
                            else stringResource(R.string.block_device)
                        )
                    }

                    if (!dev.isTrusted) {
                        OutlinedButton(
                            onClick = { onTrustDevice(dev.mac) },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.trust_device))
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onWakeOnLan(dev.mac) },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WoL")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(86.dp)) }
    }

    editingDevice?.let { dev ->
        var nameInput by remember(dev.mac) { mutableStateOf(dev.customName.ifBlank { dev.hostname }) }
        var groupInput by remember(dev.mac) { mutableStateOf(dev.parentalGroup.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingDevice = null },
            title = { Text(if (isArabic) "تعديل بيانات الجهاز" else "Edit Device") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(if (isArabic) "اسم مخصص" else "Custom Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = groupInput,
                        onValueChange = { groupInput = it },
                        label = { Text(if (isArabic) "مجموعة الأطفال (مثل: Kids)" else "Parental Group (e.g. Kids)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRenameDevice(dev.mac, nameInput)
                    onAssignParentalGroup(dev.mac, groupInput.ifBlank { null })
                    editingDevice = null
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { editingDevice = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
