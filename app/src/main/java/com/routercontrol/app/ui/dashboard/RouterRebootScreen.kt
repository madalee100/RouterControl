/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.ui.components.Bento3DVisualStage
import com.routercontrol.app.ui.components.CalmAmbientAuraBackdrop
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.calm
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private data class PipeObstacle(
    var x: Float,
    val heightFrac: Float,
    var passed: Boolean = false
)

private data class FloatingCoin(
    var x: Float,
    val yFrac: Float,
    var collected: Boolean = false
)

/**
 * Full-screen live Router Reboot & Reconnect tracker featuring:
 *  - Prominent Countdown Timer & live progress card at the top
 *  - Fun Retro Mario-inspired interactive "Wi-Fi Runner" mini-game (auto-plays or tap to jump!)
 *  - Compact 3-step reconnect tracker and clean action buttons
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

    val isAp = status.rebootTargetIsAp
    val targetIp = status.rebootTargetIp.ifBlank { status.gatewayIp }
    val targetLabel = status.rebootTargetName.takeIf { it.isNotBlank() }

    val titleRes = when (phase) {
        NetworkStatusSummary.REBOOT_PHASE_SENDING -> R.string.reboot_title_sending
        NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN ->
            if (isAp) R.string.reboot_ap_title_down else R.string.reboot_title_down
        NetworkStatusSummary.REBOOT_PHASE_REBOOTING ->
            if (isAp) R.string.reboot_ap_title_rebooting else R.string.reboot_title_rebooting
        NetworkStatusSummary.REBOOT_PHASE_RECONNECTED ->
            if (isAp) R.string.reboot_ap_title_reconnected else R.string.reboot_title_reconnected
        NetworkStatusSummary.REBOOT_PHASE_TIMEOUT -> R.string.reboot_title_timeout
        else -> if (isAp) R.string.reboot_ap_title_rebooting else R.string.reboot_title_rebooting
    }

    val subtitleText = when (phase) {
        NetworkStatusSummary.REBOOT_PHASE_SENDING ->
            stringResource(if (isAp) R.string.reboot_ap_sub_sending else R.string.reboot_sub_sending)
        NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN ->
            stringResource(if (isAp) R.string.reboot_ap_sub_down else R.string.reboot_sub_down)
        NetworkStatusSummary.REBOOT_PHASE_REBOOTING ->
            stringResource(if (isAp) R.string.reboot_ap_sub_rebooting else R.string.reboot_sub_rebooting)
        NetworkStatusSummary.REBOOT_PHASE_RECONNECTED ->
            stringResource(
                if (isAp) R.string.reboot_ap_sub_reconnected else R.string.reboot_sub_reconnected,
                formatMmSs(elapsed)
            )
        NetworkStatusSummary.REBOOT_PHASE_TIMEOUT ->
            stringResource(if (isAp) R.string.reboot_ap_sub_timeout else R.string.reboot_sub_timeout)
        else -> ""
    }

    val step1Done = phase != NetworkStatusSummary.REBOOT_PHASE_SENDING
    val step2Done = isReconnected
    val step3Done = isReconnected

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = p.bg
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            CalmAmbientAuraBackdrop()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 0. Live 3D Hardware Visual (Router vs Access Point Mesh Node) with pulsing rings
                val rebootGlow = when {
                    isReconnected -> Color(0xFF34F5A5)
                    isTimeout -> Color(0xFFFF4D79)
                    else -> Color(0xFF38D9FF)
                }
                Bento3DVisualStage(
                    drawableRes = if (isAp) R.drawable.img_hero_mesh_3d else R.drawable.img_hero_router_3d,
                    contentDescription = targetLabel ?: targetIp,
                    glowColor = rebootGlow,
                    isScanning = !isReconnected && !isTimeout,
                    stageWidth = 124.dp,
                    stageHeight = 110.dp,
                    imageWidth = 102.dp,
                    imageHeight = 86.dp
                )

                // 1. Top Router / Access Point Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isAp) Lucide.Wifi else Lucide.Router,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    if (targetLabel != null) {
                        Text(
                            text = targetLabel,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = p.text,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "•",
                            fontSize = 13.sp,
                            color = p.muted
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    CalmLtrText(
                        text = targetIp,
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = p.muted
                    )
                }

            // 2. Crisp Countdown Timer Card (Right Above the Mini-Game!)
            CalmCard(
                borderColor = accentTone.border,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accentTone.soft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    isReconnected -> Lucide.CircleCheck
                                    isTimeout -> Lucide.TriangleAlert
                                    else -> Lucide.RotateCw
                                },
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = iconSpin }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(titleRes),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isReconnected -> stringResource(R.string.reboot_badge_connected)
                                    isTimeout -> stringResource(R.string.reboot_badge_timeout)
                                    remaining > 0 -> stringResource(R.string.reboot_badge_remaining, remaining)
                                    else -> stringResource(R.string.reboot_badge_almost)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Prominent Digital Countdown / Elapsed Clock
                    Column(horizontalAlignment = Alignment.End) {
                        CalmLtrText(
                            text = if (isInProgress && remaining > 0) {
                                formatMmSs(remaining)
                            } else {
                                formatMmSs(elapsed)
                            },
                            style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Black),
                            color = p.text
                        )
                        CalmLtrText(
                            text = "${(animatedProgress * 100).toInt()}%",
                            style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = accentColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                CalmProgressBar(
                    progress = animatedProgress,
                    height = 8.dp,
                    startColor = accentColor.copy(alpha = 0.72f),
                    endColor = accentColor
                )
                if (subtitleText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subtitleText,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = p.muted
                    )
                }
            }

            // 3. Interactive Retro Mario-Style Mini-Game ("Wi-Fi Runner")
            RetroWifiRunnerGame(
                isCelebrating = isReconnected,
                modifier = Modifier.fillMaxWidth()
            )

            // 4. Compact Reboot Steps Card
            CalmCard(
                borderColor = p.border,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RebootStepRow(
                        label = stringResource(R.string.reboot_step_1),
                        done = step1Done,
                        active = phase == NetworkStatusSummary.REBOOT_PHASE_SENDING,
                        activeColor = accentColor,
                        doneColor = p.sageText
                    )
                    RebootStepRow(
                        label = stringResource(if (isAp) R.string.reboot_ap_step_2 else R.string.reboot_step_2),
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

            // 5. Bottom Actions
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
                            fontSize = 11.5.sp,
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
}

/**
 * Retro Super-Mario-inspired mini-game rendered at 60fps in pure Compose Canvas:
 * - Auto-runs & auto-jumps smoothly if the user just wants to watch.
 * - Tap anywhere on the stage to take manual control, jump over warp pipes, and grab golden coins!
 */
