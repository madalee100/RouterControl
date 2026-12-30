/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.quota

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import com.routercontrol.app.ui.components.CalmSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Radio
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.WandSparkles
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.DailyQuotaBar
import com.routercontrol.app.domain.model.IspAuthUiState
import com.routercontrol.app.domain.model.QuotaHistoryPoint
import com.routercontrol.app.domain.model.QuotaSaverState
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.QuotaUsageSource
import com.routercontrol.app.domain.quota.MonthlyQuotaTracker
import com.routercontrol.app.ui.components.Bento3DVisualStage
import com.routercontrol.app.ui.components.CalmCard
import com.routercontrol.app.ui.components.CalmChip
import com.routercontrol.app.ui.components.CalmIconBox
import com.routercontrol.app.ui.components.CalmLtrText
import com.routercontrol.app.ui.components.CalmMotion
import com.routercontrol.app.ui.components.CalmPill
import com.routercontrol.app.ui.components.CalmProgressBar
import com.routercontrol.app.ui.components.CalmPulseDot
import com.routercontrol.app.ui.components.CalmSoftButton
import com.routercontrol.app.ui.components.CalmStaggeredEntrance
import com.routercontrol.app.ui.components.LtrRow
import com.routercontrol.app.ui.components.calm
import com.routercontrol.app.ui.components.calmPressScale
import com.routercontrol.app.ui.components.calmSwitchColors
import com.routercontrol.app.ui.more.WeIspAccountSheet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuotaHubScreen(
    quota: QuotaState,
    quotaHistory: List<QuotaHistoryPoint>,
    quotaSaver: QuotaSaverState,
    ispAuthState: IspAuthUiState,
    savedWeLandline: String,
    hasSavedWePassword: Boolean,
    onSaveQuota: (Double, Int, Double?) -> Unit,
    onSyncQuotaFromIsp: () -> Unit,
    onConnectWeAccount: (String, String, Boolean) -> Unit,
    onSubmitWeCaptcha: (String) -> Unit,
    onRefreshWeCaptcha: () -> Unit,
    onDisconnectIsp: () -> Unit,
    onClearIspAuthState: () -> Unit,
    onResetQuota: () -> Unit,
    onToggleQuotaSaver: (Boolean) -> Unit,
    onUpdateQuotaSaverAuto: (Boolean, Int) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit
) {
    val p = calm()
    val tracker = remember { MonthlyQuotaTracker() }
    val currentLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val dateFmt = remember(currentLocale) { SimpleDateFormat("MMM d", currentLocale) }

    var showWeSheet by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }
    var lastSyncedSeenInSheet by remember { mutableLongStateOf(quota.ispLastSyncedMillis) }

    LaunchedEffect(ispAuthState.awaitingCaptcha, ispAuthState.requiresReauth) {
        if (ispAuthState.awaitingCaptcha || ispAuthState.requiresReauth) {
            lastSyncedSeenInSheet = quota.ispLastSyncedMillis
            showWeSheet = true
        }
    }
    LaunchedEffect(quota.ispLastSyncedMillis, showWeSheet) {
        if (showWeSheet && quota.ispLastSyncedMillis > lastSyncedSeenInSheet) {
            lastSyncedSeenInSheet = quota.ispLastSyncedMillis
            showWeSheet = false
        }
    }

    val dailyBars = remember(quotaHistory, currentLocale) {
        tracker.buildDailyUsageBars(quotaHistory, days = 7, locale = currentLocale)
    }
    val forecast = remember(quota, dailyBars) {
        tracker.computeBurnRateForecast(quota, dailyBars)
    }
    val readiness = remember(quota.ispBalanceEgp, quota.ispRenewalCostEgp) {
        tracker.evaluateRenewalReadiness(quota.ispBalanceEgp, quota.ispRenewalCostEgp)
    }

    // Smooth entry & value animations
    val animatedLeftGb by animateFloatAsState(
        targetValue = quota.remainingGb.toFloat(),
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "quotaLeftGbAnim"
    )
    val animatedRemainingFraction by animateFloatAsState(
        targetValue = (1f - quota.usagePercent).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing),
        label = "quotaRingAnim"
    )

    val isBusy = ispAuthState.isSyncing || ispAuthState.isLoading
    val syncIconRotation = if (isBusy) {
        val spinTransition = rememberInfiniteTransition(label = "weSyncSpin")
        spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "weSyncAngle"
        ).value
    } else {
        0f
    }

    val remainingPct = quota.remainingPercent
    val isLowQuota = remainingPct <= 15
    val heroStart by animateColorAsState(
        targetValue = if (isLowQuota) Color(0xFFB3541E) else p.heroStart,
        animationSpec = CalmMotion.colorTween,
        label = "heroStartColor"
    )
    val heroMid by animateColorAsState(
        targetValue = if (isLowQuota) Color(0xFF8F3E14) else p.heroMid,
        animationSpec = CalmMotion.colorTween,
        label = "heroMidColor"
    )
    val heroEnd by animateColorAsState(
        targetValue = if (isLowQuota) Color(0xFF6B2B0D) else p.heroEnd,
        animationSpec = CalmMotion.colorTween,
        label = "heroEndColor"
    )
    val heroRingColor = when {
        remainingPct <= 10 -> p.heroRingDanger
        remainingPct <= 25 -> p.heroRingWarn
        else -> p.heroRingSafe
    }

    val nextDateText = if (quota.nextRenewalMillis > 0L) {
        dateFmt.format(Date(quota.nextRenewalMillis))
    } else {
        stringResource(R.string.quota_day_badge, quota.renewalDayOfMonth)
    }
    val sourceLabelRes = when (quota.usageSource) {
        QuotaUsageSource.ISP_ACCOUNT -> R.string.quota_source_isp
        QuotaUsageSource.ROUTER_WAN -> R.string.quota_source_router
        QuotaUsageSource.ROUTER_PLUS_BASELINE -> R.string.quota_source_hybrid
        QuotaUsageSource.MANUAL -> R.string.quota_source_manual
    }
    val planTitle = if (quota.usageSource == QuotaUsageSource.ISP_ACCOUNT && quota.ispPlanName.isNotBlank()) {
        quota.ispPlanName
    } else {
        stringResource(R.string.more_plan_title)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Signature Spatial Glass Gradient Hero Card + Protruding 3D Data Core
        CalmStaggeredEntrance(index = 0) {
            val heroShape = RoundedCornerShape(28.dp)
            val quotaGlow = when {
                remainingPct <= 10 -> Color(0xFFFF4D79)
                remainingPct <= 25 -> Color(0xFFFFB84D)
                else -> Color(0xFF34F5A5)
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 26.dp)
                        .clip(heroShape)
                        .background(Brush.linearGradient(listOf(heroStart, heroMid, heroEnd)))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), heroShape)
                ) {
                    // Soft ambient glow orbs for depth
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = quotaGlow.copy(alpha = 0.16f),
                            radius = size.width * 0.42f,
                            center = Offset(size.width * 0.88f, size.height * 0.14f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.05f),
                            radius = size.width * 0.34f,
                            center = Offset(size.width * 0.08f, size.height * 0.92f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        // Top status pill + masked landline (leave right margin for protruding 3D Data Core)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 74.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable {
                                    lastSyncedSeenInSheet = quota.ispLastSyncedMillis
                                    showWeSheet = true
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalmPulseDot(
                                color = if (quota.ispConnected && quota.ispSessionValid) {
                                    p.heroStatusOnline
                                } else {
                                    p.heroRingWarn
                                },
                                active = quota.ispConnected && quota.ispSessionValid,
                                size = 7.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    quota.ispConnected && !quota.ispSessionValid ->
                                        stringResource(R.string.quota_we_session_expired_pill)
                                    else -> stringResource(sourceLabelRes)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (quota.ispMaskedNumber.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            CalmLtrText(
                                text = quota.ispMaskedNumber,
                                style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Centerpiece: Remaining GB Headline + Smooth Animated Ring
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = planTitle,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LtrRow {
                                CalmLtrText(
                                    text = String.format(Locale.US, "%.1f", animatedLeftGb),
                                    style = TextStyle(
                                        fontSize = 34.sp,
                                        lineHeight = 38.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.alignByBaseline()
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "GB",
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.82f),
                                    modifier = Modifier.alignByBaseline()
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.quota_hub_used_of,
                                    String.format(Locale.US, "%.1f", quota.consumedGb),
                                    String.format(Locale.US, "%.0f", quota.monthlyCapGb)
                                ),
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = Color.White.copy(alpha = 0.86f)
                            )
                        }

                        // Crisp Animated Circular Gauge showing % Left (never clipped!)
                        AnimatedHeroQuotaRing(
                            remainingFraction = animatedRemainingFraction,
                            percentText = "$remainingPct%",
                            label = stringResource(R.string.quota_hub_gb_left_ring),
                            ringColor = heroRingColor
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Spacious 2x2 Glass Bento Metric Grid (each tile has full room for AR/EN!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroGlassTile(
                            icon = Lucide.Gauge,
                            label = stringResource(R.string.quota_hub_tile_budget),
                            value = stringResource(
                                R.string.quota_hub_gb_per_day,
                                String.format(Locale.US, "%.1f", quota.dailySafeBudgetGb)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        HeroGlassTile(
                            icon = Lucide.CalendarDays,
                            label = stringResource(R.string.quota_hub_tile_renewal),
                            value = "$nextDateText • ${quota.daysUntilRenewal}d",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroGlassTile(
                            icon = if (forecast.willLastUntilRenewal) Lucide.CircleCheck else Lucide.TriangleAlert,
                            label = stringResource(R.string.quota_hub_tile_forecast),
                            value = if (forecast.willLastUntilRenewal) {
                                stringResource(R.string.quota_hub_forecast_ok)
                            } else {
                                stringResource(R.string.quota_hub_forecast_short, forecast.daysShortOfRenewal)
                            },
                            valueColor = if (forecast.willLastUntilRenewal) p.heroRingSafe else p.heroRingWarn,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        HeroGlassTile(
                            icon = Lucide.Activity,
                            label = stringResource(R.string.quota_hub_tile_avg),
                            value = stringResource(
                                R.string.quota_hub_gb_per_day,
                                String.format(Locale.US, "%.1f", forecast.recentDailyAvgGb.takeIf { it > 0.05 } ?: quota.dailyAverageGb)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Primary Glass Action Button (Sync WE / Connect WE) with tactile press & spin
                    val syncBtnInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .calmPressScale(syncBtnInteraction, enabled = !isBusy, targetScale = 0.97f)
                            .defaultMinSize(minHeight = 50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .border(1.dp, Color.White.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
                            .clickable(
                                enabled = !isBusy,
                                interactionSource = syncBtnInteraction,
                                indication = androidx.compose.material3.ripple(color = Color.White),
                                onClick = {
                                    if (quota.ispConnected) {
                                        onSyncQuotaFromIsp()
                                    } else {
                                        lastSyncedSeenInSheet = quota.ispLastSyncedMillis
                                        showWeSheet = true
                                    }
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (quota.ispConnected) Lucide.RefreshCw else Lucide.Globe,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer {
                                    rotationZ = if (isBusy) syncIconRotation else 0f
                                }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                !quota.ispConnected -> stringResource(R.string.quota_connect_we)
                                isBusy -> stringResource(R.string.quota_syncing_we)
                                else -> stringResource(R.string.quota_sync_we)
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                }

                // Protruding 3D Data Core with live animated rings
                Bento3DVisualStage(
                    drawableRes = R.drawable.img_hero_quota_3d,
                    contentDescription = stringResource(R.string.more_plan_title),
                    glowColor = quotaGlow,
                    isScanning = isBusy,
                    stageWidth = 86.dp,
                    stageHeight = 82.dp,
                    imageWidth = 68.dp,
                    imageHeight = 62.dp,
                    imageTopPadding = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 12.dp)
                )
            }
        }

        // 2. Active Bundles Breakdown Card (only when user has Main + Extra add-on bundles)
        if (quota.ispBundles.size > 1) {
            CalmStaggeredEntrance(index = 1) {
                CalmCard(contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.Sparkles,
                            tone = p.purple,
                            size = 38.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.quota_we_bundles_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        quota.ispBundles.forEach { b ->
                            val pct = if (b.totalGb > 0.0) (b.usedGb / b.totalGb).toFloat().coerceIn(0f, 1f) else 0f
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(p.cardSoft)
                                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = b.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.text,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    CalmLtrText(
                                        text = "${String.format(Locale.US, "%.1f", b.remainingGb)} / ${String.format(Locale.US, "%.0f", b.totalGb)} GB",
                                        style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                        color = if (b.isMain) p.purple.text else p.blue.text
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                CalmProgressBar(progress = pct, height = 7.dp)
                            }
                        }
                    }
                }
            }
        }

        // 3. Animated 7-Day Daily Burn Chart Card (with tap-to-inspect!)
        CalmStaggeredEntrance(index = 2) {
            var selectedBarIndex by remember(dailyBars) { mutableIntStateOf(-1) }
            CalmCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        CalmIconBox(
                            icon = Lucide.ChartPie,
                            tone = p.blue,
                            size = 38.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.quota_hub_burn_title),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.text
                            )
                            Text(
                                text = stringResource(
                                    R.string.quota_hub_burn_sub,
                                    String.format(Locale.US, "%.1f", quota.dailySafeBudgetGb)
                                ),
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = p.muted
                            )
                        }
                    }
                    if (forecast.recentDailyAvgGb > 0.05) {
                        CalmPill(
                            text = "${String.format(Locale.US, "%.1f", forecast.recentDailyAvgGb)} GB/d",
                            tone = if (forecast.willLastUntilRenewal) p.green else p.orange
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                val hasChartData = dailyBars.any { it.usedGb > 0.05 }
                if (hasChartData) {
                    AnimatedDailyBurnChart(
                        bars = dailyBars,
                        safeBudgetGb = quota.dailySafeBudgetGb,
                        selectedIndex = selectedBarIndex,
                        onSelectIndex = { idx ->
                            selectedBarIndex = if (selectedBarIndex == idx) -1 else idx
                        },
                        underStart = p.sage,
                        underEnd = p.sageDeep,
                        overStart = Color(0xFFE58A4B),
                        overEnd = p.orange.text,
                        budgetLineColor = p.blue.text.copy(alpha = 0.70f),
                        trackColor = p.cardSoft,
                        labelColor = p.muted,
                        todayLabelColor = p.text
                    )
                    AnimatedVisibility(
                        visible = selectedBarIndex in dailyBars.indices,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val bar = dailyBars.getOrNull(selectedBarIndex)
                        if (bar != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(p.blue.soft)
                                    .border(1.dp, p.blue.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.quota_hub_burn_selected,
                                        bar.dayKey,
                                        String.format(Locale.US, "%.2f", bar.usedGb)
                                    ),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.blue.text
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.cardSoft)
                            .border(1.dp, p.border, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalmIconBox(
                            icon = Lucide.Clock,
                            tone = p.blue,
                            size = 34.dp,
                            corner = 10.dp,
                            iconSize = 17.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.quota_hub_burn_empty),
                            fontSize = 12.sp,
                            color = p.muted,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 4. Spacious Vertical Renewal Readiness & WE Ardy Landline Card
        val hasBillingOrLandline = quota.ispConnected &&
            (quota.ispBalanceEgp != null || readiness.renewalCostIncVatEgp != null || quota.ispLandlineStatus.isNotBlank())
        if (hasBillingOrLandline) {
            CalmStaggeredEntrance(index = 3) {
                CalmCard(contentPadding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CalmIconBox(
                            icon = Lucide.ShieldCheck,
                            tone = if (readiness.isReady && !quota.ispLandlineHasDueBill) p.green else p.orange,
                            size = 38.dp,
                            corner = 12.dp,
                            iconSize = 19.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.quota_hub_billing_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text
                        )
                    }

                    if (quota.ispBalanceEgp != null || readiness.renewalCostIncVatEgp != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            quota.ispBalanceEgp?.let { bal ->
                                BillingStatBox(
                                    label = stringResource(R.string.quota_hub_balance_label),
                                    value = "${String.format(Locale.US, "%.2f", bal)} EGP",
                                    accent = p.text,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            readiness.renewalCostIncVatEgp?.let { incVat ->
                                BillingStatBox(
                                    label = stringResource(R.string.quota_hub_renewal_cost_label),
                                    value = "~${String.format(Locale.US, "%.0f", incVat)} EGP",
                                    accent = p.blue.text,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }

                        if (readiness.renewalCostIncVatEgp != null && quota.ispBalanceEgp != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            val bannerTone = if (readiness.isReady) p.green else p.orange
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bannerTone.soft)
                                    .border(1.dp, bannerTone.border, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (readiness.isReady) Lucide.CircleCheck else Lucide.TriangleAlert,
                                    contentDescription = null,
                                    tint = bannerTone.text,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (readiness.isReady) {
                                        stringResource(R.string.quota_hub_renewal_ready)
                                    } else {
                                        stringResource(
                                            R.string.quota_hub_renewal_shortfall,
                                            String.format(Locale.US, "%.0f", readiness.shortfallEgp),
                                            nextDateText
                                        )
                                    },
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = bannerTone.text,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (quota.ispLandlineStatus.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val ardyTone = if (quota.ispLandlineHasDueBill) p.danger else p.green
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(15.dp))
                                .background(p.cardSoft)
                                .border(1.dp, p.border, RoundedCornerShape(15.dp))
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                CalmIconBox(
                                    icon = Lucide.Radio,
                                    tone = ardyTone,
                                    size = 34.dp,
                                    corner = 10.dp,
                                    iconSize = 17.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.quota_hub_landline_label),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = p.text
                                    )
                                    if (quota.ispLandlineMaskedNumber.isNotBlank()) {
                                        CalmLtrText(
                                            text = quota.ispLandlineMaskedNumber,
                                            style = TextStyle(fontSize = 11.5.sp),
                                            color = p.muted
                                        )
                                    }
                                }
                            }
                            CalmPill(
                                text = stringResource(
                                    if (quota.ispLandlineHasDueBill) R.string.quota_hub_landline_due
                                    else R.string.quota_hub_landline_active
                                ),
                                tone = ardyTone
                            )
                        }
                    }
                }
            }
        }

        // 5. Smart Controls: Quota Saver + Quiet 6h Auto-Sync
        CalmStaggeredEntrance(index = 4) {
            CalmCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                    ) {
                        CalmIconBox(
                            icon = Lucide.WandSparkles,
                            tone = if (quotaSaver.isEnabled) p.green else p.orange,
                            size = 40.dp,
                            corner = 13.dp,
                            iconSize = 20.dp
                        )
                        Spacer(modifier = Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.quota_hub_saver_title),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                AnimatedVisibility(visible = quotaSaver.isEnabled) {
                                    CalmPill(
                                        text = stringResource(R.string.quota_hub_saver_active_pill),
                                        tone = p.green
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.quota_hub_saver_sub),
                                fontSize = 11.5.sp,
                                color = p.muted,
                                lineHeight = 16.sp
                            )
                        }
                    }
                    CalmSwitch(
                        checked = quotaSaver.isEnabled,
                        onCheckedChange = onToggleQuotaSaver,
                        colors = calmSwitchColors()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CalmChip(
                        text = stringResource(
                            R.string.quota_hub_saver_auto_label,
                            quotaSaver.autoEnableThresholdPercent
                        ),
                        selected = quotaSaver.autoEnableEnabled,
                        tone = p.orange,
                        onClick = {
                            onUpdateQuotaSaverAuto(
                                !quotaSaver.autoEnableEnabled,
                                quotaSaver.autoEnableThresholdPercent
                            )
                        }
                    )
                }

                AnimatedVisibility(
                    visible = quotaSaver.autoEnableEnabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10, 15, 20, 25).forEach { pct ->
                            CalmChip(
                                text = "$pct%",
                                selected = quotaSaver.autoEnableThresholdPercent == pct,
                                tone = p.blue,
                                onClick = { onUpdateQuotaSaverAuto(true, pct) }
                            )
                        }
                    }
                }

                if (quota.ispConnected) {
                    HorizontalDivider(
                        color = p.border.copy(alpha = 0.65f),
                        modifier = Modifier.padding(vertical = 14.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        ) {
                            CalmIconBox(
                                icon = Lucide.Clock,
                                tone = p.purple,
                                size = 38.dp,
                                corner = 12.dp,
                                iconSize = 19.dp
                            )
                            Spacer(modifier = Modifier.width(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.quota_hub_autosync_title),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.text
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.quota_hub_autosync_sub),
                                    fontSize = 11.5.sp,
                                    color = p.muted,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                        CalmSwitch(
                            checked = quota.ispAutoSyncEnabled,
                            onCheckedChange = onToggleAutoSync,
                            colors = calmSwitchColors()
                        )
                    }
                }
            }
        }

        // 6. Clean 2-Button Footer (Generous width — zero clipped labels, no Sync Router)
        CalmStaggeredEntrance(index = 5) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CalmSoftButton(
                    text = stringResource(R.string.quota_hub_manage_we),
                    tone = p.purple,
                    icon = Lucide.KeyRound,
                    onClick = {
                        lastSyncedSeenInSheet = quota.ispLastSyncedMillis
                        showWeSheet = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 50.dp)
                )
                CalmSoftButton(
                    text = stringResource(R.string.quota_configure),
                    tone = p.blue,
                    icon = Lucide.SlidersHorizontal,
                    onClick = { showEditSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 50.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(92.dp))
    }

    if (showWeSheet) {
        WeIspAccountSheet(
            quota = quota,
            authState = ispAuthState,
            initialLandline = savedWeLandline,
            hasSavedPassword = hasSavedWePassword,
            onConnect = onConnectWeAccount,
            onSubmitCaptcha = onSubmitWeCaptcha,
            onRefreshCaptcha = onRefreshWeCaptcha,
            onDisconnect = onDisconnectIsp,
            onDismiss = {
                showWeSheet = false
                onClearIspAuthState()
            }
        )
    }

    if (showEditSheet) {
        QuotaManualEditSheet(
            quota = quota,
            onSave = { cap, day, used ->
                onSaveQuota(cap, day, used)
                showEditSheet = false
            },
            onReset = {
                onResetQuota()
                showEditSheet = false
            },
            onDismiss = { showEditSheet = false }
        )
    }
}

@Composable
private fun AnimatedHeroQuotaRing(
    remainingFraction: Float,
    percentText: String,
    label: String,
    ringColor: Color
) {
    Box(
        modifier = Modifier.size(104.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 8.dp.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Soft glass inner disc
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = (size.minDimension / 2f) - strokePx - 2.dp.toPx()
            )
            // Background track
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            // Animated remaining arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(ringColor, Color.White.copy(alpha = 0.92f), ringColor)
                ),
                startAngle = -90f,
                sweepAngle = (remainingFraction.coerceIn(0f, 1f) * 360f).coerceAtLeast(8f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CalmLtrText(
                text = percentText,
                style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
                color = Color.White
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HeroGlassTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.White
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BillingStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val p = calm()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(p.cardSoft)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = p.muted,
            maxLines = 2
        )
        Spacer(modifier = Modifier.height(5.dp))
        CalmLtrText(
            text = value,
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold),
            color = accent
        )
    }
}

@Composable
private fun AnimatedDailyBurnChart(
    bars: List<DailyQuotaBar>,
    safeBudgetGb: Double,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    underStart: Color,
    underEnd: Color,
    overStart: Color,
    overEnd: Color,
    budgetLineColor: Color,
    trackColor: Color,
    labelColor: Color,
    todayLabelColor: Color
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(bars) { revealed = true }
    val riseProgress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "dailyBarsRise"
    )

    val maxVal = maxOf(
        bars.maxOfOrNull { it.usedGb } ?: 1.0,
        safeBudgetGb.coerceAtLeast(1.0) * 1.18,
        1.0
    )

    // Keep chronological axis left-to-right so Canvas bars, top values, day labels, and tap targets stay 100% aligned in RTL locales.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Value labels row above bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                bars.forEachIndexed { idx, bar ->
                    val isSelected = idx == selectedIndex
                    Text(
                        text = if (bar.usedGb > 0.05) String.format(Locale.US, "%.1f", bar.usedGb) else "",
                        fontSize = if (isSelected) 10.5.sp else 9.5.sp,
                        fontWeight = if (bar.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (bar.usedGb > safeBudgetGb && safeBudgetGb > 0.0) overEnd else labelColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            // Interactive bar area with dashed Safe Budget overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = bars.size.coerceAtLeast(1)
                    val slotW = size.width / count
                    val barW = (slotW * 0.48f).coerceIn(16f, 44f)
                    val radius = CornerRadius(barW / 2f, barW / 2f)

                    bars.forEachIndexed { idx, bar ->
                        val cx = slotW * idx + slotW / 2f
                        val left = cx - barW / 2f
                        val isSelected = idx == selectedIndex

                        // Background track capsule
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(left, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = radius
                        )
                        if (bar.usedGb > 0.01) {
                            val frac = (bar.usedGb / maxVal).toFloat().coerceIn(0.08f, 1f) * riseProgress
                            val h = (size.height * frac).coerceAtLeast(6f)
                            val isOver = safeBudgetGb > 0.0 && bar.usedGb > safeBudgetGb
                            val brush = Brush.verticalGradient(
                                colors = if (isOver) listOf(overStart, overEnd) else listOf(underStart, underEnd),
                                startY = size.height - h,
                                endY = size.height
                            )
                            drawRoundRect(
                                brush = brush,
                                topLeft = Offset(left, size.height - h),
                                size = Size(barW, h),
                                cornerRadius = radius
                            )
                            if (isSelected) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.45f),
                                    topLeft = Offset(left, size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = radius,
                                    style = Stroke(width = 3f)
                                )
                            }
                        }
                    }

                    // Dashed Safe Daily Budget line
                    if (safeBudgetGb > 0.0 && safeBudgetGb <= maxVal) {
                        val y = size.height * (1f - (safeBudgetGb / maxVal).toFloat().coerceIn(0.05f, 0.95f))
                        drawLine(
                            color = budgetLineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 3.2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 9f), 0f)
                        )
                    }
                }

                // Invisible equal touch columns for tap-to-inspect each day
                Row(modifier = Modifier.fillMaxSize()) {
                    bars.forEachIndexed { idx, _ ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelectIndex(idx) }
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                bars.forEachIndexed { idx, bar ->
                    val isSelected = idx == selectedIndex
                    Text(
                        text = if (bar.isToday) stringResource(R.string.quota_hub_burn_today) else bar.shortLabel,
                        fontSize = 10.sp,
                        fontWeight = if (bar.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (bar.isToday || isSelected) todayLabelColor else labelColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuotaManualEditSheet(
    quota: QuotaState,
    onSave: (Double, Int, Double?) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = calm()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var capInput by remember(quota.monthlyCapGb) { mutableStateOf(quota.monthlyCapGb.toInt().toString()) }
    var renewalDay by remember(quota.renewalDayOfMonth) { mutableIntStateOf(quota.renewalDayOfMonth) }
    var usedInput by remember(quota.consumedGb) {
        mutableStateOf(String.format(Locale.US, "%.1f", quota.consumedGb))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                        icon = Lucide.CalendarDays,
                        tone = p.green,
                        size = 40.dp,
                        corner = 13.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.quota_sheet_title),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.quota_sheet_subtitle),
                            fontSize = 11.5.sp,
                            color = p.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                CalmPill(
                    text = stringResource(R.string.quota_day_badge, renewalDay),
                    tone = p.blue
                )
            }

            Text(
                text = stringResource(R.string.quota_cap_label),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(140, 200, 250, 400, 600, 1000).forEach { gb ->
                    CalmChip(
                        text = "$gb GB",
                        selected = capInput.toIntOrNull() == gb,
                        onClick = { capInput = gb.toString() }
                    )
                }
            }
            OutlinedTextField(
                value = capInput,
                onValueChange = { capInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text(stringResource(R.string.quota_cap_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Text(
                text = stringResource(R.string.quota_renewal_day_label),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = p.text
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.cardSoft)
                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalmIconBox(
                    icon = Lucide.Minus,
                    tone = p.blue,
                    size = 44.dp,
                    corner = 13.dp,
                    iconSize = 18.dp,
                    onClick = { if (renewalDay > 1) renewalDay-- }
                )
                Text(
                    text = stringResource(R.string.quota_day_badge, renewalDay),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text
                )
                CalmIconBox(
                    icon = Lucide.Plus,
                    tone = p.blue,
                    size = 44.dp,
                    corner = 13.dp,
                    iconSize = 18.dp,
                    onClick = { if (renewalDay < 31) renewalDay++ }
                )
            }

            OutlinedTextField(
                value = usedInput,
                onValueChange = { usedInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text(stringResource(R.string.quota_used_label)) },
                supportingText = { Text(stringResource(R.string.quota_used_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalmSoftButton(
                    text = stringResource(R.string.quota_reset_now),
                    tone = p.danger,
                    icon = Lucide.RefreshCw,
                    onClick = onReset,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val cap = capInput.toDoubleOrNull()?.coerceAtLeast(1.0) ?: quota.monthlyCapGb
                        val used = usedInput.toDoubleOrNull()
                        onSave(cap, renewalDay, used)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.sageDeep,
                        contentColor = Color.White
                    )
                ) {
                    Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
