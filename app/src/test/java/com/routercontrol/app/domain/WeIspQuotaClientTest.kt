/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain

import com.routercontrol.app.data.isp.WeIspQuotaClient
import com.routercontrol.app.domain.audit.RouterAuditorEngine
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.IspErrorKind
import com.routercontrol.app.domain.model.IspProviderType
import com.routercontrol.app.domain.model.QuotaHistoryPoint
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.QuotaUsageSource
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.VdslLineStats
import com.routercontrol.app.domain.quota.MonthlyQuotaTracker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class WeIspQuotaClientTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun parseObj(raw: String): JsonObject =
        json.parseToJsonElement(raw) as JsonObject

    @Test
    fun normalizeLandline_handlesArabicDigitsPrefixesAndValidation() {
        assertEquals("0223456789", WeIspQuotaClient.normalizeLandline("02-2345 6789"))
        assertEquals("0223456789", WeIspQuotaClient.normalizeLandline("٠٢٢٣٤٥٦٧٨٩"))
        assertEquals("0223456789", WeIspQuotaClient.normalizeLandline("+20223456789"))
        assertEquals("0223456789", WeIspQuotaClient.normalizeLandline("00200223456789"))
        assertEquals("034567890", WeIspQuotaClient.normalizeLandline("034567890"))

        assertNull(WeIspQuotaClient.normalizeLandline("12345"))
        assertNull(WeIspQuotaClient.normalizeLandline("223456789"))
        assertNull(WeIspQuotaClient.normalizeLandline("0012345678"))
        assertNull(WeIspQuotaClient.normalizeLandline(""))
    }

    @Test
    fun maskLandline_andStripDataUriPrefix_workCorrectly() {
        assertEquals("02****6789", WeIspQuotaClient.maskLandline("0223456789"))
        assertEquals("03***7890", WeIspQuotaClient.maskLandline("034567890"))
        assertEquals("", WeIspQuotaClient.maskLandline(""))

        assertEquals(
            "ABC123==",
            WeIspQuotaClient.stripDataUriPrefix("data:image/jpeg;base64,ABC123==")
        )
        assertEquals("XYZ==", WeIspQuotaClient.stripDataUriPrefix("XYZ=="))
    }

    @Test
    fun parseOfferingsJson_extractsPlanSpeedCostAndDates() {
        val raw = """
            {
              "header": { "retCode": "0" },
              "body": {
                "offeringList": [
                  {
                    "main": true,
                    "offerId": "300100",
                    "mainOfferingId": "300100",
                    "offerArName": "WE Space Super 250GB",
                    "offerEnName": "Super 250 GB",
                    "price": 2600000,
                    "renewable": true,
                    "remainingDaysForRenewal": 12,
                    "subscriptionDate": 1765411200000,
                    "renewalDate": 1768003200000,
                    "property": [
                      { "id": "C_O_DOWNLOAD_RATE_NORMAL", "value": "30720" },
                      { "id": "C_O_UPLOAD_RATE_NORMAL", "value": "3072" }
                    ]
                  },
                  {
                    "main": false,
                    "addOn": true,
                    "offerId": "300999",
                    "price": 600000,
                    "renewable": true,
                    "property": [
                      { "id": "C_O_One_Time_Quota", "value": "Y" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val meta = WeIspQuotaClient.parseOfferingsJson(parseObj(raw))
        assertEquals("300100", meta.mainOfferId)
        assertEquals("WE Space Super 250GB", meta.offerAr)
        assertEquals("Super 250 GB", meta.offerEn)
        assertEquals(30.0, meta.planDownMbps!!, 0.01)
        assertEquals(3.0, meta.planUpMbps!!, 0.01)
        assertEquals(260.0, meta.renewalEgp!!, 0.01) // Excludes one-time add-on
        assertEquals(12, meta.remainingDaysHint)
        assertEquals(1768003200000L, meta.renewsMillis)
    }

    @Test
    fun parseFreeUnitsJson_aggregatesMultiBundle2026SchemaAndIgnoresNonData() {
        val raw = """
            {
              "header": { "retCode": "0" },
              "body": [
                {
                  "offeringName": "Super 250 GB",
                  "freeUnitBeanDetailList": [
                    {
                      "originType": "Main Quota",
                      "offeringName": "Super 250 GB",
                      "initialAmount": "250",
                      "currentAmount": "90.5",
                      "measureUnitName": "GB",
                      "effectiveTime": 1765411200000,
                      "expireTime": 1768003200000
                    },
                    {
                      "originType": "Extra Quota 20GB",
                      "offeringName": "Extra 20 GB",
                      "initialAmount": "20480",
                      "currentAmount": "10240",
                      "measureUnitName": "MB",
                      "effectiveTime": 1766000000000,
                      "expireTime": 1768003200000
                    },
                    {
                      "originType": "Voice Minutes",
                      "initialAmount": "500",
                      "currentAmount": "300",
                      "measureUnitName": "MIN"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val snapshot = WeIspQuotaClient.parseFreeUnitsJson(
            root = parseObj(raw),
            balanceEgp = 45.25,
            maskedNumber = "02****6789",
            nowMillis = 1766966400000L
        )
        assertNotNull(snapshot)
        snapshot!!
        assertEquals(IspProviderType.WE_EGYPT, snapshot.provider)
        assertEquals(2, snapshot.bundles.size)
        assertTrue(snapshot.bundles.first().isMain)
        assertEquals(270.0, snapshot.totalGb, 0.01)
        assertEquals(100.5, snapshot.remainingGb, 0.01)
        assertEquals(169.5, snapshot.usedGb, 0.01)
        assertEquals(45.25, snapshot.balanceEgp!!, 0.01)
        assertEquals("02****6789", snapshot.maskedNumber)
        assertEquals(1768003200000L, snapshot.expiresMillis)
    }

    @Test
    fun parseFreeUnitsJson_supportsLegacyFlatSchemaAndHandlesEmptyBody() {
        val legacy = """
            {
              "header": { "retCode": "0" },
              "body": [
                {
                  "offerName": "WE Super 140GB",
                  "total": 140.0,
                  "remain": 40.0,
                  "used": 100.0,
                  "expireTime": 1768003200000
                }
              ]
            }
        """.trimIndent()

        val snapshot = WeIspQuotaClient.parseFreeUnitsJson(parseObj(legacy))
        assertNotNull(snapshot)
        assertEquals(140.0, snapshot!!.totalGb, 0.01)
        assertEquals(100.0, snapshot.usedGb, 0.01)
        assertEquals(40.0, snapshot.remainingGb, 0.01)

        val empty = """{ "header": { "retCode": "0" }, "body": [] }"""
        assertNull(WeIspQuotaClient.parseFreeUnitsJson(parseObj(empty)))
    }

    @Test
    fun parseBalanceAndClassifyAuthErrors_handleKnownWeCodes() {
        val bal = """
            {
              "header": { "retCode": "0" },
              "body": { "balanceInfo": [ { "totalAmount": 1525000 } ] }
            }
        """.trimIndent()
        assertEquals(152.5, WeIspQuotaClient.parseBalanceJson(parseObj(bal))!!, 0.01)

        val badCreds = parseObj("""{"header":{"retCode":"1","errorNo":"60301023110815001","retMsg":"Invalid"}}""")
        assertEquals(IspErrorKind.BAD_CREDS, WeIspQuotaClient.classifyAuthError(badCreds).first)

        val blocked = parseObj("""{"header":{"retCode":"1","errorNo":"60301023110815002","retMsg":"Locked"}}""")
        assertEquals(IspErrorKind.BLOCKED, WeIspQuotaClient.classifyAuthError(blocked).first)

        val wrongCap = parseObj("""{"header":{"retCode":"1","errorNo":"60301025072100004","retMsg":"Captcha"}}""")
        assertEquals(IspErrorKind.CAPTCHA_WRONG, WeIspQuotaClient.classifyAuthError(wrongCap).first)
    }

    @Test
    fun monthlyQuotaTracker_appliesIspReadingAndProtectsFromPassiveRouterPolling() {
        val tracker = MonthlyQuotaTracker()
        val nowMs = 1766966400000L // Dec 29, 2025
        val expiresMs = nowMs + (10L * 86_400_000L) // +10 days

        val rawUnits = """
            {
              "header": { "retCode": "0" },
              "body": [
                {
                  "offerName": "WE Space Super 250GB",
                  "total": 250.0,
                  "remain": 100.0,
                  "used": 150.0,
                  "effectiveTime": ${nowMs - (20L * 86_400_000L)},
                  "expireTime": $expiresMs
                }
              ]
            }
        """.trimIndent()
        val snap = WeIspQuotaClient.parseFreeUnitsJson(
            root = parseObj(rawUnits),
            balanceEgp = 12.5,
            maskedNumber = "02****6789",
            nowMillis = nowMs
        )!!

        val afterIsp = tracker.applyIspAccountReading(
            current = QuotaState(),
            snapshot = snap,
            isArabic = false,
            nowMillis = nowMs
        )

        assertEquals(QuotaUsageSource.ISP_ACCOUNT, afterIsp.usageSource)
        assertTrue(afterIsp.ispConnected)
        assertTrue(afterIsp.ispSessionValid)
        assertEquals(250.0, afterIsp.monthlyCapGb, 0.01)
        assertEquals(150.0, afterIsp.consumedGb, 0.01)
        assertEquals(100.0, afterIsp.remainingGb, 0.01)
        assertEquals(10, afterIsp.daysUntilRenewal)
        assertEquals(10.0, afterIsp.dailySafeBudgetGb, 0.01)

        // Passive background router polling must NOT overwrite authoritative ISP consumption
        val afterPassiveRouter = tracker.applyRouterWanReading(
            current = afterIsp,
            rxBytes = 5_000_000_000L,
            txBytes = 1_000_000_000L,
            nowMillis = nowMs + 60_000L,
            forceRouterOverride = false
        )
        assertEquals(QuotaUsageSource.ISP_ACCOUNT, afterPassiveRouter.usageSource)
        assertEquals(150.0, afterPassiveRouter.consumedGb, 0.01)
        assertEquals(5_000_000_000L, afterPassiveRouter.lastRouterRxBytes)

        // Explicit user-triggered router sync overrides when forceRouterOverride = true
        val afterExplicitRouter = tracker.applyRouterWanReading(
            current = afterPassiveRouter,
            rxBytes = 6_073_741_824L,
            txBytes = 1_000_000_000L,
            nowMillis = nowMs + 120_000L,
            forceRouterOverride = true
        )
        assertFalse(afterExplicitRouter.usageSource == QuotaUsageSource.ISP_ACCOUNT)
        assertTrue(afterExplicitRouter.consumedGb > 150.0)
    }

    @Test
    fun renewalReadiness_calculatesEgypt14PercentVatAndShortfall() {
        val tracker = MonthlyQuotaTracker()

        val notEnough = tracker.evaluateRenewalReadiness(balanceEgp = 150.0, renewalCostExVatEgp = 260.0)
        assertEquals(296.4, notEnough.renewalCostIncVatEgp!!, 0.01)
        assertEquals(146.4, notEnough.shortfallEgp, 0.01)
        assertFalse(notEnough.isReady)

        val ready = tracker.evaluateRenewalReadiness(balanceEgp = 300.0, renewalCostExVatEgp = 260.0)
        assertEquals(0.0, ready.shortfallEgp, 0.01)
        assertTrue(ready.isReady)

        val unknown = tracker.evaluateRenewalReadiness(balanceEgp = 100.0, renewalCostExVatEgp = null)
        assertNull(unknown.renewalCostIncVatEgp)
        assertFalse(unknown.isReady)
    }

    @Test
    fun dailyUsageBars_andBurnForecast_handleMultiDayDeltasAndRollover() {
        val tracker = MonthlyQuotaTracker()
        val dayMs = 86_400_000L
        val nowMs = 1766966400000L // Dec 29, 2025 00:00 UTC

        val snapshots = listOf(
            QuotaHistoryPoint(nowMs - 3 * dayMs, MonthlyQuotaTracker.formatDayKey(nowMs - 3 * dayMs), 100.0, 250.0, 150.0, "ISP_ACCOUNT"),
            QuotaHistoryPoint(nowMs - 2 * dayMs, MonthlyQuotaTracker.formatDayKey(nowMs - 2 * dayMs), 115.0, 250.0, 135.0, "ISP_ACCOUNT"),
            QuotaHistoryPoint(nowMs - 1 * dayMs, MonthlyQuotaTracker.formatDayKey(nowMs - 1 * dayMs), 135.0, 250.0, 115.0, "ISP_ACCOUNT"),
            QuotaHistoryPoint(nowMs, MonthlyQuotaTracker.formatDayKey(nowMs), 150.0, 250.0, 100.0, "ISP_ACCOUNT")
        )

        val bars = tracker.buildDailyUsageBars(snapshots, days = 7, nowMillis = nowMs, locale = Locale.US)
        assertEquals(7, bars.size)
        assertTrue(bars.last().isToday)
        assertEquals(15.0, bars[4].usedGb, 0.01)
        assertEquals(20.0, bars[5].usedGb, 0.01)
        assertEquals(15.0, bars[6].usedGb, 0.01)

        // 100 GB left at ~16.67 GB/day = ~6 days left, while 10 days remain -> short by 4 days
        val state = QuotaState(monthlyCapGb = 250.0, consumedGb = 150.0, daysUntilRenewal = 10)
        val forecast = tracker.computeBurnRateForecast(state, bars)
        assertFalse(forecast.willLastUntilRenewal)
        assertEquals(6, forecast.estimatedDaysLeft)
        assertEquals(4, forecast.daysShortOfRenewal)
    }

    @Test
    fun parseAssociatedLandlineJson_detectsWeArdyAndDueBill() {
        val activeRaw = """
            {
              "header": { "retCode": "0" },
              "body": {
                "associatedLines": [
                  { "serviceNumber": "FBB223456789", "serviceType": "FBB", "status": "Active" },
                  { "serviceNumber": "0223456789", "serviceType": "FIXED_VOICE", "status": "Active", "unpaidAmount": 0 }
                ]
              }
            }
        """.trimIndent()
        val active = WeIspQuotaClient.parseAssociatedLandlineJson(parseObj(activeRaw), "0223456789")
        assertNotNull(active)
        assertTrue(active!!.isActive)
        assertFalse(active.hasUnpaidBill)
        assertEquals("02****6789", active.maskedNumber)

        val dueRaw = """
            {
              "header": { "retCode": "0" },
              "body": [
                { "msisdn": "0223456789", "lineType": "ARDY", "status": "Suspended", "dueAmount": 120.5 }
              ]
            }
        """.trimIndent()
        val due = WeIspQuotaClient.parseAssociatedLandlineJson(parseObj(dueRaw), "0223456789")
        assertNotNull(due)
        assertFalse(due!!.isActive)
        assertTrue(due.hasUnpaidBill)
    }

    @Test
    fun auditorEngine_flagsWePlanSpeedGapAndPassesHealthyLine() {
        val auditor = RouterAuditorEngine()
        val slowLineConfig = RouterConfigSnapshot(
            wifiEncryption = "WPA2-AES",
            vdslStats = VdslLineStats(11.0, 12.0, 18.0, 9.0, 48.0, 42.0, 2)
        )
        val slowReport = auditor.evaluateAudit(
            config = slowLineConfig,
            openPorts = emptyList(),
            nearbyChannelCounts = emptyMap(),
            dnsBenchmarks = emptyList(),
            ispPlanDownMbps = 70.0
        )
        val gapRec = slowReport.recommendations.firstOrNull { it.id == "isp_plan_speed_gap" }
        assertNotNull(gapRec)
        assertEquals(AuditSeverity.WARNING, gapRec!!.severity)

        val healthyReport = auditor.evaluateAudit(
            config = RouterConfigSnapshot(wifiEncryption = "WPA2-AES"),
            openPorts = emptyList(),
            nearbyChannelCounts = emptyMap(),
            dnsBenchmarks = emptyList(),
            ispPlanDownMbps = 30.0,
            measuredDownMbps = 28.5
        )
        val okRec = healthyReport.recommendations.firstOrNull { it.id == "isp_plan_speed_ok" }
        assertNotNull(okRec)
        assertEquals(AuditSeverity.PASS, okRec!!.severity)
    }
}
