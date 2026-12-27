/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers

import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.data.drivers.generic.GenericRouterDriver
import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.data.drivers.mikrotik.MikroTikDriver
import com.routercontrol.app.data.drivers.openwrt.OpenWrtDriver
import com.routercontrol.app.data.drivers.tplink.TpLinkDriver
import com.routercontrol.app.data.drivers.zte.WeZteDriver
import com.routercontrol.app.domain.model.RouterDriverType

data class DetectedRouter(
    val driver: RouterDriver,
    val useHttps: Boolean,
    val baseUrl: String
)

class RouterDriverRegistry(
    lanScanner: OfflineLanScanner = OfflineLanScanner()
) {
    private val huawei = WeHuaweiDriver(lanScanner)
    private val zte = WeZteDriver(lanScanner)
    private val tplink = TpLinkDriver(lanScanner)
    private val openwrt = OpenWrtDriver(lanScanner)
    private val mikrotik = MikroTikDriver(lanScanner)
    private val generic = GenericRouterDriver(lanScanner)

    private val probeOrder: List<RouterDriver> = listOf(huawei, zte, tplink, openwrt, mikrotik)

    fun getDriver(type: RouterDriverType): RouterDriver = when (type) {
        RouterDriverType.WE_HUAWEI -> huawei
        RouterDriverType.WE_ZTE -> zte
        RouterDriverType.TP_LINK -> tplink
        RouterDriverType.OPENWRT -> openwrt
        RouterDriverType.MIKROTIK -> mikrotik
        RouterDriverType.GENERIC -> generic
        RouterDriverType.AUTO -> generic
    }

    suspend fun autoDetectDriver(baseUrl: String): RouterDriver {
        val cleanHost = baseUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        val preferHttps = baseUrl.startsWith("https://", ignoreCase = true)
        return autoDetect(cleanHost, preferHttps).driver
    }

    /**
     * Probes both HTTP and HTTPS endpoints on the router IP to detect both
     * the vendor driver and whether the router enforces HTTPS.
     */
    suspend fun autoDetect(gatewayHost: String, preferredUseHttps: Boolean = false): DetectedRouter {
        val host = gatewayHost
            .trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
            .ifBlank { "192.168.1.1" }

        val candidates = if (preferredUseHttps) {
            listOf(true to "https://$host", false to "http://$host")
        } else {
            listOf(false to "http://$host", true to "https://$host")
        }

        for ((isHttps, url) in candidates) {
            for (driver in probeOrder) {
                if (driver.probe(url)) {
                    return DetectedRouter(driver = driver, useHttps = isHttps, baseUrl = url)
                }
            }
        }
        val fallbackHttps = preferredUseHttps
        val fallbackUrl = if (fallbackHttps) "https://$host" else "http://$host"
        return DetectedRouter(driver = generic, useHttps = fallbackHttps, baseUrl = fallbackUrl)
    }
}
