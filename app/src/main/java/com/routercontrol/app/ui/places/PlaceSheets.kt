/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.places

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.House
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MapPin
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.AwayDisplayMode
import com.routercontrol.app.domain.model.IgnoredNetworkEntry
import com.routercontrol.app.domain.model.PlacePromptState
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterFingerprint
import com.routercontrol.app.domain.model.RouterProfile
import com.routercontrol.app.data.drivers.DriverActionResult
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.theme.CalmTone
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlacesManagerSheet(
    activeProfile: RouterProfile,
    allProfiles: List<RouterProfile>,
    placesWithWeLinked: Set<Long>,
    ignoredNetworks: List<IgnoredNetworkEntry>,
    awayDisplayMode: AwayDisplayMode,
    isAwayFromActivePlace: Boolean,
    lastDetectedFingerprint: RouterFingerprint?,
    onSwitchPlace: (Long) -> Unit,
    onAddNewPlace: suspend (
        name: String,
        gatewayIp: String,
        driverType: RouterDriverType,
        useHttps: Boolean,
        username: String,
        password: String
    ) -> DriverActionResult,
    onRenamePlace: (Long, String) -> Unit,
    onDeletePlace: (Long) -> Unit,
    onSetAwayMode: (AwayDisplayMode) -> Unit,
    onRemoveIgnoredNetwork: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddForm by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<RouterProfile?>(null) }
    var deleteTarget by remember { mutableStateOf<RouterProfile?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmIconBox(
                    icon = if (showAddForm) Lucide.Plus else Lucide.MapPin,
                    tone = p.green,
                    size = 42.dp,
                    corner = 14.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(if (showAddForm) R.string.places_add_new else R.string.places_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(if (showAddForm) R.string.places_add_subtitle else R.string.places_subtitle),
                        fontSize = 11.5.sp,
                        color = p.muted
                    )
                }
            }

            HorizontalDivider(color = p.border)

            if (showAddForm) {
                PlaceCredentialsForm(
                    showNameField = true,
                    initialName = lastDetectedFingerprint?.displayNetworkName?.takeIf {
                        !it.equals(activeProfile.name, ignoreCase = true)
                    } ?: "",
                    initialGatewayIp = lastDetectedFingerprint?.gatewayIp?.ifBlank { "192.168.1.1" } ?: "192.168.1.1",
                    initialDriver = lastDetectedFingerprint?.detectedDriver ?: RouterDriverType.AUTO,
                    initialUsername = "admin",
                    primaryActionLabel = stringResource(R.string.place_test_and_save),
                    secondaryActionLabel = stringResource(R.string.place_back),
                    onSecondary = { showAddForm = false },
                    onSubmit = { name, ip, driver, user, pass ->
                        val useHttps = lastDetectedFingerprint?.detectedUseHttps == true &&
                            ip == lastDetectedFingerprint.gatewayIp
                        val res = onAddNewPlace(name, ip, driver, useHttps, user, pass)
                        if (res.success) {
                            showAddForm = false
                            onDismiss()
                        }
                        res
                    }
                )
            } else {
                // Saved Places list
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    allProfiles.forEach { place ->
                        val isActive = place.id == activeProfile.id
                        val hasWe = place.id in placesWithWeLinked
                        val cardShape = RoundedCornerShape(20.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(if (isActive) p.sageSoft.copy(alpha = 0.72f) else p.cardSoft)
                                .border(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) p.sageDeep else p.border,
                                    shape = cardShape
                                )
                                .clickable(enabled = !isActive) {
                                    onSwitchPlace(place.id)
                                    onDismiss()
                                }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CalmIconBox(
                                    icon = Lucide.House,
                                    tone = if (isActive) p.green else p.sand,
                                    size = 38.dp,
                                    corner = 12.dp,
                                    iconSize = 18.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = place.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CalmLtrText(
                                            text = place.gatewayIp.ifBlank { "192.168.1.1" },
                                            style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                            color = p.muted
                                        )
                                        Text(
                                            text = "• ${shortDriverLabel(place.driverType)}",
                                            fontSize = 11.5.sp,
                                            color = p.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!isActive) {
                                    CalmSoftButton(
                                        text = stringResource(R.string.places_switch_btn),
                                        tone = p.green,
                                        onClick = {
                                            onSwitchPlace(place.id)
                                            onDismiss()
                                        }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isActive) {
                                        CalmPill(
                                            text = stringResource(R.string.places_active_badge),
                                            tone = p.green
                                        )
                                        if (isAwayFromActivePlace) {
                                            CalmPill(
                                                text = stringResource(R.string.places_away_badge),
                                                tone = p.orange
                                            )
                                        }
                                    }
                                    if (hasWe) {
                                        CalmPill(
                                            text = stringResource(R.string.places_we_linked),
                                            tone = p.blue
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { renameTarget = place },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Lucide.Pencil,
                                            contentDescription = stringResource(R.string.places_rename),
                                            tint = p.muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    if (allProfiles.size > 1) {
                                        IconButton(
                                            onClick = { deleteTarget = place },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Lucide.Trash2,
                                                contentDescription = stringResource(R.string.places_delete),
                                                tint = p.danger.text,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { showAddForm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.sageDeep,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Lucide.Plus,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.places_add_new),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                HorizontalDivider(color = p.border)

                // Away display mode preference
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.places_away_mode_title),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.places_away_mode_sub),
                        fontSize = 11.5.sp,
                        color = p.muted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AwayModeChoiceChip(
                            label = stringResource(R.string.places_away_read_only),
                            selected = awayDisplayMode == AwayDisplayMode.READ_ONLY_CACHE,
                            onClick = { onSetAwayMode(AwayDisplayMode.READ_ONLY_CACHE) },
                            modifier = Modifier.weight(1f)
                        )
                        AwayModeChoiceChip(
                            label = stringResource(R.string.places_away_hide),
                            selected = awayDisplayMode == AwayDisplayMode.HIDE_DEVICES,
                            onClick = { onSetAwayMode(AwayDisplayMode.HIDE_DEVICES) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (ignoredNetworks.isNotEmpty()) {
                    HorizontalDivider(color = p.border)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.places_ignored_title),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.places_ignored_sub),
                            fontSize = 11.5.sp,
                            color = p.muted
                        )
                        ignoredNetworks.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(p.cardSoft)
                                    .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Lucide.Ban,
                                    contentDescription = null,
                                    tint = p.muted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.label.ifBlank { entry.ssid.ifBlank { entry.gatewayIp } },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = p.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.gatewayIp.isNotBlank()) {
                                        CalmLtrText(
                                            text = entry.gatewayIp,
                                            style = TextStyle(fontSize = 11.sp),
                                            color = p.muted
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { scope.launch { onRemoveIgnoredNetwork(entry.id) } },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.places_unignore),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.sageDeep
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Rename dialog
    renameTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = p.card,
            title = {
                Text(
                    text = stringResource(R.string.places_rename_title),
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
            },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.place_field_name)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (text.isNotBlank()) {
                            onRenamePlace(target.id, text.trim())
                            renameTarget = null
                        }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.place_save),
                        fontWeight = FontWeight.Bold,
                        color = p.sageDeep
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.place_cancel), color = p.muted)
                }
            }
        )
    }

    // Delete confirmation dialog
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = p.card,
            title = {
                Text(
                    text = stringResource(R.string.places_delete_title, target.name),
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.places_delete_confirm),
                    fontSize = 13.sp,
                    color = p.muted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlace(target.id)
                        deleteTarget = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.places_delete),
                        fontWeight = FontWeight.Bold,
                        color = p.danger.text
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.place_cancel), color = p.muted)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwitchSavedPlaceSheet(
    prompt: PlacePromptState.SwitchToSavedPlace,
    currentPlaceName: String,
    onSwitchToPlace: (Long) -> Unit,
    onStayWithAwayMode: (AwayDisplayMode) -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmIconBox(
                    icon = Lucide.House,
                    tone = p.green,
                    size = 44.dp,
                    corner = 14.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.place_prompt_switch_title, prompt.targetProfile.name),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.place_prompt_switch_sub, prompt.targetProfile.name),
                        fontSize = 12.sp,
                        color = p.muted
                    )
                }
            }

            // Detected network summary box
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.cardSoft)
                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Lucide.Wifi,
                    contentDescription = null,
                    tint = p.sageDeep,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.place_prompt_detected_network, prompt.fingerprint.displayNetworkName),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CalmLtrText(
                        text = prompt.fingerprint.gatewayIp.ifBlank { prompt.targetProfile.gatewayIp },
                        style = TextStyle(fontSize = 11.5.sp),
                        color = p.muted
                    )
                }
            }

            Button(
                onClick = { onSwitchToPlace(prompt.targetProfile.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                )
            ) {
                Icon(imageVector = Lucide.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.place_prompt_switch_cta, prompt.targetProfile.name),
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = { onStayWithAwayMode(AwayDisplayMode.READ_ONLY_CACHE) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.place_prompt_stay_readonly, currentPlaceName),
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            TextButton(
                onClick = { onStayWithAwayMode(AwayDisplayMode.HIDE_DEVICES) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.place_prompt_stay_hide, currentPlaceName),
                    fontSize = 12.sp,
                    lineHeight = 15.5.sp,
                    color = p.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private enum class NewRouterStep { CHOICES, ADD_NEW_PLACE, REPLACE_ROUTER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRouterDetectedSheet(
    prompt: PlacePromptState.NewRouterDetected,
    activePlaceName: String,
    currentUsername: String,
    onAddNewPlace: suspend (
        name: String,
        gatewayIp: String,
        driverType: RouterDriverType,
        useHttps: Boolean,
        username: String,
        password: String
    ) -> DriverActionResult,
    onLinkSameHomeAp: suspend (RouterFingerprint) -> DriverActionResult,
    onReplaceActiveRouter: suspend (
        fingerprint: RouterFingerprint,
        newGatewayIp: String,
        newDriverType: RouterDriverType,
        newUseHttps: Boolean,
        newUsername: String,
        newPassword: String
    ) -> DriverActionResult,
    onIgnoreNetwork: (RouterFingerprint) -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var step by remember(prompt) { mutableStateOf(NewRouterStep.CHOICES) }
    var busyLinkingAp by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmIconBox(
                    icon = Lucide.Router,
                    tone = p.blue,
                    size = 44.dp,
                    corner = 14.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.place_prompt_new_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.place_prompt_new_sub, activePlaceName),
                        fontSize = 12.sp,
                        color = p.muted
                    )
                }
            }

            // Security assurance banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.sageSoft)
                    .border(1.dp, p.sageBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Lucide.ShieldCheck,
                    contentDescription = null,
                    tint = p.sageDeep,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.place_prompt_password_safe),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.sageText
                )
            }

            // Detected router metadata card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.cardSoft)
                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.place_prompt_detected_network, prompt.fingerprint.displayNetworkName),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (prompt.fingerprint.gatewayIp.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.place_prompt_detected_gateway, prompt.fingerprint.gatewayIp),
                        fontSize = 11.5.sp,
                        color = p.muted
                    )
                }
                if (prompt.fingerprint.detectedDriver != RouterDriverType.AUTO) {
                    Text(
                        text = stringResource(
                            R.string.place_prompt_detected_brand,
                            shortDriverLabel(prompt.fingerprint.detectedDriver)
                        ),
                        fontSize = 11.5.sp,
                        color = p.muted
                    )
                }
            }

            AnimatedContent(targetState = step, label = "newRouterStep") { currentStep ->
                when (currentStep) {
                    NewRouterStep.CHOICES -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PlaceChoiceCard(
                                icon = Lucide.Plus,
                                tone = p.green,
                                title = stringResource(R.string.place_prompt_add_new),
                                subtitle = stringResource(R.string.place_prompt_add_new_sub, activePlaceName),
                                onClick = { step = NewRouterStep.ADD_NEW_PLACE }
                            )
                            PlaceChoiceCard(
                                icon = Lucide.Wifi,
                                tone = p.blue,
                                title = stringResource(R.string.place_prompt_same_home_ap),
                                subtitle = stringResource(R.string.place_prompt_same_home_ap_sub, activePlaceName),
                                enabled = !busyLinkingAp,
                                onClick = {
                                    busyLinkingAp = true
                                    scope.launch {
                                        try {
                                            onLinkSameHomeAp(prompt.fingerprint)
                                        } finally {
                                            busyLinkingAp = false
                                        }
                                    }
                                }
                            )
                            PlaceChoiceCard(
                                icon = Lucide.RefreshCw,
                                tone = p.orange,
                                title = stringResource(R.string.place_prompt_same_home_replaced),
                                subtitle = stringResource(R.string.place_prompt_same_home_replaced_sub, activePlaceName),
                                onClick = { step = NewRouterStep.REPLACE_ROUTER }
                            )
                            PlaceChoiceCard(
                                icon = Lucide.Ban,
                                tone = p.sand,
                                title = stringResource(R.string.place_prompt_ignore),
                                subtitle = stringResource(R.string.place_prompt_ignore_sub),
                                onClick = { onIgnoreNetwork(prompt.fingerprint) }
                            )
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.place_prompt_not_now),
                                    fontSize = 13.sp,
                                    color = p.muted
                                )
                            }
                        }
                    }

                    NewRouterStep.ADD_NEW_PLACE -> {
                        PlaceCredentialsForm(
                            showNameField = true,
                            initialName = prompt.suggestedName,
                            initialGatewayIp = prompt.fingerprint.gatewayIp.ifBlank { "192.168.1.1" },
                            initialDriver = prompt.fingerprint.detectedDriver,
                            initialUsername = "admin",
                            primaryActionLabel = stringResource(R.string.place_test_and_save),
                            secondaryActionLabel = stringResource(R.string.place_back),
                            onSecondary = { step = NewRouterStep.CHOICES },
                            onSubmit = { name, ip, driver, user, pass ->
                                onAddNewPlace(
                                    name,
                                    ip,
                                    driver,
                                    prompt.fingerprint.detectedUseHttps,
                                    user,
                                    pass
                                )
                            }
                        )
                    }

                    NewRouterStep.REPLACE_ROUTER -> {
                        PlaceCredentialsForm(
                            showNameField = false,
                            initialName = activePlaceName,
                            initialGatewayIp = prompt.fingerprint.gatewayIp.ifBlank { "192.168.1.1" },
                            initialDriver = prompt.fingerprint.detectedDriver,
                            initialUsername = currentUsername.ifBlank { "admin" },
                            primaryActionLabel = stringResource(R.string.place_test_and_save),
                            secondaryActionLabel = stringResource(R.string.place_back),
                            onSecondary = { step = NewRouterStep.CHOICES },
                            onSubmit = { _, ip, driver, user, pass ->
                                onReplaceActiveRouter(
                                    prompt.fingerprint,
                                    ip,
                                    driver,
                                    prompt.fingerprint.detectedUseHttps,
                                    user,
                                    pass
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordChangedSheet(
    prompt: PlacePromptState.PasswordChanged,
    currentUsername: String,
    onUpdatePassword: suspend (username: String, password: String) -> DriverActionResult,
    onDismiss: () -> Unit
) {
    val p = calm()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var username by remember(prompt.profile.id) { mutableStateOf(currentUsername.ifBlank { "admin" }) }
    var password by remember(prompt.profile.id) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalmIconBox(
                    icon = Lucide.KeyRound,
                    tone = p.orange,
                    size = 44.dp,
                    corner = 14.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.place_prompt_pass_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.place_prompt_pass_sub, prompt.profile.name),
                        fontSize = 12.sp,
                        color = p.muted
                    )
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it; errorMessage = null },
                label = { Text(stringResource(R.string.place_field_username)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it; errorMessage = null },
                label = { Text(stringResource(R.string.place_field_password)) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Lucide.EyeOff else Lucide.Eye,
                            contentDescription = null,
                            tint = p.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            errorMessage?.let { err ->
                Text(
                    text = err,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.danger.text
                )
            }

            Button(
                onClick = {
                    if (password.isBlank() || isTesting) return@Button
                    isTesting = true
                    errorMessage = null
                    scope.launch {
                        try {
                            val res = onUpdatePassword(username, password)
                            if (!res.success) {
                                errorMessage = res.message.ifBlank { "Login failed" }
                            }
                        } finally {
                            isTesting = false
                        }
                    }
                },
                enabled = !isTesting && password.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                )
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.place_testing_login), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text(stringResource(R.string.place_prompt_pass_update), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.place_prompt_dismiss), fontSize = 13.sp, color = p.muted)
            }
        }
    }
}

