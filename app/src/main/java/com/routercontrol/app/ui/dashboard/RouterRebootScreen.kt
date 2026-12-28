/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmRadarPulse
import com.routercontrol.app.ui.components.calm
import java.util.Locale

/**
 * Full-screen live Router Reboot & Reconnect tracker in Calm Home style
 * with pulsing ripple waves, spinning status icon, and celebratory reconnect state.
 */
@Composable
fun RouterRebootScreen(
    status: NetworkStatusSummary,
    onRetryCheck: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    val phase = status.rebootPhase
    val elapsed = status.rebootElapsedSeconds
    val expected = status.rebootExpectedSeconds.coerceAtLeast(1)
    val remaining = (expected - elapsed).coerceAtLeast(0)
    val isReconnected = phase == NetworkStatusSummary.REBOOT_PHASE_RECONNECTED
    val isTimeout = phase == NetworkStatusSummary.REBOOT_PHASE_TIMEOUT
    val isInProgress = !isReconnected && !isTimeout

    val animatedProgress by animateFloatAsState(
        targetValue = status.rebootProgress,
        animationSpec = tween(durationMillis = 600),
        label = "reboot_progress"
    )

    val accentTone = when {
        isReconnected -> p.green
        isTimeout -> p.danger
        else -> p.orange
    }
    val accentColor by animateColorAsState(
        targetValue = accentTone.text,
        animationSpec = CalmMotion.colorTween,
        label = "rebootAccent"
    )

    val iconSpin = if (isInProgress) {
        val tr = rememberInfiniteTransition(label = "rebootIconSpin")
        tr.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rebootSpinAngle"
        ).value
    } else {
        0f
    }

    val celebrateScale by animateFloatAsState(
        targetValue = if (isReconnected) 1.08f else 1f,
        animationSpec = CalmMotion.snappySpring,
        label = "rebootCelebrate"
    )

    val titleRes = when (phase) {
        NetworkStatusSummary.REBOOT_PHASE_SENDING -> R.string.reboot_title_sending
        NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN -> R.string.reboot_title_down
        NetworkStatusSummary.REBOOT_PHASE_REBOOTING -> R.string.reboot_title_rebooting
        NetworkStatusSummary.REBOOT_PHASE_RECONNECTED -> R.string.reboot_title_reconnected
        NetworkStatusSummary.REBOOT_PHASE_TIMEOUT -> R.string.reboot_title_timeout
        else -> R.string.reboot_title_rebooting
    }

    val subtitleText = when (phase) {
        NetworkStatusSummary.REBOOT_PHASE_SENDING -> stringResource(R.string.reboot_sub_sending)
        NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN -> stringResource(R.string.reboot_sub_down)
        NetworkStatusSummary.REBOOT_PHASE_REBOOTING -> stringResource(R.string.reboot_sub_rebooting)
        NetworkStatusSummary.REBOOT_PHASE_RECONNECTED -> stringResource(R.string.reboot_sub_reconnected, formatMmSs(elapsed))
        NetworkStatusSummary.REBOOT_PHASE_TIMEOUT -> stringResource(R.string.reboot_sub_timeout)
        else -> ""
    }

    val step1Done = phase != NetworkStatusSummary.REBOOT_PHASE_SENDING
    val step2Done = isReconnected
    val step3Done = isReconnected

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = p.bg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Lucide.Router,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                CalmLtrText(
                    text = status.gatewayIp,
                    style = androidx.compose.ui.text.TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = p.muted
                )
            }

            // Center Timer Ring + Pulsing Waves + Status
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(210.dp)
                        .graphicsLayer {
                            scaleX = celebrateScale
                            scaleY = celebrateScale
                        }
                ) {
                    CalmRadarPulse(
                        signalDbm = if (isReconnected) -55 else -72,
                        color = accentColor,
                        active = isInProgress,
                        modifier = Modifier.fillMaxSize()
                    )
                    CircularProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.size(174.dp),
                        color = accentTone.soft,
                        strokeWidth = 9.dp,
                        strokeCap = StrokeCap.Round
                    )
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.size(174.dp),
                        color = accentColor,
                        strokeWidth = 9.dp,
                        strokeCap = StrokeCap.Round
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = when {
                                isReconnected -> Lucide.CircleCheck
                                isTimeout -> Lucide.TriangleAlert
                                else -> Lucide.RotateCw
                            },
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier
                                .size(32.dp)
                                .graphicsLayer { rotationZ = iconSpin }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        CalmLtrText(
                            text = formatMmSs(elapsed),
                            style = androidx.compose.ui.text.TextStyle(
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = p.text
                        )
                        Text(
                            text = when {
                                isReconnected -> stringResource(R.string.reboot_badge_connected)
                                isTimeout -> stringResource(R.string.reboot_badge_timeout)
                                remaining > 0 -> stringResource(R.string.reboot_badge_remaining, remaining)
                                else -> stringResource(R.string.reboot_badge_almost)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(titleRes),
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitleText,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = p.muted,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))
                CalmProgressBar(
                    progress = animatedProgress,
                    height = 8.dp,
                    startColor = accentColor.copy(alpha = 0.72f),
                    endColor = accentColor
                )

                Spacer(modifier = Modifier.height(18.dp))
                CalmCard(borderColor = accentTone.border) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        RebootStepRow(
                            label = stringResource(R.string.reboot_step_1),
                            done = step1Done,
                            active = phase == NetworkStatusSummary.REBOOT_PHASE_SENDING,
                            activeColor = accentColor,
                            doneColor = p.sageText
                        )
                        RebootStepRow(
                            label = stringResource(R.string.reboot_step_2),
                            done = step2Done,
                            active = phase == NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN ||
                                phase == NetworkStatusSummary.REBOOT_PHASE_REBOOTING,
                            activeColor = accentColor,
                            doneColor = p.sageText
                        )
                        RebootStepRow(
                            label = stringResource(R.string.reboot_step_3),
                            done = step3Done,
                            active = false,
                            activeColor = accentColor,
                            doneColor = p.sageText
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
                when {
                    isReconnected -> {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.sageDeep,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Lucide.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.reboot_back_home),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    isTimeout -> {
                        Button(
                            onClick = onRetryCheck,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.sageDeep,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.reboot_retry_check), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(stringResource(R.string.reboot_close_home))
                        }
                    }
                    else -> {
                        Text(
                            text = stringResource(R.string.reboot_footer_hint),
                            fontSize = 12.sp,
                            color = p.muted,
                            textAlign = TextAlign.Center
                        )
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.reboot_hide_bg), color = p.sageText)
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
    activeColor: Color,
    doneColor: Color
) {
    val p = calm()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when {
            done -> Icon(
                imageVector = Lucide.CircleCheck,
                contentDescription = null,
                tint = doneColor,
                modifier = Modifier.size(20.dp)
            )
            active -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = activeColor,
                strokeWidth = 2.5.dp
            )
            else -> Icon(
                imageVector = Lucide.RotateCw,
                contentDescription = null,
                tint = p.faint.copy(alpha = 0.55f),
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (active || done) FontWeight.Bold else FontWeight.Normal,
            color = when {
                done -> doneColor
                active -> p.text
                else -> p.muted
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
