/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.quota

import com.routercontrol.app.domain.model.DailyQuotaBar
import com.routercontrol.app.domain.model.IspQuotaSnapshot
import com.routercontrol.app.domain.model.QuotaHistoryPoint
import com.routercontrol.app.domain.model.QuotaRenewalReadiness
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.QuotaUsageSource
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Offline Monthly Broadband Quota, ISP Account Sync, Cycle Rollover & Burn-Rate Forecaster.
 * Supports direct ISP account synchronization (e.g., WE / Telecom Egypt multi-bundle totals),
 * capped home plans (e.g. 140 / 200 / 250 / 400 / 600 GB),
 * router WAN byte delta accumulation (surviving router reboots),
 * manual baseline calibration, and automatic reset on the renewal day of each month.
 */
class MonthlyQuotaTracker {

    data class CycleBounds(
        val cycleStartMillis: Long,
        val nextRenewalMillis: Long,
        val daysElapsed: Int,
        val daysUntilRenewal: Int
    )

    /**
     * Computes exact cycle start and next renewal timestamps for [renewalDayOfMonth]
     * clamped safely to the last valid day of short months (e.g. Feb 28/29).
     */
    fun computeCycleBounds(
        renewalDayOfMonth: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): CycleBounds {
        val targetDay = renewalDayOfMonth.coerceIn(1, 31)
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }

        fun makeCycleDate(year: Int, month: Int): Calendar = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxDay))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val thisMonthRenewal = makeCycleDate(nowCal.get(Calendar.YEAR), nowCal.get(Calendar.MONTH))
        val cycleStart: Calendar
        val nextRenewal: Calendar
        if (nowMillis >= thisMonthRenewal.timeInMillis) {
            cycleStart = thisMonthRenewal
            val next = (thisMonthRenewal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            nextRenewal = makeCycleDate(next.get(Calendar.YEAR), next.get(Calendar.MONTH))
        } else {
            nextRenewal = thisMonthRenewal
            val prev = (thisMonthRenewal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            cycleStart = makeCycleDate(prev.get(Calendar.YEAR), prev.get(Calendar.MONTH))
        }

        val elapsedDays = (TimeUnit.MILLISECONDS.toDays((nowMillis - cycleStart.timeInMillis).coerceAtLeast(0L)) + 1)
            .toInt()
            .coerceIn(1, 31)
        val daysLeft = ((nextRenewal.timeInMillis - nowMillis).coerceAtLeast(0L) + 86_399_999L)
            .let { TimeUnit.MILLISECONDS.toDays(it).toInt() }
            .coerceIn(0, 31)

        return CycleBounds(
            cycleStartMillis = cycleStart.timeInMillis,
            nextRenewalMillis = nextRenewal.timeInMillis,
            daysElapsed = elapsedDays,
            daysUntilRenewal = daysLeft
        )
    }

    /**
     * Checks whether [nowMillis] has crossed `nextRenewalMillis` and automatically resets
     * `consumedGb` to 0 while archiving the previous cycle total.
     */
    fun rollOverCycleIfDue(
        current: QuotaState,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<QuotaState, Boolean> {
        val bounds = computeCycleBounds(current.renewalDayOfMonth, nowMillis)
        val shouldReset = current.nextRenewalMillis > 0L && nowMillis >= current.nextRenewalMillis
        val updated = if (shouldReset) {
            current.copy(
                archivedLastCycleGb = current.consumedGb,
                consumedGb = 0.0,
                dailyAverageGb = 0.0,
                estimatedDaysRemaining = bounds.daysUntilRenewal.coerceAtLeast(1),
                cycleStartMillis = bounds.cycleStartMillis,
                nextRenewalMillis = bounds.nextRenewalMillis,
                daysUntilRenewal = bounds.daysUntilRenewal
            )
        } else {
            current.copy(
                cycleStartMillis = if (current.cycleStartMillis == 0L) bounds.cycleStartMillis else current.cycleStartMillis,
                nextRenewalMillis = bounds.nextRenewalMillis,
                daysUntilRenewal = bounds.daysUntilRenewal
            )
        }
        return recomputeForecast(updated, bounds.daysElapsed) to shouldReset
    }

    /**
     * Applies an authoritative reading fetched directly from the user's ISP account
     * (e.g. WE / Telecom Egypt `getSubscribedOfferings` + `queryFreeUnit` + `queryBalance`).
     */
    fun applyIspAccountReading(
        current: QuotaState,
        snapshot: IspQuotaSnapshot,
        isArabic: Boolean = false,
        nowMillis: Long = snapshot.syncedAtMillis
    ): QuotaState {
        val totalGb = snapshot.totalGb.coerceAtLeast(1.0)
        val usedGb = snapshot.usedGb.coerceAtLeast(0.0)

        val derivedRenewalDay = if (snapshot.expiresMillis > 0L) {
            Calendar.getInstance().apply { timeInMillis = snapshot.expiresMillis }
                .get(Calendar.DAY_OF_MONTH)
                .coerceIn(1, 31)
        } else {
            current.renewalDayOfMonth.coerceIn(1, 31)
        }

        val fallbackBounds = computeCycleBounds(derivedRenewalDay, nowMillis)
        val nextRenewalMillis = if (snapshot.expiresMillis > 0L) {
            snapshot.expiresMillis
        } else {
            fallbackBounds.nextRenewalMillis
        }
        val cycleStartMillis = if (snapshot.effectiveMillis in 1L until nextRenewalMillis) {
            snapshot.effectiveMillis
        } else {
            fallbackBounds.cycleStartMillis
        }
        val daysLeft = when {
            snapshot.expiresMillis > nowMillis -> {
                ((snapshot.expiresMillis - nowMillis) + 86_399_999L)
                    .let { TimeUnit.MILLISECONDS.toDays(it).toInt() }
                    .coerceIn(0, 60)
            }
            snapshot.expiresMillis > 0L -> 0
            snapshot.remainingDaysHint != null -> snapshot.remainingDaysHint.coerceIn(0, 60)
            else -> fallbackBounds.daysUntilRenewal
        }
        val daysElapsed = (TimeUnit.MILLISECONDS.toDays((nowMillis - cycleStartMillis).coerceAtLeast(0L)) + 1)
            .toInt()
            .coerceIn(1, 31)

        // Archive previous cycle if the ISP renewal date rolled forward past the previous cycle end
        val rolledOverFromIsp = current.nextRenewalMillis > 0L &&
            nextRenewalMillis > current.nextRenewalMillis + TimeUnit.DAYS.toMillis(7) &&
            current.consumedGb > usedGb
        val archivedGb = if (rolledOverFromIsp) current.consumedGb else current.archivedLastCycleGb

        val updated = current.copy(
            monthlyCapGb = totalGb,
            consumedGb = usedGb,
            renewalDayOfMonth = derivedRenewalDay,
            cycleStartMillis = cycleStartMillis,
            nextRenewalMillis = nextRenewalMillis,
            daysUntilRenewal = daysLeft,
            usageSource = QuotaUsageSource.ISP_ACCOUNT,
            lastSyncedMillis = nowMillis,
            archivedLastCycleGb = archivedGb,
            ispProvider = snapshot.provider.name,
            ispPlanName = snapshot.displayPlanName(isArabic),
            ispMaskedNumber = snapshot.maskedNumber,
            ispBalanceEgp = snapshot.balanceEgp,
            ispRenewalCostEgp = snapshot.renewalCostEgp,
            ispPlanSpeedDownMbps = snapshot.planDownMbps,
            ispBundles = snapshot.bundles,
            ispConnected = true,
            ispLastSyncedMillis = nowMillis,
            ispSessionValid = true,
            ispLandlineStatus = snapshot.landlineInfo?.statusLabel ?: current.ispLandlineStatus,
            ispLandlineHasDueBill = snapshot.landlineInfo?.hasUnpaidBill ?: current.ispLandlineHasDueBill,
            ispLandlineMaskedNumber = snapshot.landlineInfo?.maskedNumber ?: current.ispLandlineMaskedNumber
        )
        return recomputeForecast(updated, daysElapsed)
    }

    /**
     * Applies a fresh WAN byte counter sample (`rxBytes + txBytes`) read directly from the router.
     * Handles counter wrap or router reboot cleanly: if the new reading is lower than the last
     * saved snapshot, treats the new reading itself as fresh usage accrued since reboot.
     *
     * When [current] is backed by an active [QuotaUsageSource.ISP_ACCOUNT] and [forceRouterOverride]
     * is `false`, passive background router polling only updates the WAN watermark without
     * overwriting the authoritative ISP reading.
     */
    fun applyRouterWanReading(
        current: QuotaState,
        rxBytes: Long,
        txBytes: Long,
        nowMillis: Long = System.currentTimeMillis(),
        forceRouterOverride: Boolean = false
    ): QuotaState {
        if (!forceRouterOverride && current.usageSource == QuotaUsageSource.ISP_ACCOUNT && current.ispConnected) {
            val safeRx = rxBytes.coerceAtLeast(0L)
            val safeTx = txBytes.coerceAtLeast(0L)
            return if (safeRx > 0L || safeTx > 0L) {
                current.copy(lastRouterRxBytes = safeRx, lastRouterTxBytes = safeTx)
            } else {
                current
            }
        }

        val (rolled, _) = rollOverCycleIfDue(current, nowMillis)
        val totalNow = rxBytes.coerceAtLeast(0L) + txBytes.coerceAtLeast(0L)
        if (totalNow <= 0L) {
            return rolled.copy(
                usageSource = if (rolled.consumedGb > 0.0 && rolled.usageSource == QuotaUsageSource.ROUTER_WAN) {
                    QuotaUsageSource.ROUTER_PLUS_BASELINE
                } else {
                    rolled.usageSource
                }
            )
        }

        val prevTotal = rolled.lastRouterRxBytes.coerceAtLeast(0L) + rolled.lastRouterTxBytes.coerceAtLeast(0L)
        val deltaBytes = when {
            prevTotal <= 0L && rolled.consumedGb <= 0.0 -> totalNow // First sync with empty baseline: seed from router's current traffic counter
            prevTotal <= 0L -> 0L // Manual baseline already set — lock watermark and accumulate deltas forward
            totalNow >= prevTotal -> totalNow - prevTotal
            else -> totalNow // Router rebooted and reset its hardware counter to 0
        }
        val deltaGb = deltaBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val bounds = computeCycleBounds(rolled.renewalDayOfMonth, nowMillis)

        val updated = rolled.copy(
            consumedGb = (rolled.consumedGb + deltaGb).coerceAtLeast(0.0),
            lastRouterRxBytes = rxBytes.coerceAtLeast(0L),
            lastRouterTxBytes = txBytes.coerceAtLeast(0L),
            lastSyncedMillis = nowMillis,
            usageSource = if (rolled.consumedGb > 0.0 && prevTotal == 0L) {
                QuotaUsageSource.ROUTER_PLUS_BASELINE
            } else {
                QuotaUsageSource.ROUTER_WAN
            },
            cycleStartMillis = bounds.cycleStartMillis,
            nextRenewalMillis = bounds.nextRenewalMillis,
            daysUntilRenewal = bounds.daysUntilRenewal
        )
        return recomputeForecast(updated, bounds.daysElapsed)
    }

    /**
     * Backward-compatible helper used by existing callers & unit tests.
     */
    fun updateUsage(
        current: QuotaState,
        additionalGb: Double,
        dayOfCycle: Int = 14
    ): QuotaState {
        val updatedConsumed = (current.consumedGb + additionalGb).coerceAtLeast(0.0)
        val bounds = computeCycleBounds(current.renewalDayOfMonth)
        return recomputeForecast(
            current.copy(
                consumedGb = updatedConsumed,
                cycleStartMillis = bounds.cycleStartMillis,
                nextRenewalMillis = bounds.nextRenewalMillis,
                daysUntilRenewal = bounds.daysUntilRenewal
            ),
            dayOfCycle.coerceIn(1, 31)
        )
    }

    private fun recomputeForecast(state: QuotaState, daysElapsed: Int): QuotaState {
        val safeDays = daysElapsed.coerceIn(1, 31)
        val dailyAvg = if (state.consumedGb <= 0.0) 0.0 else (state.consumedGb / safeDays)
        val remainingGb = (state.monthlyCapGb - state.consumedGb).coerceAtLeast(0.0)
        val estDays = if (dailyAvg <= 0.01) {
            state.daysUntilRenewal.coerceAtLeast(1)
        } else {
            (remainingGb / dailyAvg).roundToInt().coerceIn(0, 365)
        }
        return state.copy(
            dailyAverageGb = dailyAvg,
            estimatedDaysRemaining = estDays
        )
    }

    fun checkThresholdAlert(previousPercent: Float, current: QuotaState): Int? {
        val nowPct = current.usagePercent
        return when {
            current.alertAt90Enabled && previousPercent < 0.90f && nowPct >= 0.90f -> 90
            current.alertAt75Enabled && previousPercent < 0.75f && nowPct >= 0.75f -> 75
            else -> null
        }
    }

    data class QuotaBurnForecast(
        val recentDailyAvgGb: Double,
        val estimatedDaysLeft: Int,
        val daysShortOfRenewal: Int,
        val willLastUntilRenewal: Boolean
    )

    /**
     * Evaluates whether the user's WE account balance covers the upcoming monthly renewal
     * including Egypt's 14% telecom VAT.
     */
    fun evaluateRenewalReadiness(
        balanceEgp: Double?,
        renewalCostExVatEgp: Double?,
        vatRate: Double = EGYPT_VAT_RATE
    ): QuotaRenewalReadiness {
        if (renewalCostExVatEgp == null || renewalCostExVatEgp <= 0.0) {
            return QuotaRenewalReadiness(
                balanceEgp = balanceEgp,
                renewalCostExVatEgp = renewalCostExVatEgp,
                renewalCostIncVatEgp = null,
                shortfallEgp = 0.0,
                isReady = false
            )
        }
        val incVat = round2(renewalCostExVatEgp * (1.0 + vatRate))
        val bal = (balanceEgp ?: 0.0).coerceAtLeast(0.0)
        val shortfall = round2((incVat - bal).coerceAtLeast(0.0))
        return QuotaRenewalReadiness(
            balanceEgp = balanceEgp,
            renewalCostExVatEgp = round2(renewalCostExVatEgp),
            renewalCostIncVatEgp = incVat,
            shortfallEgp = shortfall,
            isReady = balanceEgp != null && shortfall <= 0.01
        )
    }

    /**
     * Aggregates chronological [QuotaHistoryPoint] snapshots into per-day GB burn bars
     * for the last [days] calendar days, handling cycle rollovers cleanly without negative bars.
     */
    fun buildDailyUsageBars(
        snapshots: List<QuotaHistoryPoint>,
        days: Int = 7,
        nowMillis: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault()
    ): List<DailyQuotaBar> {
        val safeDays = days.coerceIn(3, 30)
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = SimpleDateFormat("EEE", locale)

        // Pick the latest snapshot per calendar day
        val latestByDay = LinkedHashMap<String, QuotaHistoryPoint>()
        snapshots.sortedBy { it.timestampMillis }.forEach { pt ->
            latestByDay[pt.dayKey] = pt
        }

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(safeDays - 1))
        }

        // Seed previous day's consumed value from the latest snapshot strictly before our window
        val windowStartKey = dayFmt.format(cal.time)
        var prevConsumed: Double? = snapshots
            .filter { it.dayKey < windowStartKey }
            .maxByOrNull { it.timestampMillis }
            ?.consumedGb

        val todayKey = dayFmt.format(Date(nowMillis))
        val result = ArrayList<DailyQuotaBar>(safeDays)
        for (i in 0 until safeDays) {
            val dKey = dayFmt.format(cal.time)
            val shortLabel = labelFmt.format(cal.time).take(3)
            val daySnap = latestByDay[dKey]
            val used = if (daySnap != null) {
                val delta = when {
                    prevConsumed == null -> {
                        // First recorded day: use intra-day spread if multiple samples exist on this day
                        val sameDay = snapshots.filter { it.dayKey == dKey }.sortedBy { it.timestampMillis }
                        if (sameDay.size >= 2) {
                            (sameDay.last().consumedGb - sameDay.first().consumedGb).coerceAtLeast(0.0)
                        } else {
                            0.0
                        }
                    }
                    daySnap.consumedGb >= prevConsumed -> daySnap.consumedGb - prevConsumed
                    else -> daySnap.consumedGb // Cycle rolled over to a fresh month
                }
                prevConsumed = daySnap.consumedGb
                round2(delta.coerceAtLeast(0.0))
            } else {
                0.0
            }
            result.add(
                DailyQuotaBar(
                    dayKey = dKey,
                    shortLabel = shortLabel,
                    usedGb = used,
                    isToday = dKey == todayKey
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }

    /**
     * Forecasts remaining days based on recent daily burn history (falling back to cycle average).
     */
    fun computeBurnRateForecast(
        state: QuotaState,
        dailyBars: List<DailyQuotaBar>
    ): QuotaBurnForecast {
        val activeDays = dailyBars.filter { it.usedGb > 0.05 }
        val avgBurn = if (activeDays.size >= 2) {
            activeDays.map { it.usedGb }.average()
        } else {
            state.dailyAverageGb
        }
        val remaining = state.remainingGb
        val renewalDays = state.daysUntilRenewal.coerceAtLeast(0)
        if (remaining <= 0.01) {
            return QuotaBurnForecast(
                recentDailyAvgGb = round2(avgBurn),
                estimatedDaysLeft = 0,
                daysShortOfRenewal = renewalDays,
                willLastUntilRenewal = renewalDays == 0
            )
        }
        if (avgBurn <= 0.05) {
            return QuotaBurnForecast(
                recentDailyAvgGb = 0.0,
                estimatedDaysLeft = renewalDays.coerceAtLeast(1),
                daysShortOfRenewal = 0,
                willLastUntilRenewal = true
            )
        }
        val estDays = (remaining / avgBurn).roundToInt().coerceIn(0, 365)
        val shortBy = (renewalDays - estDays).coerceAtLeast(0)
        return QuotaBurnForecast(
            recentDailyAvgGb = round2(avgBurn),
            estimatedDaysLeft = estDays,
            daysShortOfRenewal = shortBy,
            willLastUntilRenewal = shortBy == 0
        )
    }

    companion object {
        const val EGYPT_VAT_RATE = 0.14

        fun formatDayKey(timestampMillis: Long = System.currentTimeMillis()): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMillis))

        private fun round2(v: Double): Double = round(v * 100.0) / 100.0
    }
}