@Composable
private fun PlaceCredentialsForm(
    showNameField: Boolean,
    initialName: String,
    initialGatewayIp: String,
    initialDriver: RouterDriverType,
    initialUsername: String,
    primaryActionLabel: String,
    secondaryActionLabel: String,
    onSecondary: () -> Unit,
    onSubmit: suspend (
        name: String,
        gatewayIp: String,
        driverType: RouterDriverType,
        username: String,
        password: String
    ) -> DriverActionResult
) {
    val p = calm()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    var gatewayIp by remember { mutableStateOf(initialGatewayIp) }
    var selectedDriver by remember { mutableStateOf(initialDriver) }
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showNameField) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMessage = null },
                label = { Text(stringResource(R.string.place_field_name)) },
                placeholder = { Text(stringResource(R.string.place_field_name_hint), fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        OutlinedTextField(
            value = gatewayIp,
            onValueChange = { gatewayIp = it; errorMessage = null },
            label = { Text(stringResource(R.string.place_field_gateway)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth()
        )

        // Driver brand quick selector row
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.place_field_driver),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = p.muted
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RouterDriverType.entries.forEach { drv ->
                    val selected = drv == selectedDriver
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) p.sageSoft else p.cardSoft)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) p.sageDeep else p.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedDriver = drv }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = shortDriverLabel(drv),
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) p.sageText else p.text,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = username,
            onValueChange = { username = it; errorMessage = null },
            label = { Text(stringResource(R.string.place_field_username)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMessage = null },
            label = { Text(stringResource(R.string.place_field_password)) },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Lucide.EyeOff else Lucide.Eye,
                        contentDescription = null,
                        tint = p.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        errorMessage?.let { err ->
            Text(
                text = err,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = p.danger.text
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSecondary,
                enabled = !isTesting,
                modifier = Modifier
                    .weight(0.38f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(secondaryActionLabel, fontSize = 13.sp, color = p.text, maxLines = 1)
            }
            Button(
                onClick = {
                    if (isTesting) return@Button
                    isTesting = true
                    errorMessage = null
                    scope.launch {
                        try {
                            val res = onSubmit(name, gatewayIp, selectedDriver, username, password)
                            if (!res.success) {
                                errorMessage = res.message.ifBlank { "Could not sign in to router" }
                            }
                        } finally {
                            isTesting = false
                        }
                    }
                },
                enabled = !isTesting && gatewayIp.isNotBlank() && (!showNameField || name.isNotBlank()),
                modifier = Modifier
                    .weight(0.62f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                )
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.place_testing_login),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = primaryActionLabel,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaceChoiceCard(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val p = calm()
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.cardSoft)
            .border(1.dp, p.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CalmIconBox(icon = icon, tone = tone, size = 38.dp, corner = 12.dp, iconSize = 18.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = p.muted,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun AwayModeChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .clip(shape)
            .background(if (selected) p.sageSoft else p.cardSoft)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) p.sageDeep else p.border,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) p.sageText else p.text,
            lineHeight = 16.sp
        )
    }
}

private fun shortDriverLabel(driver: RouterDriverType): String = when (driver) {
    RouterDriverType.AUTO -> "Auto"
    RouterDriverType.WE_HUAWEI -> "WE / Huawei"
    RouterDriverType.WE_ZTE -> "WE / ZTE"
    RouterDriverType.TP_LINK -> "TP-Link"
    RouterDriverType.OPENWRT -> "OpenWrt"
    RouterDriverType.MIKROTIK -> "MikroTik"
    RouterDriverType.GENERIC -> "Generic"
}
