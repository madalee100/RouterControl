/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers

import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.data.drivers.demo.DemoRouterDriver
import com.routercontrol.app.data.drivers.generic.GenericRouterDriver
import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.data.drivers.mikrotik.MikroTikDriver
import com.routercontrol.app.data.drivers.openwrt.OpenWrtDriver
import com.routercontrol.app.data.drivers.tplink.TpLinkDriver
import com.routercontrol.app.data.drivers.zte.WeZteDriver
import com.routercontrol.app.domain.model.RouterDriverType

class RouterDriverRegistry(
    lanScanner: OfflineLanScanner = OfflineLanScanner()
) {
    private val huawei = WeHuaweiDriver(lanScanner)
    private val zte = WeZteDriver(lanScanner)
    private val tplink = TpLinkDriver(lanScanner)
    private val openwrt = OpenWrtDriver(lanScanner)
    private val mikrotik = MikroTikDriver(lanScanner)
    private val generic = GenericRouterDriver(lanScanner)
    private val demo = DemoRouterDriver()

    private val probeOrder: List<RouterDriver> = listOf(huawei, zte, tplink, openwrt, mikrotik)

    fun getDriver(type: RouterDriverType): RouterDriver = when (type) {
        RouterDriverType.WE_HUAWEI -> huawei
        RouterDriverType.WE_ZTE -> zte
        RouterDriverType.TP_LINK -> tplink
        RouterDriverType.OPENWRT -> openwrt
        RouterDriverType.MIKROTIK -> mikrotik
        RouterDriverType.GENERIC -> generic
        RouterDriverType.DEMO -> demo
        RouterDriverType.AUTO -> generic
    }

    suspend fun autoDetectDriver(baseUrl: String): RouterDriver {
        for (driver in probeOrder) {
            if (driver.probe(baseUrl)) return driver
        }
        return generic
    }
}
