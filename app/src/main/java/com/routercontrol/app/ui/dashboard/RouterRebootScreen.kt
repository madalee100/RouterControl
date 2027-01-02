/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.dashboard

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Wifi
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.ui.components.Bento3DVisualStage
import com.routercontrol.app.ui.components.CalmAmbientAuraBackdrop
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.calm
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val GAME_PREFS = "mr_router_game_prefs"
private const val KEY_HIGH_SCORE = "high_score"
private const val KEY_BEST_LEVEL = "best_level"
private const val KEY_TOTAL_ORBS = "total_orbs"

data class MrRouterStats(
    val highScore: Int = 0,
    val bestLevel: Int = 1,
    val totalOrbs: Int = 0
)

object MrRouterScoreStore {
    fun read(context: Context): MrRouterStats {
        val prefs = context.getSharedPreferences(GAME_PREFS, Context.MODE_PRIVATE)
        return MrRouterStats(
            highScore = prefs.getInt(KEY_HIGH_SCORE, 0),
            bestLevel = prefs.getInt(KEY_BEST_LEVEL, 1).coerceAtLeast(1),
            totalOrbs = prefs.getInt(KEY_TOTAL_ORBS, 0)
        )
    }

    fun recordRun(context: Context, score: Int, level: Int, orbsCollected: Int): MrRouterStats {
        val prefs = context.getSharedPreferences(GAME_PREFS, Context.MODE_PRIVATE)
        val prevHigh = prefs.getInt(KEY_HIGH_SCORE, 0)
        val prevLevel = prefs.getInt(KEY_BEST_LEVEL, 1)
        val prevOrbs = prefs.getInt(KEY_TOTAL_ORBS, 0)
        val next = MrRouterStats(
            highScore = maxOf(prevHigh, score),
            bestLevel = maxOf(prevLevel, level),
            totalOrbs = prevOrbs + orbsCollected
        )
        prefs.edit()
            .putInt(KEY_HIGH_SCORE, next.highScore)
            .putInt(KEY_BEST_LEVEL, next.bestLevel)
            .putInt(KEY_TOTAL_ORBS, next.totalOrbs)
            .apply()
        return next
    }
}

private enum class RouterObstacleKind {
    FIREWALL_TOWER,
    DOUBLE_FIREWALL,
    JAMMER_DRONE
}

private data class RouterObstacle(
    var x: Float,
    var heightFrac: Float,
    var kind: RouterObstacleKind = RouterObstacleKind.FIREWALL_TOWER,
    var yOffsetFrac: Float = 0f,
    var passed: Boolean = false
)

private enum class OrbKind {
    DATA_ORB,
    SHIELD_ORB
}

private data class DataOrb(
    var x: Float,
    var yFrac: Float,
    var kind: OrbKind = OrbKind.DATA_ORB,
    var collected: Boolean = false
)

/**
 * Full-screen live Router Reboot & Reconnect tracker featuring:
 *  - Prominent Countdown Timer & live progress card at the top
 *  - Original "Super MR Router" arcade runner (auto-plays or tap to jump!)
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

            // 3. Original "Super MR Router" Arcade Runner
            SuperMrRouterGame(
                isCelebrating = isReconnected,
                startInAutoMode = true,
                stageHeight = 224.dp,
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
 * Standalone Arcade screen launched from the More menu ("Play Super MR Router").
 */
