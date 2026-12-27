/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.quota

import com.routercontrol.app.domain.model.QuotaState
import kotlin.math.roundToInt

/**
 * Offline Monthly Broadband Quota & Burn-Rate Forecaster
 * (tailored for capped home plans such as 140 GB / 250 GB / 400 GB).
 */
class MonthlyQuotaTracker {

    fun updateUsage(
        current: QuotaState,
        additionalGb: Double,
        dayOfCycle: Int = 14
    ): QuotaState {
        val updatedConsumed = (current.consumedGb + additionalGb).coerceAtLeast(0.0)
        val safeDays = dayOfCycle.coerceIn(1, 30)
        val dailyAvg = (updatedConsumed / safeDays).coerceAtLeast(0.1)
        val remainingGb = (current.monthlyCapGb - updatedConsumed).coerceAtLeast(0.0)
        val estDays = (remainingGb / dailyAvg).roundToInt().coerceIn(0, 365)

        return current.copy(
            consumedGb = updatedConsumed,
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
}
