/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.more

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import com.routercontrol.app.ui.components.CalmSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.TriangleAlert
import com.routercontrol.app.R
import com.routercontrol.app.data.isp.WeIspQuotaClient
import com.routercontrol.app.domain.model.IspAuthUiState
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeIspAccountSheet(
    quota: QuotaState,
    authState: IspAuthUiState,
    initialLandline: String,
    hasSavedPassword: Boolean,
    onConnect: (landline: String, password: String, rememberPassword: Boolean) -> Unit,
    onSubmitCaptcha: (code: String) -> Unit,
    onRefreshCaptcha: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val isArabic = locale.language.startsWith("ar")

    var landlineInput by remember(initialLandline, authState.pendingLandline) {
        mutableStateOf(
            authState.pendingLandline.ifBlank { initialLandline }
        )
    }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var rememberCredentials by remember(hasSavedPassword) { mutableStateOf(true) }
    var captchaInput by remember(authState.captchaToken) { mutableStateOf("") }

    val captchaBitmap = remember(authState.captchaImageBase64) {
        val raw = authState.captchaImageBase64
        if (raw.isNullOrBlank()) {
            null
        } else {
            runCatching {
                val bytes = Base64.decode(raw, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    // Clear input whenever a brand-new CAPTCHA image arrives
    LaunchedEffect(authState.captchaToken) {
        captchaInput = ""
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!authState.isLoading) onDismiss()
        },
        sheetState = sheetState,
        containerColor = p.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    CalmIconBox(
                        icon = if (authState.awaitingCaptcha) Lucide.KeyRound else Lucide.Globe,
                        tone = p.purple,
                        size = 42.dp,
                        corner = 14.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(
                                if (authState.awaitingCaptcha) R.string.quota_we_captcha_title
                                else R.string.quota_we_sheet_title
                            ),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.quota_we_sheet_subtitle),
                            fontSize = 11.5.sp,
                            color = p.muted
                        )
                    }
                }
                if (quota.ispConnected) {
                    CalmPill(
                        text = stringResource(R.string.quota_we_connected_pill),
                        tone = p.purple
                    )
                }
            }

            // Direct-to-ISP Privacy Reassurance Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.green.soft)
                    .border(1.dp, p.green.border, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Lucide.ShieldCheck,
                    contentDescription = null,
                    tint = p.green.text,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.quota_we_privacy_note),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = p.green.text
                )
            }

            // Error Banner (if any)
            val errMsg = if (isArabic) authState.errorMessageAr else authState.errorMessageEn
            if (!errMsg.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.danger.soft)
                        .border(1.dp, p.danger.border, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Lucide.TriangleAlert,
                        contentDescription = null,
                        tint = p.danger.text,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = errMsg,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.danger.text
                    )
                }
            }

            if (authState.awaitingCaptcha) {
                // Step 2: Human-Entered CAPTCHA Verification
                if (authState.pendingLandline.isNotBlank()) {
                    CalmPill(
                        text = WeIspQuotaClient.maskLandline(authState.pendingLandline),
                        tone = p.blue
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (captchaBitmap != null) {
                        Image(
                            bitmap = captchaBitmap,
                            contentDescription = stringResource(R.string.quota_we_captcha_title),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(74.dp)
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = p.sageDeep
                        )
                    }
                }

                OutlinedTextField(
                    value = captchaInput,
                    onValueChange = { captchaInput = it.filter { ch -> !ch.isWhitespace() }.take(12) },
                    label = { Text(stringResource(R.string.quota_we_captcha_code_label)) },
                    supportingText = { Text(stringResource(R.string.quota_we_captcha_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    singleLine = true,
                    enabled = !authState.isLoading,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalmSoftButton(
                        text = stringResource(R.string.quota_we_captcha_refresh),
                        tone = p.blue,
                        icon = Lucide.RefreshCw,
                        enabled = !authState.isLoading,
                        onClick = onRefreshCaptcha,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSubmitCaptcha(captchaInput) },
                        enabled = !authState.isLoading && captchaInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1.25f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.sageDeep,
                            contentColor = Color.White
                        )
                    ) {
                        if (authState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.quota_we_verify_sync),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                // Step 1: WE Landline + my.te.eg Password
                OutlinedTextField(
                    value = landlineInput,
                    onValueChange = { landlineInput = it.take(18) },
                    label = { Text(stringResource(R.string.quota_we_landline_label)) },
                    supportingText = { Text(stringResource(R.string.quota_we_landline_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    enabled = !authState.isLoading,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text(stringResource(R.string.quota_we_password_label)) },
                    supportingText = if (hasSavedPassword) {
                        { Text(stringResource(R.string.quota_we_password_saved_hint)) }
                    } else null,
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
                    singleLine = true,
                    enabled = !authState.isLoading,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.cardSoft)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = stringResource(R.string.quota_we_remember_title),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.quota_we_remember_sub),
                            fontSize = 11.sp,
                            color = p.muted
                        )
                    }
                    CalmSwitch(
                        checked = rememberCredentials,
                        onCheckedChange = { rememberCredentials = it },
                        enabled = !authState.isLoading
                    )
                }

                Button(
                    onClick = { onConnect(landlineInput, passwordInput, rememberCredentials) },
                    enabled = !authState.isLoading &&
                        landlineInput.isNotBlank() &&
                        (passwordInput.isNotBlank() || hasSavedPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.sageDeep,
                        contentColor = Color.White
                    )
                ) {
                    if (authState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.quota_we_connect_btn),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (quota.ispConnected) {
                    CalmSoftButton(
                        text = stringResource(R.string.quota_we_disconnect_btn),
                        tone = p.danger,
                        icon = Lucide.Trash2,
                        enabled = !authState.isLoading,
                        onClick = {
                            onDisconnect()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
