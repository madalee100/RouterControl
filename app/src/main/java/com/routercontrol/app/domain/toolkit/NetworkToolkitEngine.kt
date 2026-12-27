/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.toolkit

import com.routercontrol.app.core.network.OfflineLanScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

data class PingStats(
    val host: String,
    val avgMs: Int,
    val minMs: Int,
    val maxMs: Int,
    val jitterMs: Int,
    val packetLossPercent: Double
)

/**
 * 100% Offline Pro Network Diagnostic Toolkit:
 * Wake-on-LAN (Magic Packet), Ping + Jitter, Common Port Scanner, and Family Safe DNS Presets.
 */
class NetworkToolkitEngine(
    private val scanner: OfflineLanScanner = OfflineLanScanner()
) {

    suspend fun sendWakeOnLan(macAddress: String, broadcastIp: String = "255.255.255.255"): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val packetBytes = buildWolMagicPacket(macAddress)
                val address = InetAddress.getByName(broadcastIp)
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    val packet = DatagramPacket(packetBytes, packetBytes.size, address, 9)
                    socket.send(packet)
                }
            }
        }

    suspend fun runPingTest(host: String, count: Int = 5): PingStats = withContext(Dispatchers.IO) {
        val samples = mutableListOf<Int>()
        var lost = 0
        repeat(count) {
            val ms = scanner.measureTcpLatencyMs(host, 53, 800)
                .takeIf { it > 0 } ?: scanner.measureTcpLatencyMs(host, 80, 800)
            if (ms > 0) samples.add(ms) else lost++
        }
        if (samples.isEmpty()) {
            return@withContext PingStats(host, -1, -1, -1, 0, 100.0)
        }
        val jitter = if (samples.size > 1) {
            samples.zipWithNext { a, b -> abs(a - b) }.average().toInt()
        } else {
            0
        }
        PingStats(
            host = host,
            avgMs = samples.average().toInt(),
            minMs = samples.min(),
            maxMs = samples.max(),
            jitterMs = jitter,
            packetLossPercent = (lost.toDouble() / count.toDouble()) * 100.0
        )
    }

    suspend fun scanCommonPorts(host: String): List<Int> = withContext(Dispatchers.IO) {
        val commonPorts = listOf(21, 22, 23, 53, 80, 139, 443, 445, 554, 1900, 3389, 5353, 7547, 8080, 8443)
        coroutineScope {
            commonPorts.map { port ->
                async { if (scanner.isPortOpen(host, port, 300)) port else null }
            }.awaitAll().filterNotNull().sorted()
        }
    }

    companion object {
        fun buildWolMagicPacket(macAddress: String): ByteArray {
            val clean = macAddress.replace(":", "").replace("-", "").trim()
            require(clean.length == 12) { "Invalid MAC address: $macAddress" }
            val macBytes = ByteArray(6) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            val bytes = ByteArray(6 + 16 * 6)
            for (i in 0 until 6) bytes[i] = 0xFF.toByte()
            for (i in 0 until 16) {
                System.arraycopy(macBytes, 0, bytes, 6 + i * 6, 6)
            }
            return bytes
        }
    }
}
