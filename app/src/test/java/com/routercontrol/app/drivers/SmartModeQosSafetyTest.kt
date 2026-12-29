/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.drivers

import com.routercontrol.app.data.drivers.huawei.WeHuaweiDriver
import com.routercontrol.app.data.drivers.mikrotik.MikroTikDriver
import com.routercontrol.app.data.drivers.openwrt.OpenWrtDriver
import com.routercontrol.app.domain.model.QosEnforcementLevel
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.modes.SmartModesEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartModeQosSafetyTest {

    @Test
    fun `huawei ont qos parser extracts flag policers and rules`() {
        val html = """
            var QosBandLimitFlag = '0';
            new QosSmartEnableInfo("InternetGatewayDevice.QueueManagement", "1", "20000", "100000");
            new QosSmartRateItem("InternetGatewayDevice.QueueManagement.Policer.1", "5000000", "5000000", "1");
            new QosSmartItem("InternetGatewayDevice.QueueManagement.Classification.1", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "1", "", "AA:BB:CC:11:22:33");
        """.trimIndent()

        val snap = WeHuaweiDriver.parseOntQosPage(html)
        assertTrue(snap.schemaRecognized)
        assertTrue(snap.qosEnabled)
        assertFalse(snap.noGlobalCeiling)
        assertEquals(1, snap.policers.size)
        assertEquals("1", snap.policers[0].id)
        assertEquals(5_000_000L, snap.policers[0].peakRateBps)
        assertEquals(1, snap.rules.size)
        assertEquals("AA:BB:CC:11:22:33", snap.rules[0].destMac)

        val probe = WeHuaweiDriver.evaluateOntQosProbe(snap)
        assertTrue(probe.supported)
        assertEquals(QosEnforcementLevel.POLICER_LIMIT, probe.enforcementLevel)
        assertEquals("ok", probe.diagCode)
    }

    @Test
    fun `huawei ont qos probe refuses sleeping user rules`() {
        val html = """
            var QosBandLimitFlag = '0';
            new QosSmartEnableInfo("InternetGatewayDevice.QueueManagement", "0", "20000", "100000");
            new QosSmartItem("InternetGatewayDevice.QueueManagement.Classification.1", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "1", "", "AA:BB:CC:11:22:33");
        """.trimIndent()

        val probe = WeHuaweiDriver.evaluateOntQosProbe(WeHuaweiDriver.parseOntQosPage(html))
        assertFalse(probe.supported)
        assertEquals("sleeping_limit", probe.diagCode)
        assertTrue(probe.hasExistingUserRules)
    }

    @Test
    fun `huawei ont qos probe refuses forcing global qos on`() {
        val html = """
            var QosBandLimitFlag = '0';
            new QosSmartEnableInfo("InternetGatewayDevice.QueueManagement", "0", "0", "0");
        """.trimIndent()

        val probe = WeHuaweiDriver.evaluateOntQosProbe(WeHuaweiDriver.parseOntQosPage(html))
        assertFalse(probe.supported)
        assertEquals("global_qos_off", probe.diagCode)
    }

    @Test
    fun `huawei ont qos probe refuses unrecognized schema`() {
        val probe = WeHuaweiDriver.evaluateOntQosProbe(WeHuaweiDriver.parseOntQosPage("<html>hello</html>"))
        assertFalse(probe.supported)
        assertEquals("unrecognized_schema", probe.diagCode)
    }

    @Test
    fun `huawei ont cap target selector respects exclusions and max rule cap`() {
        val targets = WeHuaweiDriver.selectHuaweiCapTargets(
            mode = SmartModeType.GAME,
            priorityMac = "AA:BB:CC:00:00:01",
            otherDeviceMacs = listOf(
                "AA:BB:CC:00:00:01",
                "aa-bb-cc-00-00-02",
                "AA:BB:CC:00:00:03",
                "AA:BB:CC:00:00:04",
                "AA:BB:CC:00:00:05",
                "AA:BB:CC:00:00:06",
                "AA:BB:CC:00:00:07",
                "INVALID"
            ),
            excludedMacs = setOf("aa:bb:cc:00:00:03"),
            maxRules = 4
        )
        assertEquals(
            listOf(
                "AA:BB:CC:00:00:02",
                "AA:BB:CC:00:00:04",
                "AA:BB:CC:00:00:05",
                "AA:BB:CC:00:00:06"
            ),
            targets
        )
    }

    @Test
    fun `huawei ont write acceptance checks errcode and login redirects`() {
        assertTrue(WeHuaweiDriver.isOntQosWriteAccepted(200, "var ErrCode = 0;"))
        assertTrue(WeHuaweiDriver.isOntQosWriteAccepted(200, ""))
        assertFalse(WeHuaweiDriver.isOntQosWriteAccepted(200, "var ErrCode = 0xf7603001;"))
        assertFalse(WeHuaweiDriver.isOntQosWriteAccepted(200, "<form action='login.cgi'>"))
        assertFalse(WeHuaweiDriver.isOntQosWriteAccepted(403, ""))
    }

    @Test
    fun `openwrt sqm parser and command builder sanitize section names`() {
        val uciOut = """
            sqm.eth1=queue
            sqm.eth1.enabled='1'
            sqm.eth1.qdisc='cake'
            sqm.eth1.script='layer_cake.qos'
            sqm.eth1.iqdisc_opts='besteffort'
        """.trimIndent()
        val sec = OpenWrtDriver.parseOpenWrtSqmSection(uciOut)
        assertEquals("eth1", sec.sectionName)
        assertTrue(sec.enabled)
        assertEquals("cake", sec.qdisc)

        val cmd = OpenWrtDriver.buildOpenWrtModeCommand("eth1; rm -rf /", SmartModeType.GAME)
        assertFalse(cmd.contains(";"))
        assertTrue(cmd.contains("piece_of_cake.qos"))
        assertTrue(cmd.contains("diffserv4"))
    }

    @Test
    fun `mikrotik queue payload tags comment and validates ip`() {
        val (badName, badPayload) = MikroTikDriver.buildMikroTikMoodQueuePayload(SmartModeType.GAME, "not-an-ip", 5)
        assertEquals("", badName)
        assertEquals("", badPayload)

        val (name, payload) = MikroTikDriver.buildMikroTikMoodQueuePayload(SmartModeType.GAME, "192.168.88.25", 5)
        assertEquals("RC-Game-192.168.88.25", name)
        assertTrue(payload.contains(MikroTikDriver.MOOD_QUEUE_COMMENT))
        assertTrue(payload.contains(""""priority":"1/1""""))
    }

    @Test
    fun `smart modes engine auto rollback and bufferbloat grading`() {
        val engine = SmartModesEngine()
        assertFalse(engine.shouldAutoRollbackPing(25, 0.0, 35, 0.0))
        assertTrue(engine.shouldAutoRollbackPing(25, 0.0, 80, 0.0))
        assertTrue(engine.shouldAutoRollbackPing(25, 0.0, 30, 25.0))
        assertEquals("A+", engine.gradeBufferbloat(4))
        assertEquals("B", engine.gradeBufferbloat(25))
        assertEquals("F", engine.gradeBufferbloat(180))
    }
}
