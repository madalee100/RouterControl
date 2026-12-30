/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.onboarding

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.routercontrol.app.ui.components.CalmSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.Radar
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.SunMoon
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.ui.components.Bento3DVisualStage
import com.routercontrol.app.ui.components.CalmAmbientAuraBackdrop
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmSwitchColors
import com.routercontrol.app.ui.theme.CalmTone
import kotlinx.coroutines.launch

/**
 * 4-Step First-Launch Onboarding Experience in Calm Home style:
 *  1. Language (Arabic RTL / English LTR)
 *  2. Appearance (Dark Mode / Light / System)
 *  3. Features Overview
 *  4. Auto-Detect Router IP + Login (with Google & Samsung Pass support)
 */
@Composable
fun OnboardingScreen(
    currentThemeMode: AppThemeMode,
    initialGatewayIp: String,
    onSelectTheme: (AppThemeMode) -> Unit,
    onAutoDetectIp: suspend () -> String,
    onSaveRouterAndFinish: suspend (String, RouterDriverType, String, String) -> Unit,
    onSkipRouterSetup: () -> Unit
) {
    val p = calm()
    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language.startsWith("ar")
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var step by remember { mutableIntStateOf(0) }
    var gatewayIp by remember(initialGatewayIp) { mutableStateOf(initialGatewayIp) }
    var driverType by remember { mutableStateOf(RouterDriverType.AUTO) }
    var username by remember { mutableStateOf("admin") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var saveToSystemPass by remember { mutableStateOf(false) }
    var isConnecting by remember { mutableStateOf(false) }

    LaunchedEffect(step) {
        if (step == 3) {
            gatewayIp = onAutoDetectIp()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg)
    ) {
        CalmAmbientAuraBackdrop()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
        // Top Brand + Animated Progress Bar
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_brand_logo),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                }
                CalmPill(
                    text = stringResource(R.string.onboarding_step_badge, step + 1, 4),
                    tone = p.green
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            CalmProgressBar(progress = (step + 1) / 4f, height = 7.dp)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Animated Step Content
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState > initialState
                val dir = if (isRtl) -1 else 1
                val shift = if (forward) dir else -dir
                (slideInHorizontally(tween(260)) { it / 3 * shift } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(200)) { -it / 5 * shift } + fadeOut(tween(150)))
            },
            modifier = Modifier.weight(1f),
            label = "onboardingStep"
        ) { currentStep ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (currentStep) {
                    // STEP 1: LANGUAGE + Flagship 3D Router Welcome Stage
                    0 -> {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Bento3DVisualStage(
                                drawableRes = R.drawable.img_hero_router_3d,
                                contentDescription = stringResource(R.string.app_name),
                                glowColor = Color(0xFF34F5A5),
                                stageWidth = 132.dp,
                                stageHeight = 114.dp,
                                imageWidth = 112.dp,
                                imageHeight = 94.dp
                            )
                        }
                        Text(
                            text = stringResource(R.string.onboarding_lang_title),
                            fontSize = 23.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.onboarding_lang_sub),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = p.muted
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        SelectionCard(
                            icon = Lucide.Languages,
                            tone = p.blue,
                            title = stringResource(R.string.onboarding_lang_en_title),
                            subtitle = stringResource(R.string.onboarding_lang_en_sub),
                            selected = !isArabic,
                            onClick = {
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
                            }
                        )
                        SelectionCard(
                            icon = Lucide.Globe,
                            tone = p.green,
                            title = stringResource(R.string.onboarding_lang_ar_title),
                            subtitle = stringResource(R.string.onboarding_lang_ar_sub),
                            selected = isArabic,
                            onClick = {
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
                            }
                        )
                    }

                    // STEP 2: APPEARANCE (Dark Mode / Light / System)
                    1 -> {
                        Text(
                            text = stringResource(R.string.onboarding_theme_title),
                            fontSize = 23.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.onboarding_theme_sub),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = p.muted
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        SelectionCard(
                            icon = Lucide.Moon,
                            tone = p.purple,
                            title = stringResource(R.string.theme_dark),
                            subtitle = stringResource(R.string.onboarding_theme_dark_sub),
                            selected = currentThemeMode == AppThemeMode.DARK,
                            onClick = { onSelectTheme(AppThemeMode.DARK) }
                        )
                        SelectionCard(
                            icon = Lucide.Sun,
                            tone = p.orange,
                            title = stringResource(R.string.theme_light),
                            subtitle = stringResource(R.string.onboarding_theme_light_sub),
                            selected = currentThemeMode == AppThemeMode.LIGHT,
                            onClick = { onSelectTheme(AppThemeMode.LIGHT) }
                        )
                        SelectionCard(
                            icon = Lucide.SunMoon,
                            tone = p.green,
                            title = stringResource(R.string.theme_system),
                            subtitle = stringResource(R.string.onboarding_theme_system_sub),
                            selected = currentThemeMode == AppThemeMode.SYSTEM,
                            onClick = { onSelectTheme(AppThemeMode.SYSTEM) }
                        )
                    }

                    // STEP 3: FEATURES OVERVIEW
                    2 -> {
                        Text(
                            text = stringResource(R.string.onboarding_features_title),
                            fontSize = 22.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.onboarding_features_sub),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = p.muted
                        )

                        FeatureRowCard(
                            icon = Lucide.MonitorSmartphone,
                            tone = p.blue,
                            title = stringResource(R.string.onboarding_feat_devices_title),
                            desc = stringResource(R.string.onboarding_feat_devices_desc)
                        )
                        FeatureRowCard(
                            icon = Lucide.Radar,
                            tone = p.green,
                            title = stringResource(R.string.onboarding_feat_ap_title),
                            desc = stringResource(R.string.onboarding_feat_ap_desc)
                        )
                        FeatureRowCard(
                            icon = Lucide.Gamepad2,
                            tone = p.orange,
                            title = stringResource(R.string.onboarding_feat_modes_title),
                            desc = stringResource(R.string.onboarding_feat_modes_desc)
                        )
                        FeatureRowCard(
                            icon = Lucide.Shield,
                            tone = p.green,
                            title = stringResource(R.string.onboarding_feat_shield_title),
                            desc = stringResource(R.string.onboarding_feat_shield_desc)
                        )
                        FeatureRowCard(
                            icon = Lucide.Wifi,
                            tone = p.blue,
                            title = stringResource(R.string.onboarding_feat_guest_title),
                            desc = stringResource(R.string.onboarding_feat_guest_desc)
                        )
                        FeatureRowCard(
                            icon = Lucide.ShieldCheck,
                            tone = p.sand,
                            title = stringResource(R.string.onboarding_feat_audit_title),
                            desc = stringResource(R.string.onboarding_feat_audit_desc)
                        )
                        FeatureRowCard(
                            icon = Lucide.Bot,
                            tone = p.purple,
                            title = stringResource(R.string.onboarding_feat_smart_title),
                            desc = stringResource(R.string.onboarding_feat_smart_desc)
                        )
                        FeatureRowCard(
                            icon = Lucide.Gauge,
                            tone = p.green,
                            title = stringResource(R.string.onboarding_feat_speed_title),
                            desc = stringResource(R.string.onboarding_feat_speed_desc)
                        )
                    }

                    // STEP 4: AUTO-DETECT ROUTER IP + LOGIN
                    3 -> {
                        Text(
                            text = stringResource(R.string.onboarding_router_title),
                            fontSize = 23.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                        Text(
                            text = stringResource(R.string.onboarding_router_sub),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = p.muted
                        )

                        CalmCard(borderColor = p.green.border) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = gatewayIp,
                                    onValueChange = { gatewayIp = it },
                                    label = { Text(stringResource(R.string.router_ip)) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                CalmSoftButton(
                                    text = stringResource(R.string.onboarding_detect_btn),
                                    tone = p.blue,
                                    icon = Lucide.Router,
                                    onClick = { scope.launch { gatewayIp = onAutoDetectIp() } }
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.router_driver),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RouterDriverType.entries.forEach { d ->
                                    CalmChip(
                                        text = d.name,
                                        selected = driverType == d,
                                        onClick = { driverType = d }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            CalmSoftButton(
                                text = stringResource(R.string.autofill_passkey),
                                tone = p.green,
                                onClick = {
                                    scope.launch {
                                        PasskeyCredentialHelper.requestSavedPassword(context).onSuccess { cred ->
                                            username = cred.username
                                            password = cred.password
                                            if (cred.hostHint.isNotBlank()) gatewayIp = cred.hostHint
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text(stringResource(R.string.username)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(stringResource(R.string.password)) },
                                visualTransformation = if (showPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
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
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))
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
                                CalmSwitch(
                                    checked = saveToSystemPass,
                                    onCheckedChange = { saveToSystemPass = it },
                                    colors = calmSwitchColors()
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom Navigation Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step-- },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.onboarding_back), fontWeight = FontWeight.Bold)
                }
            }
            if (step == 3) {
                TextButton(
                    onClick = onSkipRouterSetup,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.onboarding_skip), color = p.muted)
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(
                enabled = !isConnecting,
                onClick = {
                    if (step < 3) {
                        step++
                    } else {
                        scope.launch {
                            isConnecting = true
                            if (saveToSystemPass && password.isNotBlank()) {
                                PasskeyCredentialHelper.savePasswordToSystemVault(context, username, gatewayIp, password)
                            }
                            onSaveRouterAndFinish(gatewayIp, driverType, username, password)
                            isConnecting = false
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.sageDeep,
                    contentColor = Color.White
                ),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = stringResource(
                        when {
                            step < 3 -> R.string.onboarding_next
                            isConnecting -> R.string.onboarding_connecting
                            else -> R.string.onboarding_connect_start
                        }
                    ),
                    fontWeight = FontWeight.Bold
                )
            }
        }
        }
    }
}

@Composable
private fun SelectionCard(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val p = calm()
    val border by animateColorAsState(
        targetValue = if (selected) p.sageDeep else p.border,
        animationSpec = CalmMotion.colorTween,
        label = "onboardSelectBorder"
    )
    CalmCard(
        onClick = onClick,
        background = if (selected) p.sageSoft else p.card,
        borderColor = border
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalmIconBox(
                icon = icon,
                tone = tone,
                size = 44.dp,
                corner = 14.dp,
                iconSize = 21.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = p.muted
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) p.sageDeep else p.cardSoft)
                    .border(1.5.dp, if (selected) p.sageDeep else p.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = selected,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    Icon(
                        imageVector = Lucide.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureRowCard(
    icon: ImageVector,
    tone: CalmTone,
    title: String,
    desc: String
) {
    val p = calm()
    CalmCard {
        Row(verticalAlignment = Alignment.Top) {
            CalmIconBox(
                icon = icon,
                tone = tone,
                size = 42.dp,
                corner = 14.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = desc,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = p.muted
                )
            }
        }
    }
}
