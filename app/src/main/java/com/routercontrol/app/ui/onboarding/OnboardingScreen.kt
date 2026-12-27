/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.onboarding

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.routercontrol.app.R
import com.routercontrol.app.core.security.PasskeyCredentialHelper
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.domain.model.RemoteAccessMode
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.components.BentoIconBadge
import com.routercontrol.app.ui.components.CompactButtonPadding
import com.routercontrol.app.ui.components.SignalBadgePill
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.AuraVioletGaming
import com.routercontrol.app.ui.theme.BrandCyanGlow
import com.routercontrol.app.ui.theme.BrandElectricBlue
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 4-Step First-Launch Onboarding Experience:
 *  1. Language (Arabic RTL / English LTR)
 *  2. Appearance (OLED Dark / Light / System)
 *  3. All Features Overview (Single 2027 Bento Screen)
 *  4. Auto-Detect Router IP + Username/Password (with Google & Samsung Pass support)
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
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var step by remember { mutableIntStateOf(0) } // 0=Lang, 1=Theme, 2=Features, 3=Router Login
    var gatewayIp by remember(initialGatewayIp) { mutableStateOf(initialGatewayIp) }
    var driverType by remember { mutableStateOf(RouterDriverType.AUTO) }
    var username by remember { mutableStateOf("admin") }
    var password by remember { mutableStateOf("") }
    var saveToSystemPass by remember { mutableStateOf(true) }
    var isConnecting by remember { mutableStateOf(false) }

    LaunchedEffect(step) {
        if (step == 3) {
            gatewayIp = onAutoDetectIp()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Brand + Progress Indicator
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_brand_logo),
                        contentDescription = "Router Control",
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                SignalBadgePill("${step + 1} / 4", BrandCyanGlow)
            }
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { (step + 1) / 4f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = BrandElectricBlue
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Main Step Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step) {
                // STEP 1: LANGUAGE
                0 -> {
                    Text(
                        text = "Choose Your Language\nاختر لغة التطبيق",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Switch anytime later from Settings • يمكنك التغيير لاحقاً من الإعدادات",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    BentoGlassCard(
                        accentGlow = if (!isArabic) BrandElectricBlue else null,
                        onClick = {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BentoIconBadge(icon = Icons.Rounded.Language, tint = BrandCyanGlow)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("English (LTR)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Full English interface & recommendations",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!isArabic) SignalBadgePill("Selected", AuraEmeraldSafe)
                        }
                    }

                    BentoGlassCard(
                        accentGlow = if (isArabic) BrandElectricBlue else null,
                        onClick = {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BentoIconBadge(icon = Icons.Rounded.Language, tint = AuraEmeraldSafe)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("العربية (RTL)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "واجهة عربية كاملة وتوصيات باللغة العربية",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isArabic) SignalBadgePill("مختار", AuraEmeraldSafe)
                        }
                    }
                }

                // STEP 2: DARK / LIGHT THEME
                1 -> {
                    Text(
                        text = if (isArabic) "اختر مظهر التطبيق" else "Choose Your Theme",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (isArabic) {
                            "استمتع بتصميم 2027 في الوضع الداكن المريح للعين أو الوضع الفاتح النقي."
                        } else {
                            "Experience 2027 Bento UI in True OLED Dark, Warm Porcelain Light, or System Auto."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    ThemeOptionCard(
                        icon = Icons.Rounded.DarkMode,
                        title = stringResource(R.string.theme_dark),
                        subtitle = if (isArabic) "أسود عميق موفّر للبطارية بلمسة زجاجية مضيئة" else "True OLED Obsidian dark surfaces with glowing accents",
                        selected = currentThemeMode == AppThemeMode.DARK,
                        accent = BrandCyanGlow,
                        onClick = { onSelectTheme(AppThemeMode.DARK) }
                    )
                    ThemeOptionCard(
                        icon = Icons.Rounded.LightMode,
                        title = stringResource(R.string.theme_light),
                        subtitle = if (isArabic) "واجهة فاتحة نقية وعالية الوضوح" else "Crisp Warm Porcelain light surfaces with soft depth",
                        selected = currentThemeMode == AppThemeMode.LIGHT,
                        accent = BrandElectricBlue,
                        onClick = { onSelectTheme(AppThemeMode.LIGHT) }
                    )
                    ThemeOptionCard(
                        icon = Icons.Rounded.SettingsBrightness,
                        title = stringResource(R.string.theme_system),
                        subtitle = if (isArabic) "يتبع تلقائياً مظهر هاتفك" else "Automatically follows your Android system theme",
                        selected = currentThemeMode == AppThemeMode.SYSTEM,
                        accent = AuraEmeraldSafe,
                        onClick = { onSelectTheme(AppThemeMode.SYSTEM) }
                    )
                }

                // STEP 3: ALL FEATURES ON ONE SCREEN
                2 -> {
                    Text(
                        text = if (isArabic) "كل مميزات Router Control في مكان واحد" else "Everything Router Control Can Do",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (isArabic) {
                            "معالجة محلية 100% أوفلاين على هاتفك بدون سيرفرات خارجية."
                        } else {
                            "100% offline processing on your phone — zero cloud, zero tracking."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FeatureRowCard(
                        icon = Icons.Rounded.Devices,
                        color = BrandCyanGlow,
                        title = if (isArabic) "فصل الأجهزة وتنبيه الغرباء" else "Device Control & Intruder Alerts",
                        desc = if (isArabic) "افصل أي جهاز بضغطة، واستلم إشعاراً فورياً عند اتصال جهاز جديد أو سحب سرعة غير طبيعية." else "Disconnect devices in one tap and get instant alerts for new unknown devices or speed spikes."
                    )
                    FeatureRowCard(
                        icon = Icons.Rounded.Radar,
                        color = AuraEmeraldSafe,
                        title = if (isArabic) "نقاط الوصول (Multi-AP) ورادار أفضل مكان" else "Multi-AP Control & Placement Radar",
                        desc = if (isArabic) "اكتشاف تلقائي لكل الـ Access Points، بيانات دخول مستقلة مشفّرة، وتوصيات لأفضل مكان." else "Auto-discover Access Points with separate encrypted logins and a live dBm Sweet-Spot Placement Radar."
                    )
                    FeatureRowCard(
                        icon = Icons.Rounded.SportsEsports,
                        color = AuraVioletGaming,
                        title = if (isArabic) "الأوضاع الذكية الأربعة" else "4 Smart Network Modes",
                        desc = if (isArabic) "Game Mode (كشف الكونسول تلقائياً لأقل Ping)، Streaming، Downloading، و Browsing." else "Game Mode (auto console detect), Streaming 4K, Downloading (auto-exit), and balanced Browsing."
                    )
                    FeatureRowCard(
                        icon = Icons.Rounded.Shield,
                        color = AuraEmeraldSafe,
                        title = if (isArabic) "حجب محتوى البالغين بضغطة واحدة" else "1-Tap Adult Content Blocker",
                        desc = if (isArabic) "تفعيل درع العائلة (AdGuard / Cloudflare Family DNS + SafeSearch) لكل أجهزة البيت." else "Protect all devices via Family DNS (AdGuard / Cloudflare Family + SafeSearch) in one tap."
                    )
                    FeatureRowCard(
                        icon = Icons.Rounded.QrCode2,
                        color = BrandElectricBlue,
                        title = if (isArabic) "شبكة ضيوف مؤقتة بـ QR + جدولة + ريستارت" else "Timed Guest Wi-Fi QR, Schedules & Reboot",
                        desc = if (isArabic) "واي فاي للضيوف بتايمر إغلاق تلقائي و QR Code، وجدول إطفاء الواي فاي وريستارت الراوتر." else "Auto-off Guest Wi-Fi with scannable QR, Wi-Fi sleep schedules, and one-tap router reboot."
                    )
                    FeatureRowCard(
                        icon = Icons.Rounded.Security,
                        color = AuraAmberWarn,
                        title = if (isArabic) "فحص أمان الراوتر والتوصيات + متتبع الباقة" else "Security Auditor, Channels & Quota Tracker",
                        desc = if (isArabic) "تقييم صحة الراوتر 0-100، فحص WPS والبورتات وقنوات الواي فاي وخط VDSL ومتابعة الباقة الشهرية." else "0–100 Health Score, WPS/port/channel/VDSL diagnostics, and monthly broadband quota tracking."
                    )
                    FeatureRowCard(
                        icon = Icons.Rounded.SmartToy,
                        color = BrandCyanGlow,
                        title = if (isArabic) "Smart Home (Alexa و Google Home) + التحكم عن بُعد" else "Smart Home (Alexa & Google Home) + Remote",
                        desc = if (isArabic) "أوامر صوتية أوفلاين للراوتر وكل AP، وخيار تحكم آمن من العمل عبر VPN أو HTTPS." else "Offline voice control for router & APs, plus opt-in secure remote access from work."
                    )
                    FeatureRowCard(
                        icon = Icons.Rounded.Speed,
                        color = AuraEmeraldSafe,
                        title = if (isArabic) "اختبار سرعة عند الطلب + تحديث حي من GitHub" else "On-Demand Speed Test & GitHub Live Updates",
                        desc = if (isArabic) "قياس السرعة والـ Ping وقتما تريد بدون استهلاك في الخلفية، وتحديث التطبيق مباشرة من GitHub." else "Zero background speed drain — test on demand, and upgrade the APK directly from GitHub Releases."
                    )
                }

                // STEP 4: AUTO-DETECT ROUTER IP + LOGIN
                3 -> {
                    Text(
                        text = if (isArabic) "ربط الراوتر تلقائياً" else "Connect Your Router",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (isArabic) {
                            "تم اكتشاف عنوان الراوتر تلقائياً. أدخل اسم المستخدم وكلمة المرور (تُحفظ مشفّرة بالكامل مع دعم Google / Samsung Pass)."
                        } else {
                            "Your Gateway IP is auto-detected. Enter router credentials (encrypted locally with Android Keystore + Google / Samsung Pass)."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    BentoGlassCard(accentGlow = BrandElectricBlue) {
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
                            OutlinedButton(
                                onClick = { scope.launch { gatewayIp = onAutoDetectIp() } },
                                contentPadding = CompactButtonPadding
                            ) {
                                Icon(Icons.Rounded.Router, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isArabic) "اكتشاف" else "Detect", maxLines = 1)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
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
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.autofill_passkey))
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
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(if (isArabic) "السابق" else "Back")
                }
            }
            if (step == 3) {
                TextButton(onClick = onSkipRouterSetup) {
                    Text(if (isArabic) "تخطي الآن" else "Skip")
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
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandElectricBlue)
            ) {
                Text(
                    text = when {
                        step < 3 -> if (isArabic) "التالي" else "Next"
                        isConnecting -> if (isArabic) "جاري الربط..." else "Connecting..."
                        else -> if (isArabic) "اتصال وابدأ" else "Connect & Start"
                    }
                )
            }
        }
    }
}

@Composable
private fun ThemeOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    BentoGlassCard(
        accentGlow = if (selected) accent else null,
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BentoIconBadge(icon = icon, tint = accent, containerSize = 42.dp, iconSize = 20.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) SignalBadgePill("✓", AuraEmeraldSafe)
        }
    }
}

@Composable
private fun FeatureRowCard(
    icon: ImageVector,
    color: Color,
    title: String,
    desc: String
) {
    BentoGlassCard(accentGlow = color) {
        Row(verticalAlignment = Alignment.Top) {
            BentoIconBadge(icon = icon, tint = color, containerSize = 40.dp, iconSize = 20.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
