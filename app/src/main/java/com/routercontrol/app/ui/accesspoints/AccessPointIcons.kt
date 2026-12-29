/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.accesspoints

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Cctv
import com.composables.icons.lucide.Coffee
import com.composables.icons.lucide.Fan
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lamp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Radar
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.Utensils
import com.composables.icons.lucide.WandSparkles
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale

data class AccessPointIconOption(
    val key: String?,
    val icon: ImageVector,
    @StringRes val labelRes: Int
)

val accessPointIconOptions: List<AccessPointIconOption> = listOf(
    AccessPointIconOption(null, Lucide.WandSparkles, R.string.ap_icon_auto),
    AccessPointIconOption("wifi", Lucide.Wifi, R.string.ap_icon_wifi),
    AccessPointIconOption("router", Lucide.Router, R.string.ap_icon_router),
    AccessPointIconOption("repeater", Lucide.Radio, R.string.ap_icon_repeater),
    AccessPointIconOption("mesh", Lucide.Radar, R.string.ap_icon_mesh),
    AccessPointIconOption("home", Lucide.House, R.string.ap_icon_home),
    AccessPointIconOption("bedroom", Lucide.Lamp, R.string.ap_icon_bedroom),
    AccessPointIconOption("living", Lucide.Tv, R.string.ap_icon_living),
    AccessPointIconOption("office", Lucide.Monitor, R.string.ap_icon_office),
    AccessPointIconOption("gaming", Lucide.Gamepad2, R.string.ap_icon_gaming),
    AccessPointIconOption("kitchen", Lucide.Utensils, R.string.ap_icon_kitchen),
    AccessPointIconOption("dining", Lucide.Coffee, R.string.ap_icon_dining),
    AccessPointIconOption("balcony", Lucide.Sun, R.string.ap_icon_balcony),
    AccessPointIconOption("garage", Lucide.Car, R.string.ap_icon_garage),
    AccessPointIconOption("entrance", Lucide.Cctv, R.string.ap_icon_entrance),
    AccessPointIconOption("hallway", Lucide.Fan, R.string.ap_icon_hallway),
    AccessPointIconOption("server", Lucide.Server, R.string.ap_icon_server),
    AccessPointIconOption("outdoor", Lucide.Globe, R.string.ap_icon_outdoor)
)

fun resolveAccessPointIcon(customIcon: String?): ImageVector {
    val key = customIcon?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    if (key != null) {
        accessPointIconOptions.firstOrNull { it.key == key }?.let { return it.icon }
    }
    return Lucide.Wifi
}

fun resolveAccessPointIcon(ap: AccessPointNode): ImageVector =
    resolveAccessPointIcon(ap.customIcon)

/** Animated 4-column grid picker for choosing a persistent custom icon for an Access Point. */
@Composable
fun AccessPointIconPickerGrid(
    selectedKey: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val haptics = LocalHapticFeedback.current
    val normalizedSelected = selectedKey?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    val rows = remember { accessPointIconOptions.chunked(4) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(p.cardSoft)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalmIconBox(
                icon = resolveAccessPointIcon(normalizedSelected),
                tone = p.green,
                size = 40.dp,
                corner = 13.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.device_icon_picker_preview),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.muted
                )
                val selectedOption = accessPointIconOptions.firstOrNull { it.key == normalizedSelected }
                    ?: accessPointIconOptions.first()
                Text(
                    text = stringResource(selectedOption.labelRes),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { option ->
                        val isSelected = normalizedSelected == option.key
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) p.sageSoft else p.cardSoft,
                            animationSpec = CalmMotion.colorTween,
                            label = "apIconBg_${option.key}"
                        )
                        val border by animateColorAsState(
                            targetValue = if (isSelected) p.sageDeep else p.border,
                            animationSpec = CalmMotion.colorTween,
                            label = "apIconBorder_${option.key}"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isSelected) p.sageText else p.muted,
                            animationSpec = CalmMotion.colorTween,
                            label = "apIconFg_${option.key}"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (isSelected) 1.04f else 1f,
                            animationSpec = CalmMotion.snappySpring,
                            label = "apIconScale_${option.key}"
                        )
                        val interactionSource = remember { MutableInteractionSource() }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 62.dp)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .calmPressScale(interactionSource, targetScale = 0.92f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .border(if (isSelected) 1.5.dp else 1.dp, border, RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = androidx.compose.material3.ripple(),
                                    onClick = {
                                        if (!isSelected) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelect(option.key)
                                    }
                                )
                                .padding(horizontal = 4.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = stringResource(option.labelRes),
                                tint = fg,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(option.labelRes),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) p.sageText else p.text,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(4 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Standalone 1-tap dialog opened when tapping an Access Point's icon box directly. */
@Composable
fun AccessPointIconPickerDialog(
    ap: AccessPointNode,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    var pickedKey by remember(ap.id, ap.bssid, ap.customIcon) { mutableStateOf(ap.customIcon) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = stringResource(R.string.ap_icon_picker_title),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Text(
                    text = ap.displayLabel,
                    fontSize = 12.sp,
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                AccessPointIconPickerGrid(
                    selectedKey = pickedKey,
                    onSelect = { pickedKey = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelect(pickedKey) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Unified Edit Access Point dialog for renaming and picking a persistent custom icon. */
@Composable
fun EditAccessPointDialog(
    ap: AccessPointNode,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> Unit
) {
    val p = calm()
    var nameInput by remember(ap.id, ap.bssid) {
        mutableStateOf(ap.customName.ifBlank { ap.name })
    }
    var selectedIcon by remember(ap.id, ap.bssid, ap.customIcon) {
        mutableStateOf(ap.customIcon)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.ap_edit_title),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.ap_name_label)) },
                    placeholder = { Text(stringResource(R.string.ap_name_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.ap_icon_picker_title),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                AccessPointIconPickerGrid(
                    selectedKey = selectedIcon,
                    onSelect = { selectedIcon = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(nameInput.trim(), selectedIcon) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