@Composable
fun SuperMrRouterScreen() {
    val p = calm()
    val context = LocalContext.current
    var stats by remember { mutableStateOf(MrRouterScoreStore.read(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SuperMrRouterGame(
            isCelebrating = false,
            startInAutoMode = false,
            stageHeight = 290.dp,
            onStatsUpdated = { stats = it },
            modifier = Modifier.fillMaxWidth()
        )

        // Persistent stats card
        CalmCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GameStatBox(
                    label = stringResource(R.string.game_stat_best),
                    value = stats.highScore.toString(),
                    tone = p.green,
                    modifier = Modifier.weight(1f)
                )
                GameStatBox(
                    label = stringResource(R.string.game_stat_level),
                    value = "Lv.${stats.bestLevel}",
                    tone = p.blue,
                    modifier = Modifier.weight(1f)
                )
                GameStatBox(
                    label = stringResource(R.string.game_stat_orbs),
                    value = stats.totalOrbs.toString(),
                    tone = p.orange,
                    modifier = Modifier.weight(1f)
                )
            }
            if (stats.highScore > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                CalmSoftButton(
                    text = stringResource(R.string.game_share_score),
                    tone = p.blue,
                    icon = Lucide.Share2,
                    onClick = {
                        val shareText = context.getString(
                            R.string.game_share_body,
                            stats.highScore,
                            stats.bestLevel,
                            stats.highScore
                        )
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, null))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Quick tips card
        CalmCard(
            background = p.cardSoft,
            borderColor = p.border,
            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CalmIconBox(
                    icon = Lucide.Sparkles,
                    tone = p.purple,
                    size = 34.dp,
                    corner = 11.dp,
                    iconSize = 17.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.game_tips_title),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.text
                    )
                    Text(
                        text = stringResource(R.string.game_tips_body),
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = p.muted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(92.dp))
    }
}

@Composable
private fun GameStatBox(
    label: String,
    value: String,
    tone: com.routercontrol.app.ui.theme.CalmTone,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tone.soft)
            .border(1.dp, tone.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        CalmLtrText(
            text = value,
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Black),
            color = tone.text
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Original "Super MR Router" 60fps arcade runner rendered in pure Compose Canvas:
 * - Features our sleek matte-white MR Router mascot with glowing LED visor eyes,
 *   animated dual Wi-Fi antennas, hover-jet thruster boots, and optional energy shield.
 * - Escalating difficulty (Lv.1+): faster fiber-optic track, Firewall Towers,
 *   hovering Jammer Drones (Lv.2+), Double Firewalls (Lv.3+), Data Orbs with combos,
 *   and rare Shield Orbs.
 * - Persistent high score, best level, Game Over screen, and Share Score intent.
 */
@Composable
private fun SuperMrRouterGame(
    isCelebrating: Boolean,
    startInAutoMode: Boolean = true,
    stageHeight: Dp = 224.dp,
    onStatsUpdated: (MrRouterStats) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val p = calm()
    val context = LocalContext.current
    val isDark = p.bg.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current

    var savedStats by remember { mutableStateOf(MrRouterScoreStore.read(context)) }
    var autoPlay by remember { mutableStateOf(startInAutoMode) }
    var isGameOver by remember { mutableStateOf(false) }
    var isNewBest by remember { mutableStateOf(false) }

    var score by remember { mutableIntStateOf(0) }
    var runOrbs by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(1) }
    var hasShield by remember { mutableStateOf(false) }
    var level by remember { mutableIntStateOf(1) }
    var distanceAccum by remember { mutableFloatStateOf(0f) }

    var worldTime by remember { mutableFloatStateOf(0f) }
    var scrollX by remember { mutableFloatStateOf(0f) }
    var heroY by remember { mutableFloatStateOf(0f) } // 0 = ground, >0 = jumping height (normalized 0..1)
    var heroVy by remember { mutableFloatStateOf(0f) }
    var jumpsUsed by remember { mutableIntStateOf(0) }
    var hitFlash by remember { mutableFloatStateOf(0f) }
    var shieldBreakFlash by remember { mutableFloatStateOf(0f) }

    val obstacles = remember {
        mutableStateListOf(
            RouterObstacle(x = 0.85f, heightFrac = 0.22f, kind = RouterObstacleKind.FIREWALL_TOWER),
            RouterObstacle(x = 1.42f, heightFrac = 0.26f, kind = RouterObstacleKind.FIREWALL_TOWER),
            RouterObstacle(x = 2.02f, heightFrac = 0.20f, kind = RouterObstacleKind.FIREWALL_TOWER)
        )
    }
    val orbs = remember {
        mutableStateListOf(
            DataOrb(x = 0.62f, yFrac = 0.24f),
            DataOrb(x = 0.85f, yFrac = 0.44f),
            DataOrb(x = 1.18f, yFrac = 0.24f),
            DataOrb(x = 1.42f, yFrac = 0.46f),
            DataOrb(x = 1.72f, yFrac = 0.28f)
        )
    }

    fun resetGame(manualStart: Boolean) {
        score = 0
        runOrbs = 0
        combo = 1
        level = 1
        hasShield = false
        isNewBest = false
        isGameOver = false
        autoPlay = !manualStart
        distanceAccum = 0f
        heroY = 0f
        heroVy = 0f
        jumpsUsed = 0
        hitFlash = 0f
        shieldBreakFlash = 0f
        obstacles.clear()
        obstacles.addAll(
            listOf(
                RouterObstacle(x = 0.90f, heightFrac = 0.22f, kind = RouterObstacleKind.FIREWALL_TOWER),
                RouterObstacle(x = 1.48f, heightFrac = 0.26f, kind = RouterObstacleKind.FIREWALL_TOWER),
                RouterObstacle(x = 2.08f, heightFrac = 0.20f, kind = RouterObstacleKind.FIREWALL_TOWER)
            )
        )
        orbs.clear()
        orbs.addAll(
            listOf(
                DataOrb(x = 0.65f, yFrac = 0.24f),
                DataOrb(x = 0.90f, yFrac = 0.44f),
                DataOrb(x = 1.22f, yFrac = 0.24f),
                DataOrb(x = 1.48f, yFrac = 0.46f),
                DataOrb(x = 1.78f, yFrac = 0.28f)
            )
        )
    }

    fun persistBestNow() {
        val updated = MrRouterScoreStore.recordRun(
            context = context,
            score = score,
            level = level,
            orbsCollected = runOrbs
        )
        savedStats = updated
        onStatsUpdated(updated)
    }

    fun triggerJump(manual: Boolean) {
        if (isGameOver) {
            if (manual) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                resetGame(manualStart = true)
            }
            return
        }
        if (manual) autoPlay = false
        if (jumpsUsed < 2) {
            heroVy = if (jumpsUsed == 0) 1.62f else 1.34f
            jumpsUsed++
            if (manual) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    // 60fps physics, escalating difficulty & collision loop
    LaunchedEffect(isCelebrating, isGameOver) {
        var lastNanos = 0L
        while (!isGameOver) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0.016f
                else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = frameNanos
                worldTime += dt

                val targetLevel = (1 + (score / 120)).coerceIn(1, 12)
                if (targetLevel > level) {
                    level = targetLevel
                }

                // Escalating speed with level
                val speed = if (isCelebrating) {
                    0.16f
                } else {
                    (0.35f + (level - 1) * 0.042f).coerceAtMost(0.76f)
                }
                scrollX += dt * speed
                if (hitFlash > 0f) hitFlash = (hitFlash - dt * 2.8f).coerceAtLeast(0f)
                if (shieldBreakFlash > 0f) shieldBreakFlash = (shieldBreakFlash - dt * 2.5f).coerceAtLeast(0f)

                val heroX = 0.21f

                // Passive distance score in manual mode
                if (!autoPlay && !isCelebrating) {
                    distanceAccum += dt * (4f + level * 0.8f)
                    if (distanceAccum >= 1f) {
                        val pts = distanceAccum.toInt()
                        distanceAccum -= pts
                        score += pts
                        if (score > savedStats.highScore) {
                            isNewBest = true
                            savedStats = savedStats.copy(highScore = score)
                        }
                    }
                }

                // Auto-jump AI for watching during reboot
                if (autoPlay || isCelebrating) {
                    val upcoming = obstacles.firstOrNull {
                        it.kind != RouterObstacleKind.JAMMER_DRONE &&
                            it.x in (heroX + 0.04f)..(heroX + 0.16f + speed * 0.12f)
                    }
                    if (upcoming != null && heroY <= 0.02f) {
                        heroVy = 1.62f
                        jumpsUsed = 1
                    } else if (isCelebrating && heroY <= 0.01f && sin(worldTime * 5f) > 0.86f) {
                        heroVy = 1.32f
                        jumpsUsed = 1
                    }
                }

                // Gravity & landing
                heroY += heroVy * dt
                heroVy -= 4.45f * dt
                if (heroY <= 0f) {
                    heroY = 0f
                    heroVy = 0f
                    jumpsUsed = 0
                }

                // Advance obstacles & recycle with escalating patterns
                val rightmostObs = obstacles.maxOfOrNull { it.x } ?: 1.2f
                val minGap = (0.58f - (level - 1) * 0.024f).coerceAtLeast(0.38f)
                for (obs in obstacles) {
                    obs.x -= dt * speed
                    if (!obs.passed && obs.x < heroX - 0.05f) {
                        obs.passed = true
                        if (!autoPlay && !isCelebrating) {
                            score += 5 + level
                            if (score > savedStats.highScore) {
                                isNewBest = true
                                savedStats = savedStats.copy(highScore = score)
                            }
                        }
                    }

                    // Collision check
                    val obsBottom = obs.yOffsetFrac
                    val obsTop = obsBottom + obs.heightFrac
                    val heroBottom = heroY
                    val heroTop = heroY + 0.24f
                    val hitX = abs(obs.x - heroX) < (if (obs.kind == RouterObstacleKind.DOUBLE_FIREWALL) 0.068f else 0.052f)
                    val hitY = heroBottom < obsTop * 0.86f && heroTop > obsBottom + 0.04f

                    if (!isCelebrating && !autoPlay && hitX && hitY) {
                        if (hasShield) {
                            hasShield = false
                            shieldBreakFlash = 1f
                            obs.passed = true
                            obs.x = -0.3f
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else {
                            hitFlash = 1f
                            combo = 1
                            isGameOver = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            persistBestNow()
                        }
                    }

                    if (obs.x < -0.18f) {
                        val nextX = maxOf(1.15f, rightmostObs + minGap + Random.nextFloat() * 0.22f)
                        val roll = Random.nextFloat()
                        val nextKind = when {
                            level >= 3 && roll < 0.28f -> RouterObstacleKind.DOUBLE_FIREWALL
                            level >= 2 && roll < 0.54f -> RouterObstacleKind.JAMMER_DRONE
                            else -> RouterObstacleKind.FIREWALL_TOWER
                        }
                        obs.x = nextX
                        obs.kind = nextKind
                        obs.heightFrac = when (nextKind) {
                            RouterObstacleKind.FIREWALL_TOWER -> 0.20f + Random.nextFloat() * 0.11f
                            RouterObstacleKind.DOUBLE_FIREWALL -> 0.18f + Random.nextFloat() * 0.06f
                            RouterObstacleKind.JAMMER_DRONE -> 0.14f
                        }
                        obs.yOffsetFrac = if (nextKind == RouterObstacleKind.JAMMER_DRONE) {
                            0.30f + Random.nextFloat() * 0.16f
                        } else 0f
                        obs.passed = false
                    }
                }

                // Advance orbs & collect
                val rightmostOrb = orbs.maxOfOrNull { it.x } ?: 1.2f
                for (orb in orbs) {
                    orb.x -= dt * speed
                    if (!orb.collected &&
                        abs(orb.x - heroX) < 0.072f &&
                        abs(orb.yFrac - (heroY + 0.14f)) < 0.16f
                    ) {
                        orb.collected = true
                        if (!autoPlay && !isCelebrating) {
                            if (orb.kind == OrbKind.SHIELD_ORB) {
                                hasShield = true
                                score += 15
                            } else {
                                runOrbs++
                                score += 10 * combo
                                combo = (combo + 1).coerceAtMost(5)
                            }
                            if (score > savedStats.highScore) {
                                isNewBest = true
                                savedStats = savedStats.copy(highScore = score)
                            }
                        }
                    }
                    if (orb.x < -0.10f) {
                        orb.x = maxOf(1.10f, rightmostOrb + 0.30f + Random.nextFloat() * 0.20f)
                        orb.yFrac = 0.20f + Random.nextFloat() * 0.36f
                        orb.kind = if (!hasShield && level >= 1 && Random.nextFloat() < 0.10f) {
                            OrbKind.SHIELD_ORB
                        } else {
                            OrbKind.DATA_ORB
                        }
                        orb.collected = false
                    }
                }
            }
        }
    }

    val stageShape = RoundedCornerShape(24.dp)
    val skyColors = if (isDark) {
        listOf(Color(0xFF0C1420), Color(0xFF162436), Color(0xFF1F384D))
    } else {
        listOf(Color(0xFF1A3147), Color(0xFF284F6D), Color(0xFF3E7C94))
    }
    val accentGlow = p.sage
    val accentDeep = p.sageDeep

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header strip: title + live score / level / mode
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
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
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                        .clickable {
                            if (isGameOver) resetGame(manualStart = true)
                            else autoPlay = !autoPlay
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (autoPlay) R.string.reboot_game_mode_auto else R.string.reboot_game_mode_play
                        ),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (autoPlay) p.blue.text else p.green.text
                    )
                }
            }
        }

        // Interactive Fiber-Optic Game Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight)
                .shadow(8.dp, stageShape, spotColor = accentDeep.copy(alpha = 0.35f))
                .clip(stageShape)
                .border(
                    width = 2.dp,
                    color = when {
                        isCelebrating -> p.sage
                        hasShield -> Color(0xFF4DD0E1)
                        else -> p.border
                    },
                    shape = stageShape
                )
                .pointerInput(isGameOver) {
                    detectTapGestures(onTap = { triggerJump(manual = true) })
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val groundTop = h * 0.80f
                val playHeight = groundTop - h * 0.12f

                // 1. Cyber-Calm Twilight Sky Gradient
                drawRect(brush = Brush.verticalGradient(skyColors))

                // 2. Twinkling Data Stars & Distant Signal Halo
                for (i in 0 until 18) {
                    val sx = ((i * 89 + 19) % 100) / 100f * w
                    val sy = ((i * 47 + 9) % 48) / 100f * h
                    val twinkle = 0.30f + 0.65f * abs(sin(worldTime * 2.1f + i * 0.9f))
                    drawCircle(
                        color = Color.White.copy(alpha = twinkle),
                        radius = (if (i % 4 == 0) 1.8f else 1.2f).dp.toPx(),
                        center = Offset(sx, sy)
                    )
                }
                val moonCenter = Offset(w * 0.84f, h * 0.21f)
                drawCircle(
                    color = accentGlow.copy(alpha = 0.10f),
                    radius = 34.dp.toPx(),
                    center = moonCenter
                )
                drawCircle(
                    color = accentGlow.copy(alpha = 0.18f),
                    radius = 22.dp.toPx(),
                    center = moonCenter,
                    style = Stroke(width = 1.4.dp.toPx())
                )
                drawCircle(
                    color = lerp(accentGlow, Color.White, 0.68f).copy(alpha = 0.82f),
                    radius = 10.dp.toPx(),
                    center = moonCenter
                )

                // 3. Parallax Futuristic Server / City Skyline
                val farBuildingColor = Color(0xFF0F1B29).copy(alpha = 0.55f)
                val farCount = 8
                val farUnitW = w / 5.5f
                for (i in 0..farCount) {
                    val bx = (i * farUnitW - (scrollX * w * 0.18f) % farUnitW) - farUnitW
                    val bh = (0.16f + ((i * 37) % 10) * 0.022f) * h
                    drawRoundRect(
                        color = farBuildingColor,
                        topLeft = Offset(bx, groundTop - bh),
                        size = Size(farUnitW * 0.72f, bh),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                val nearBuildingColor = Color(0xFF0B1520).copy(alpha = 0.78f)
                val nearUnitW = w / 4.2f
                for (i in 0..6) {
                    val bx = (i * nearUnitW - (scrollX * w * 0.34f) % nearUnitW) - nearUnitW
                    val bh = (0.12f + ((i * 53) % 7) * 0.020f) * h
                    drawRoundRect(
                        color = nearBuildingColor,
                        topLeft = Offset(bx, groundTop - bh),
                        size = Size(nearUnitW * 0.58f, bh),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                    // Tiny glowing tower windows
                    val winColor = if (i % 2 == 0) accentGlow.copy(alpha = 0.45f) else Color(0xFFFFD54F).copy(alpha = 0.38f)
                    drawRect(
                        color = winColor,
                        topLeft = Offset(bx + 8.dp.toPx(), groundTop - bh + 9.dp.toPx()),
                        size = Size(5.dp.toPx(), 3.dp.toPx())
                    )
                    drawRect(
                        color = winColor,
                        topLeft = Offset(bx + 18.dp.toPx(), groundTop - bh + 9.dp.toPx()),
                        size = Size(5.dp.toPx(), 3.dp.toPx())
                    )
                }

                // 4. Sleek Fiber-Optic Track Ground
                drawRect(
                    color = Color(0xFF0D141C),
                    topLeft = Offset(0f, groundTop),
                    size = Size(w, h - groundTop)
                )
                // Glowing top rail synced to active theme color!
                drawRect(
                    color = accentGlow,
                    topLeft = Offset(0f, groundTop),
                    size = Size(w, 3.dp.toPx())
                )
                drawRect(
                    color = accentGlow.copy(alpha = 0.22f),
                    topLeft = Offset(0f, groundTop + 3.dp.toPx()),
                    size = Size(w, 6.dp.toPx())
                )
                // Animated fiber-optic dashed lane
                val dashW = 24.dp.toPx()
                val dashGap = 20.dp.toPx()
                val dashStep = dashW + dashGap
                val dashShift = (scrollX * w) % dashStep
                var dx = -dashShift
                val laneY = groundTop + (h - groundTop) * 0.50f
                while (dx < w + dashStep) {
                    drawRoundRect(
                        color = accentGlow.copy(alpha = 0.52f),
                        topLeft = Offset(dx, laneY),
                        size = Size(dashW, 3.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                    dx += dashStep
                }

                // 5. Original Network-Themed Obstacles
                for (obs in obstacles) {
                    val ox = obs.x * w
                    val obsH = playHeight * obs.heightFrac
                    val obsBottomY = groundTop - playHeight * obs.yOffsetFrac
                    val obsTopY = obsBottomY - obsH

                    when (obs.kind) {
                        RouterObstacleKind.FIREWALL_TOWER -> {
                            val ow = 20.dp.toPx()
                            // Soft glow
                            drawRoundRect(
                                color = Color(0xFFFF7043).copy(alpha = 0.22f),
                                topLeft = Offset(ox - ow / 2f - 4.dp.toPx(), obsTopY - 4.dp.toPx()),
                                size = Size(ow + 8.dp.toPx(), obsH + 4.dp.toPx()),
                                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                            )
                            // Pylon body
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    listOf(Color(0xFFFF8A65), Color(0xFFE64A19))
                                ),
                                topLeft = Offset(ox - ow / 2f, obsTopY),
                                size = Size(ow, obsH),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            )
                            // Glowing hazard stripes
                            var sy = obsTopY + 8.dp.toPx()
                            while (sy < obsBottomY - 6.dp.toPx()) {
                                drawRoundRect(
                                    color = Color(0xFFFFE082).copy(alpha = 0.85f),
                                    topLeft = Offset(ox - ow * 0.32f, sy),
                                    size = Size(ow * 0.64f, 3.dp.toPx()),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )
                                sy += 10.dp.toPx()
                            }
                            // Top beacon cap
                            drawCircle(
                                color = Color(0xFFFFEB3B),
                                radius = 3.2.dp.toPx(),
                                center = Offset(ox, obsTopY + 3.dp.toPx())
                            )
                        }

                        RouterObstacleKind.DOUBLE_FIREWALL -> {
                            val ow = 14.dp.toPx()
                            val gap = 7.dp.toPx()
                            listOf(-gap, gap).forEach { shift ->
                                val px = ox + shift
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        listOf(Color(0xFFFFB74D), Color(0xFFF4511E))
                                    ),
                                    topLeft = Offset(px - ow / 2f, obsTopY),
                                    size = Size(ow, obsH),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.85f),
                                    radius = 2.4.dp.toPx(),
                                    center = Offset(px, obsTopY + 4.dp.toPx())
                                )
                            }
                            // Connecting beam
                            drawLine(
                                color = Color(0xFFFF7043),
                                start = Offset(ox - gap, obsTopY + obsH * 0.4f),
                                end = Offset(ox + gap, obsTopY + obsH * 0.4f),
                                strokeWidth = 2.5.dp.toPx()
                            )
                        }

                        RouterObstacleKind.JAMMER_DRONE -> {
                            val hover = sin(worldTime * 8f + obs.x * 4f) * 3.dp.toPx()
                            val cy = obsTopY + obsH * 0.5f + hover
                            val dw = 28.dp.toPx()
                            val dh = 14.dp.toPx()
                            // Spinning side rotors
                            val rotorW = (8f + 5f * abs(sin(worldTime * 28f))).dp.toPx()
                            drawLine(
                                color = Color(0xFFE1BEE7),
                                start = Offset(ox - dw * 0.65f - rotorW / 2f, cy - dh * 0.65f),
                                end = Offset(ox - dw * 0.65f + rotorW / 2f, cy - dh * 0.65f),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFFE1BEE7),
                                start = Offset(ox + dw * 0.65f - rotorW / 2f, cy - dh * 0.65f),
                                end = Offset(ox + dw * 0.65f + rotorW / 2f, cy - dh * 0.65f),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            // Drone body
                            drawRoundRect(
                                color = Color(0xFF7E57C2),
                                topLeft = Offset(ox - dw / 2f, cy - dh / 2f),
                                size = Size(dw, dh),
                                cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                            )
                            // Glowing red scanner eye
                            drawCircle(
                                color = Color(0xFFFF5252),
                                radius = 3.2.dp.toPx(),
                                center = Offset(ox - 5.dp.toPx(), cy)
                            )
                        }
                    }
                }

                // 6. Collectible Wi-Fi Data Orbs & Shield Orbs
                val orbPulse = 0.86f + 0.16f * sin(worldTime * 6f)
                for (orb in orbs) {
                    if (orb.collected) continue
                    val cx = orb.x * w
                    val cy = groundTop - playHeight * orb.yFrac - 10.dp.toPx() + sin(worldTime * 4f + orb.x * 5f) * 3.dp.toPx()
                    if (orb.kind == OrbKind.SHIELD_ORB) {
                        val r = 10.dp.toPx() * orbPulse
                        drawCircle(Color(0xFF26C6DA).copy(alpha = 0.25f), radius = r * 1.45f, center = Offset(cx, cy))
                        drawCircle(Color(0xFF4DD0E1), radius = r, center = Offset(cx, cy))
                        drawCircle(Color.White, radius = r * 0.65f, center = Offset(cx, cy), style = Stroke(1.8.dp.toPx()))
                    } else {
                        val r = 7.5.dp.toPx() * orbPulse
                        drawCircle(Color(0xFFFFCA28).copy(alpha = 0.26f), radius = r * 1.5f, center = Offset(cx, cy))
                        drawCircle(Color(0xFFFFD54F), radius = r, center = Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = 0.88f), radius = r * 0.38f, center = Offset(cx - r * 0.22f, cy - r * 0.22f))
                    }
                }

                // 7. Original Hero Mascot: MR Router!
                val heroPxX = 0.21f * w
                val heroPxY = groundTop - heroY * playHeight
                val hoverBob = if (heroY <= 0.01f) sin(worldTime * 11f) * 2.dp.toPx() else 0f
                val flashAlpha = if (hitFlash > 0f && ((worldTime * 20f).toInt() % 2 == 0)) 0.45f else 1f
                val bodyW = 32.dp.toPx()
                val bodyH = 22.dp.toPx()
                val bodyTop = heroPxY - bodyH - 8.dp.toPx() + hoverBob

                // Ground drop shadow
                val shadowScale = (1f - heroY * 0.62f).coerceIn(0.32f, 1f)
                drawOval(
                    color = accentGlow.copy(alpha = 0.30f * shadowScale),
                    topLeft = Offset(heroPxX - 16.dp.toPx() * shadowScale, groundTop - 2.dp.toPx()),
                    size = Size(32.dp.toPx() * shadowScale, 5.dp.toPx())
                )

                // Hover-jet thruster flames
                val jetLen = (if (heroY > 0.02f) 11f else 6.5f + 2.5f * abs(sin(worldTime * 26f))).dp.toPx()
                listOf(-8.dp.toPx(), 8.dp.toPx()).forEach { tx ->
                    drawOval(
                        color = lerp(accentGlow, Color(0xFF4DD0E1), 0.5f).copy(alpha = 0.82f * flashAlpha),
                        topLeft = Offset(heroPxX + tx - 3.dp.toPx(), bodyTop + bodyH - 1.dp.toPx()),
                        size = Size(6.dp.toPx(), jetLen)
                    )
                }

                // Angled Dual Wi-Fi Antennas with glowing LED tips
                val antTilt = if (heroVy > 0.2f) 3.dp.toPx() else 0f
                listOf(-9.dp.toPx() to -14.dp.toPx(), 9.dp.toPx() to 14.dp.toPx()).forEach { (baseDx, tipDx) ->
                    val start = Offset(heroPxX + baseDx, bodyTop + 2.dp.toPx())
                    val end = Offset(heroPxX + tipDx - antTilt, bodyTop - 13.dp.toPx())
                    drawLine(
                        color = Color(0xFFE8EEF5).copy(alpha = flashAlpha),
                        start = start,
                        end = end,
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = accentGlow.copy(alpha = flashAlpha),
                        radius = 3.2.dp.toPx(),
                        center = end
                    )
                }

                // Pulsing Wi-Fi arc above MR Router when jumping or celebrating
                if (heroY > 0.05f || isCelebrating) {
                    val arcR = 11.dp.toPx()
                    drawArc(
                        color = accentGlow.copy(alpha = 0.72f),
                        startAngle = 220f,
                        sweepAngle = 100f,
                        useCenter = false,
                        topLeft = Offset(heroPxX - arcR, bodyTop - 21.dp.toPx()),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Sleek Matte-White Router Chassis Body
                drawRoundRect(
                    color = Color(0xFFF5F8FC).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - bodyW / 2f, bodyTop),
                    size = Size(bodyW, bodyH),
                    cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                )
                // Theme-colored bottom trim stripe
                drawRoundRect(
                    color = accentGlow.copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - bodyW / 2f + 2.dp.toPx(), bodyTop + bodyH - 4.5.dp.toPx()),
                    size = Size(bodyW - 4.dp.toPx(), 3.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )

                // Dark Visor Face Screen
                drawRoundRect(
                    color = Color(0xFF101B26).copy(alpha = flashAlpha),
                    topLeft = Offset(heroPxX - bodyW * 0.36f, bodyTop + 4.dp.toPx()),
                    size = Size(bodyW * 0.72f, bodyH * 0.50f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // Expressive LED Eyes
                val blinking = ((worldTime * 0.45f) % 1f) > 0.96f
                val eyeColor = if (isGameOver) Color(0xFFFF6B6B) else lerp(accentGlow, Color.White, 0.55f)
                val eyeY = bodyTop + 4.dp.toPx() + bodyH * 0.25f
                if (blinking && !isGameOver) {
                    drawLine(eyeColor, Offset(heroPxX - 7.dp.toPx(), eyeY), Offset(heroPxX - 2.dp.toPx(), eyeY), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(eyeColor, Offset(heroPxX + 2.dp.toPx(), eyeY), Offset(heroPxX + 7.dp.toPx(), eyeY), 2.dp.toPx(), StrokeCap.Round)
                } else {
                    val eyeR = (if (heroY > 0.08f) 2.8f else 2.4f).dp.toPx()
                    drawCircle(eyeColor, radius = eyeR, center = Offset(heroPxX - 4.5.dp.toPx(), eyeY))
                    drawCircle(eyeColor, radius = eyeR, center = Offset(heroPxX + 4.5.dp.toPx(), eyeY))
                }

                // Active Energy Shield Bubble
                if (hasShield || shieldBreakFlash > 0f) {
                    val shieldAlpha = if (hasShield) 0.55f + 0.25f * sin(worldTime * 7f) else shieldBreakFlash
                    drawCircle(
                        color = Color(0xFF4DD0E1).copy(alpha = shieldAlpha * 0.22f),
                        radius = 27.dp.toPx(),
                        center = Offset(heroPxX, bodyTop + bodyH * 0.45f)
                    )
                    drawCircle(
                        color = Color(0xFF4DD0E1).copy(alpha = shieldAlpha),
                        radius = 27.dp.toPx(),
                        center = Offset(heroPxX, bodyTop + bodyH * 0.45f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Celebration Sparkles
                if (isCelebrating) {
                    for (i in 0 until 8) {
                        val ang = worldTime * 3.2f + i * (Math.PI / 4.0)
                        val r = (24f + 9f * sin(worldTime * 6f + i)) * 1.dp.toPx()
                        val sx = heroPxX + (r * cos(ang)).toFloat()
                        val sy = bodyTop + bodyH * 0.4f + (r * sin(ang)).toFloat()
                        drawCircle(
                            color = if (i % 2 == 0) Color(0xFFFFD54F) else accentGlow,
                            radius = 2.8.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }
                }
            }

            // Top-left live Best / Combo / Shield pills inside stage
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    CalmLtrText(
                        text = stringResource(R.string.game_best_score, savedStats.highScore),
                        style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color(0xFFFFE082)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    CalmLtrText(
                        text = stringResource(R.string.game_level_badge, level),
                        style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = accentGlow
                    )
                }
                if (combo > 1 && !autoPlay && !isGameOver) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accentDeep.copy(alpha = 0.85f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        CalmLtrText(
                            text = stringResource(R.string.game_combo_badge, combo),
                            style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Black),
                            color = Color.White
                        )
                    }
                }
                if (hasShield && !isGameOver) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF00838F).copy(alpha = 0.88f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.ShieldCheck,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = stringResource(R.string.game_shield_active),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            // Bottom subtle hint pill (hidden when Game Over overlay is shown)
            if (!isGameOver) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.46f))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (isCelebrating) R.string.reboot_game_victory
                            else R.string.reboot_game_tap_hint
                        ),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            // Game Over Overlay with Score, High Score, Play Again & Share Score
            androidx.compose.animation.AnimatedVisibility(
                visible = isGameOver,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.matchParentSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF080F18).copy(alpha = 0.82f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isNewBest) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFB300))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.game_new_best),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF1A1400)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.game_over_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalmLtrText(
                                text = stringResource(R.string.reboot_game_score, score),
                                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            CalmLtrText(
                                text = stringResource(R.string.game_best_score, savedStats.highScore),
                                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFFFFE082)
                            )
                            CalmLtrText(
                                text = stringResource(R.string.game_level_badge, level),
                                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = accentGlow
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    resetGame(manualStart = true)
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentDeep,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Lucide.Play, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.game_play_again),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareText = context.getString(
                                        R.string.game_share_body,
                                        score,
                                        level,
                                        savedStats.highScore
                                    )
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, null))
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Icon(Lucide.Share2, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.game_share_score),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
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