@Composable
private fun RetroWifiRunnerGame(
    isCelebrating: Boolean,
    modifier: Modifier = Modifier
) {
    val p = calm()
    val isDark = p.bg.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current

    var autoPlay by remember { mutableStateOf(true) }
    var score by remember { mutableIntStateOf(0) }
    var bestScore by remember { mutableIntStateOf(0) }
    var worldTime by remember { mutableFloatStateOf(0f) }
    var scrollX by remember { mutableFloatStateOf(0f) }
    var heroY by remember { mutableFloatStateOf(0f) } // 0 = ground, >0 = jumping height (normalized 0..1)
    var heroVy by remember { mutableFloatStateOf(0f) }
    var jumpsUsed by remember { mutableIntStateOf(0) }
    var hitFlash by remember { mutableFloatStateOf(0f) }

    val pipes = remember {
        mutableStateListOf(
            PipeObstacle(x = 0.72f, heightFrac = 0.22f),
            PipeObstacle(x = 1.24f, heightFrac = 0.28f),
            PipeObstacle(x = 1.78f, heightFrac = 0.20f)
        )
    }
    val coins = remember {
        mutableStateListOf(
            FloatingCoin(x = 0.55f, yFrac = 0.26f),
            FloatingCoin(x = 0.72f, yFrac = 0.42f),
            FloatingCoin(x = 1.02f, yFrac = 0.22f),
            FloatingCoin(x = 1.24f, yFrac = 0.46f),
            FloatingCoin(x = 1.54f, yFrac = 0.30f)
        )
    }

    fun triggerJump(manual: Boolean) {
        if (manual) autoPlay = false
        if (jumpsUsed < 2) {
            heroVy = if (jumpsUsed == 0) 1.55f else 1.28f
            jumpsUsed++
            if (manual) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    // Smooth 60fps physics & scrolling loop
    LaunchedEffect(isCelebrating) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = frameNanos
                worldTime += dt

                val speed = if (isCelebrating) 0.14f else 0.34f
                scrollX += dt * speed
                if (hitFlash > 0f) hitFlash = (hitFlash - dt * 2.5f).coerceAtLeast(0f)

                val heroX = 0.20f

                // Auto-jump helper when watching in Auto mode (or celebrating!)
                if (autoPlay || isCelebrating) {
                    val upcomingPipe = pipes.firstOrNull { it.x in (heroX + 0.05f)..(heroX + 0.17f) }
                    if (upcomingPipe != null && heroY <= 0.02f) {
                        heroVy = 1.58f
                        jumpsUsed = 1
                    } else if (isCelebrating && heroY <= 0.01f && sin(worldTime * 5f) > 0.85f) {
                        heroVy = 1.25f
                        jumpsUsed = 1
                    }
                }

                // Gravity & landing physics
                heroY += heroVy * dt
                heroVy -= 4.2f * dt
                if (heroY <= 0f) {
                    heroY = 0f
                    heroVy = 0f
                    jumpsUsed = 0
                }

                // Advance pipes & recycle off-screen
                val rightmostPipe = pipes.maxOfOrNull { it.x } ?: 1.2f
                for (pipe in pipes) {
                    pipe.x -= dt * speed
                    if (!pipe.passed && pipe.x < heroX - 0.04f) {
                        pipe.passed = true
                        score += 5
                        if (score > bestScore) bestScore = score
                    }
                    // Gentle collision check in manual mode
                    if (!isCelebrating && abs(pipe.x - heroX) < 0.055f && heroY < pipe.heightFrac * 0.78f) {
                        if (!autoPlay) {
                            hitFlash = 1f
                            score = 0
                            heroVy = 1.2f
                            pipe.passed = true
                        }
                    }
                    if (pipe.x < -0.15f) {
                        val nextX = maxOf(1.15f, rightmostPipe + 0.46f + ((worldTime * 37f) % 0.18f))
                        pipe.x = nextX
                        pipe.passed = false
                    }
                }

                // Advance coins & collect!
                val rightmostCoin = coins.maxOfOrNull { it.x } ?: 1.2f
                for (coin in coins) {
                    coin.x -= dt * speed
                    if (!coin.collected && abs(coin.x - heroX) < 0.065f && abs(coin.yFrac - (heroY + 0.12f)) < 0.14f) {
                        coin.collected = true
                        score += 10
                        if (score > bestScore) bestScore = score
                    }
                    if (coin.x < -0.10f) {
                        coin.x = maxOf(1.12f, rightmostCoin + 0.30f + ((worldTime * 19f) % 0.14f))
                        coin.collected = false
                    }
                }
            }
        }
    }

    val stageShape = RoundedCornerShape(24.dp)
    val skyColors = if (isDark) {
        listOf(Color(0xFF141E30), Color(0xFF243B55), Color(0xFF2E5468))
    } else {
        listOf(Color(0xFF4CA9FF), Color(0xFF83CEFF), Color(0xFFC9ECFF))
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Arcade Stage Header Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isCelebrating) Lucide.Sparkles else Lucide.Gamepad2,
                    contentDescription = null,
                    tint = p.sageText,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.reboot_game_title),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmPill(
                    text = stringResource(R.string.reboot_game_score, score),
                    tone = p.orange
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (autoPlay) p.blue.soft else p.green.soft)
                        .border(1.dp, if (autoPlay) p.blue.border else p.green.border, CircleShape)
                        .clickable { autoPlay = !autoPlay }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (autoPlay) R.string.reboot_game_mode_auto else R.string.reboot_game_mode_play
                        ),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (autoPlay) p.blue.text else p.green.text
                    )
                }
            }
        }

        // Interactive Canvas Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .shadow(6.dp, stageShape)
                .clip(stageShape)
                .border(2.dp, if (isCelebrating) p.sage else p.border, stageShape)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { triggerJump(manual = true) })
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val groundTop = h * 0.78f
                val playHeight = groundTop - h * 0.12f

                // 1. Sky gradient
                drawRect(brush = Brush.verticalGradient(skyColors))

                // 2. Stars (dark mode) or Sun (light mode)
                if (isDark) {
                    for (i in 0 until 14) {
                        val sx = ((i * 97 + 23) % 100) / 100f * w
                        val sy = ((i * 53 + 11) % 45) / 100f * h
                        val twinkle = 0.4f + 0.55f * abs(sin(worldTime * 2f + i))
                        drawCircle(Color.White.copy(alpha = twinkle), radius = 1.6.dp.toPx(), center = Offset(sx, sy))
                    }
                } else {
                    drawCircle(
                        color = Color(0xFFFFE57F).copy(alpha = 0.92f),
                        radius = 18.dp.toPx(),
                        center = Offset(w * 0.86f, h * 0.18f)
                    )
                }

                // 3. Drifting Retro Clouds
                for (i in 0 until 3) {
                    val cx = ((1.2f - ((scrollX * 0.25f + i * 0.38f) % 1.35f)) * w)
                    val cy = h * (0.17f + (i % 2) * 0.11f)
                    val cloudColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.90f)
                    drawRoundRect(
                        color = cloudColor,
                        topLeft = Offset(cx - 22.dp.toPx(), cy),
                        size = Size(44.dp.toPx(), 13.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                    drawCircle(cloudColor, radius = 10.dp.toPx(), center = Offset(cx - 6.dp.toPx(), cy))
                    drawCircle(cloudColor, radius = 12.dp.toPx(), center = Offset(cx + 6.dp.toPx(), cy - 2.dp.toPx()))
                }

                // 4. Parallax Rolling Mario Hills
                val hillColor = if (isDark) Color(0xFF1F4B3C) else Color(0xFF56B870)
                val hillDark = if (isDark) Color(0xFF173A2E) else Color(0xFF429E5B)
                for (i in 0 until 3) {
                    val hx = ((1.3f - ((scrollX * 0.42f + i * 0.48f) % 1.55f)) * w)
                    drawCircle(
                        color = if (i % 2 == 0) hillColor else hillDark,
                        radius = 48.dp.toPx(),
                        center = Offset(hx, groundTop + 16.dp.toPx())
                    )
                }

                // 5. Classic Brick & Grass Ground
                val grassH = 9.dp.toPx()
                drawRect(
                    color = Color(0xFF39A84C),
                    topLeft = Offset(0f, groundTop),
                    size = Size(w, grassH)
                )
                drawRect(
                    color = Color(0xFF56C968),
                    topLeft = Offset(0f, groundTop),
                    size = Size(w, 3.dp.toPx())
                )
                drawRect(
                    color = Color(0xFFB35E2B),
                    topLeft = Offset(0f, groundTop + grassH),
                    size = Size(w, h - groundTop - grassH)
                )
                // Scrolling brick grid lines
                val brickW = 26.dp.toPx()
                val brickShift = (scrollX * w) % brickW
                var bx = -brickShift
                while (bx < w + brickW) {
                    drawLine(
                        color = Color(0xFF7D3B16),
                        start = Offset(bx, groundTop + grassH),
                        end = Offset(bx, h),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    bx += brickW
                }
                val midBrickY = groundTop + grassH + (h - groundTop - grassH) * 0.5f
                drawLine(
                    color = Color(0xFF7D3B16),
                    start = Offset(0f, midBrickY),
                    end = Offset(w, midBrickY),
                    strokeWidth = 1.5.dp.toPx()
                )

                // 6. Classic Green Warp Pipes
                for (pipe in pipes) {
                    val px = pipe.x * w
                    val pipeW = 28.dp.toPx()
                    val pipeH = playHeight * pipe.heightFrac
                    val lipH = 10.dp.toPx()
                    val topY = groundTop - pipeH

                    // Main pipe body
                    drawRoundRect(
                        color = Color(0xFF28993B),
                        topLeft = Offset(px - pipeW / 2f, topY + lipH - 2.dp.toPx()),
                        size = Size(pipeW, pipeH - lipH + 2.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    // Specular vertical shine
                    drawRect(
                        color = Color(0xFF69DF78),
                        topLeft = Offset(px - pipeW / 2f + 4.dp.toPx(), topY + lipH),
                        size = Size(5.dp.toPx(), pipeH - lipH)
                    )
                    // Dark right shadow
                    drawRect(
                        color = Color(0xFF196E28),
                        topLeft = Offset(px + pipeW / 2f - 5.dp.toPx(), topY + lipH),
                        size = Size(5.dp.toPx(), pipeH - lipH)
                    )
                    // Pipe lip rim
                    drawRoundRect(
                        color = Color(0xFF2EB545),
                        topLeft = Offset(px - pipeW / 2f - 3.dp.toPx(), topY),
                        size = Size(pipeW + 6.dp.toPx(), lipH),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                    drawRect(
                        color = Color(0xFF7BE889),
                        topLeft = Offset(px - pipeW / 2f + 2.dp.toPx(), topY + 2.dp.toPx()),
                        size = Size(6.dp.toPx(), lipH - 4.dp.toPx())
                    )
                }

                // 7. Spinning Golden Wi-Fi Coins
                val coinPulse = 0.55f + 0.45f * abs(sin(worldTime * 5f))
                for (coin in coins) {
                    if (coin.collected) continue
                    val cx = coin.x * w
                    val cy = groundTop - playHeight * coin.yFrac - 12.dp.toPx()
                    val coinW = (14.dp.toPx() * coinPulse).coerceAtLeast(4.dp.toPx())
                    val coinH = 16.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFFFFC107),
                        topLeft = Offset(cx - coinW / 2f, cy - coinH / 2f),
                        size = Size(coinW, coinH),
                        cornerRadius = CornerRadius(coinW / 2f, coinH / 2f)
                    )
                    drawRoundRect(
                        color = Color(0xFFFFEE93),
                        topLeft = Offset(cx - coinW * 0.25f, cy - coinH * 0.30f),
                        size = Size(coinW * 0.45f, coinH * 0.55f),
                        cornerRadius = CornerRadius(coinW / 3f, coinH / 3f)
                    )
                }

                // 8. Cute Retro Pixel-Style Hero (Red Cap + Overalls + Animated Running Legs!)
                val heroPxX = 0.20f * w
                val heroPxY = groundTop - heroY * playHeight
                val u = 3.2.dp.toPx() // pixel unit
                val runSwing = if (heroY <= 0.01f) sin(worldTime * 18f) * 3.5.dp.toPx() else 0f
                val flashAlpha = if (hitFlash > 0f && ((worldTime * 20f).toInt() % 2 == 0)) 0.45f else 1f

                // Ground drop shadow under hero
                val shadowScale = (1f - heroY * 0.65f).coerceIn(0.35f, 1f)
                drawOval(
                    color = Color.Black.copy(alpha = 0.22f * shadowScale),
                    topLeft = Offset(heroPxX - 11.dp.toPx() * shadowScale, groundTop - 2.dp.toPx()),
                    size = Size(22.dp.toPx() * shadowScale, 5.dp.toPx())
                )

                // Boots (animated stride)
                val bootColor = Color(0xFF5D3A1A).copy(alpha = flashAlpha)
                drawRoundRect(
                    color = bootColor,
                    topLeft = Offset(heroPxX - 3.2f * u + runSwing, heroPxY - 2f * u),
                    size = Size(2.8f * u, 2f * u),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                drawRoundRect(
                    color = bootColor,
                    topLeft = Offset(heroPxX + 0.5f * u - runSwing, heroPxY - 2f * u),
                    size = Size(2.8f * u, 2f * u),
                    cornerRadius = CornerRadius(2f, 2f)
                )

                // Blue overalls body
                drawRoundRect(
                    color = Color(0xFF1E5BD8).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - 3f * u, heroPxY - 6.2f * u),
                    size = Size(6f * u, 4.4f * u),
                    cornerRadius = CornerRadius(3f, 3f)
                )
                // Red shirt sleeves
                drawRoundRect(
                    color = Color(0xFFE53935).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - 4f * u, heroPxY - 6f * u),
                    size = Size(1.6f * u, 3f * u),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                drawRoundRect(
                    color = Color(0xFFE53935).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX + 2.4f * u, heroPxY - (if (heroY > 0.05f) 8.2f else 6f) * u),
                    size = Size(1.8f * u, 3.2f * u),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                // Gold overall buttons
                drawCircle(Color(0xFFFFD54F), radius = 0.55f * u, center = Offset(heroPxX - 1.2f * u, heroPxY - 4.2f * u))
                drawCircle(Color(0xFFFFD54F), radius = 0.55f * u, center = Offset(heroPxX + 1.2f * u, heroPxY - 4.2f * u))

                // Head
                drawRoundRect(
                    color = Color(0xFFFFCC99).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - 2.6f * u, heroPxY - 9.8f * u),
                    size = Size(5.4f * u, 3.8f * u),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                // Eye & Mustache
                drawCircle(Color(0xFF1B1B1B), radius = 0.55f * u, center = Offset(heroPxX + 1.3f * u, heroPxY - 8.2f * u))
                drawRoundRect(
                    color = Color(0xFF4A2B13),
                    topLeft = Offset(heroPxX + 0.4f * u, heroPxY - 7.1f * u),
                    size = Size(2.4f * u, 0.9f * u),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                // Classic Red Cap + Brim
                drawRoundRect(
                    color = Color(0xFFE53935).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - 3f * u, heroPxY - 11.4f * u),
                    size = Size(6.2f * u, 2.2f * u),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = Color(0xFFC62828).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - 1f * u, heroPxY - 9.9f * u),
                    size = Size(5.4f * u, 1.0f * u),
                    cornerRadius = CornerRadius(2f, 2f)
                )

                // Celebration golden sparkles when router is back online!
                if (isCelebrating) {
                    for (i in 0 until 8) {
                        val ang = worldTime * 3f + i * (Math.PI / 4.0)
                        val r = (22f + 10f * sin(worldTime * 6f + i)) * 1.dp.toPx()
                        val sx = heroPxX + (r * kotlin.math.cos(ang)).toFloat()
                        val sy = heroPxY - 6f * u + (r * kotlin.math.sin(ang)).toFloat()
                        drawCircle(
                            color = if (i % 2 == 0) Color(0xFFFFD54F) else Color(0xFF69F0AE),
                            radius = 3.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }
                }
            }

            // Subtle Tap-to-Jump hint pill in the bottom corner of the game stage
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(
                        if (isCelebrating) R.string.reboot_game_victory
                        else R.string.reboot_game_tap_hint
                    ),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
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
        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                done -> Icon(
                    imageVector = Lucide.CircleCheck,
                    contentDescription = null,
                    tint = doneColor,
                    modifier = Modifier.size(19.dp)
                )
                active -> CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    color = activeColor,
                    strokeWidth = 2.5.dp
                )
                else -> Icon(
                    imageVector = Lucide.RotateCw,
                    contentDescription = null,
                    tint = p.faint.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = label,
            fontSize = 12.5.sp,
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
