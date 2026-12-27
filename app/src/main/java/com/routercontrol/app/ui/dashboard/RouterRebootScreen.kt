/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.ui.components.BentoGlassCard
import com.routercontrol.app.ui.theme.AuraAmberWarn
import com.routercontrol.app.ui.theme.AuraCoralDanger
import com.routercontrol.app.ui.theme.AuraEmeraldSafe
import com.routercontrol.app.ui.theme.BrandCyanGlow
import java.util.Locale

/**
 * Full-screen live Router Reboot & Reconnect tracker.
 * Automatically shown whenever a router restart is initiated so the user gets
 * a clear timer, progress bar, step indicator, and automatic return once connected.
 */
@Composable
fun RouterRebootScreen(
    status: NetworkStatusSummary,
    onRetryCheck: () -> Unit,
    onDismiss: () -> Unit
) {
    val isArabic = Locale.getDefault().language.startsWith("ar")
    val phase = status.rebootPhase
    val elapsed = status.rebootElapsedSeconds
    val expected = status.rebootExpectedSeconds.coerceAtLeast(1)
    val remaining = (expected - elapsed).coerceAtLeast(0)

    val animatedProgress by animateFloatAsState(
        targetValue = status.rebootProgress,
        animationSpec = tween(durationMillis = 600),
        label = "reboot_progress"
    )

    val accentColor = when (phase) {
        NetworkStatusSummary.REBOOT_PHASE_RECONNECTED -> AuraEmeraldSafe
        NetworkStatusSummary.REBOOT_PHASE_TIMEOUT -> AuraCoralDanger
        else -> AuraAmberWarn
    }

    val titleText = when (phase) {
        NetworkStatusSummary.REBOOT_PHASE_SENDING ->
            if (isArabic) "جاري إرسال أمر إعادة التشغيل..." else "Sending restart command..."
        NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN ->
            if (isArabic) "جاري فصل الراوتر..." else "Router is shutting down..."
        NetworkStatusSummary.REBOOT_PHASE_REBOOTING ->
            if (isArabic) "جاري إعادة تشغيل الراوتر..." else "Router is restarting..."
        NetworkStatusSummary.REBOOT_PHASE_RECONNECTED ->
            if (isArabic) "الراوتر عاد للاتصال بنجاح!" else "Router is back online!"
        NetworkStatusSummary.REBOOT_PHASE_TIMEOUT ->
            if (isArabic) "الراوتر أخذ وقت أطول من المعتاد" else "Taking longer than expected"
        else ->
            if (isArabic) "جاري إعادة تشغيل الراوتر..." else "Restarting router..."
    }

    val subtitleText = when (phase) {
        NetworkStatusSummary.REBOOT_PHASE_SENDING ->
            if (isArabic) "ثواني قليلة وهيبدأ الراوتر يعيد تشغيل نفسه" else "Waiting for the router to accept the restart command"
        NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN ->
            if (isArabic) "هيفصل الواي فاي لحظياً ثم يرجع يشتغل لوحده" else "Wi-Fi will drop briefly before coming back online"
        NetworkStatusSummary.REBOOT_PHASE_REBOOTING ->
            if (isArabic) "متابعة الاتصال تلقائياً — خلي الصفحة مفتوحة أو كمل في الخلفية" else "Automatically checking until your router reconnects"
        NetworkStatusSummary.REBOOT_PHASE_RECONNECTED ->
            if (isArabic) "رجع للعمل خلال ${formatMmSs(elapsed)} — جاري تحديث بيانات الأجهزة" else "Reconnected in ${formatMmSs(elapsed)} — refreshing devices"
        NetworkStatusSummary.REBOOT_PHASE_TIMEOUT ->
            if (isArabic) "تأكد إن موبايلك متصل بواي فاي الراوتر أو اضغط إعادة الفحص" else "Make sure your phone reconnected to Wi-Fi, then tap Retry"
        else -> ""
    }

    val step1Done = phase != NetworkStatusSummary.REBOOT_PHASE_SENDING
    val step2Done = phase == NetworkStatusSummary.REBOOT_PHASE_RECONNECTED
    val step3Done = phase == NetworkStatusSummary.REBOOT_PHASE_RECONNECTED

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Router,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = status.gatewayIp,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Center Timer Ring + Status
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(190.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        strokeWidth = 10.dp,
                        strokeCap = StrokeCap.Round
                    )
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = accentColor,
                        strokeWidth = 10.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = when (phase) {
                                NetworkStatusSummary.REBOOT_PHASE_RECONNECTED -> Icons.Rounded.CheckCircle
                                NetworkStatusSummary.REBOOT_PHASE_TIMEOUT -> Icons.Rounded.Warning
                                else -> Icons.Rounded.RestartAlt
                            },
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = formatMmSs(elapsed),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (phase == NetworkStatusSummary.REBOOT_PHASE_RECONNECTED) {
                                if (isArabic) "متصل ✓" else "Connected ✓"
                            } else if (phase == NetworkStatusSummary.REBOOT_PHASE_TIMEOUT) {
                                if (isArabic) "انتهت المهلة" else "Timed out"
                            } else if (remaining > 0) {
                                if (isArabic) "متبقي ~${remaining} ث" else "~${remaining}s left"
                            } else {
                                if (isArabic) "لحظات..." else "Almost ready..."
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = accentColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                )

                Spacer(modifier = Modifier.height(20.dp))
                BentoGlassCard(accentGlow = accentColor) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        RebootStepRow(
                            label = if (isArabic) "1. إرسال أمر إعادة التشغيل" else "1. Sending restart command",
                            done = step1Done,
                            active = phase == NetworkStatusSummary.REBOOT_PHASE_SENDING,
                            color = accentColor
                        )
                        RebootStepRow(
                            label = if (isArabic) "2. إعادة تشغيل الراوتر والواي فاي" else "2. Restarting router & Wi-Fi",
                            done = step2Done,
                            active = phase == NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN ||
                                phase == NetworkStatusSummary.REBOOT_PHASE_REBOOTING,
                            color = accentColor
                        )
                        RebootStepRow(
                            label = if (isArabic) "3. عودة الاتصال بالشبكة" else "3. Back online & connected",
                            done = step3Done,
                            active = false,
                            color = AuraEmeraldSafe
                        )
                    }
                }
            }

            // Bottom Actions
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (phase) {
                    NetworkStatusSummary.REBOOT_PHASE_RECONNECTED -> {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AuraEmeraldSafe)
                        ) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color(0xFF002117))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isArabic) "العودة للرئيسية" else "Back to Home",
                                color = Color(0xFF002117),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    NetworkStatusSummary.REBOOT_PHASE_TIMEOUT -> {
                        Button(
                            onClick = onRetryCheck,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandCyanGlow)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isArabic) "إعادة فحص الاتصال" else "Check Connection Again")
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(if (isArabic) "إغلاق والعودة للرئيسية" else "Close & Go Home")
                        }
                    }
                    else -> {
                        Text(
                            text = if (isArabic) {
                                "طبيعي الإنترنت يفصل لمدة دقيقة تقريباً أثناء إعادة التشغيل"
                            } else {
                                "It is normal for Wi-Fi to disconnect for about a minute"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        TextButton(onClick = onDismiss) {
                            Text(
                                if (isArabic) "إخفاء والمتابعة في الخلفية"
                                else "Hide & continue in background"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RebootStepRow(
    label: String,
    done: Boolean,
    active: Boolean,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when {
            done -> Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = AuraEmeraldSafe,
                modifier = Modifier.size(20.dp)
            )
            active -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = color,
                strokeWidth = 2.5.dp
            )
            else -> Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (active || done) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                done -> AuraEmeraldSafe
                active -> MaterialTheme.colorScheme.onBackground
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            }
        )
    }
}

private fun formatMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(Locale.US, mins, secs)
}
