/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.toolkit

import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.domain.model.BandwidthSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class PingStats(
    val host: String,
    val avgMs: Int,
    val minMs: Int,
    val maxMs: Int,
    val jitterMs: Int,
    val packetLossPercent: Double
)

data class SpeedTestResult(
    val snapshot: BandwidthSnapshot,
    val success: Boolean,
    val downloadSuccess: Boolean,
    val uploadSuccess: Boolean,
    val serverUsed: String = "",
    val errorMessage: String? = null
)

/**
 * 100% Offline Pro Network Diagnostic Toolkit + strictly ON-DEMAND multi-endpoint Speed Test.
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
        val portsToTry = listOf(443, 53, 80)
        repeat(count) {
            var measured = -1
            for (port in portsToTry) {
                val ms = scanner.measureTcpLatencyMs(host, port, 900)
                if (ms > 0) {
                    measured = ms
                    break
                }
            }
            if (measured > 0) samples.add(measured) else lost++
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

    /**
     * Strictly ON-DEMAND Speed & Latency Test with multi-endpoint fallback and real upload measurement.
     * Never runs automatically in background — zero quota impact unless triggered by the user.
     */
    suspend fun runOnDemandSpeedTest(
        gatewayIp: String,
        onSampleMbps: (Double) -> Unit = {},
        onUploadSampleMbps: (Double) -> Unit = {}
    ): SpeedTestResult = withContext(Dispatchers.IO) {
        val pingStats = runPingTest("1.1.1.1", count = 4)
            .takeIf { it.avgMs > 0 }
            ?: runPingTest("8.8.8.8", count = 4).takeIf { it.avgMs > 0 }
            ?: runPingTest(gatewayIp, count = 4)

        val httpClient = OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        // Ordered download endpoints (max 4–5 MB each to stay lightweight on capped plans)
        val downloadTargets = listOf(
            Triple("Cloudflare", "https://speed.cloudflare.com/__down?bytes=5000000", null),
            Triple("OVH", "https://proof.ovh.net/files/1Mb.dat", null),
            Triple("Hetzner", "https://ash-speed.hetzner.com/100MB.bin", "bytes=0-4194303"),
            Triple("Google CDN", "https://dl.google.com/dl/android/repository/repository2-1.xml", null)
        )

        var measuredDownMbps = 0.0
        var totalDownBytes = 0L
        var serverUsed = ""
        var lastError: String? = null

        for ((name, url, rangeHeader) in downloadTargets) {
            val attempt = runCatching {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) RouterControl/1.6")
                    .header("Cache-Control", "no-cache")
                if (rangeHeader != null) {
                    reqBuilder.header("Range", rangeHeader)
                }
                val startNs = System.nanoTime()
                var lastSampleNs = startNs
                var bytesSinceSample = 0L
                var bytesReadTotal = 0L

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}")
                    }
                    val stream = resp.body?.byteStream() ?: error("Empty response body")
                    val buf = ByteArray(32 * 1024)
                    val maxBytes = 5_000_000L
                    val maxDurationNs = 8_000_000_000L
                    while (bytesReadTotal < maxBytes) {
                        val read = stream.read(buf)
                        if (read == -1) break
                        bytesReadTotal += read
                        bytesSinceSample += read
                        val nowNs = System.nanoTime()
                        val sampleSec = (nowNs - lastSampleNs) / 1_000_000_000.0
                        if (sampleSec >= 0.2) {
                            val instantMbps = (bytesSinceSample * 8.0) / (sampleSec * 1_000_000.0)
                            onSampleMbps(instantMbps)
                            lastSampleNs = nowNs
                            bytesSinceSample = 0L
                        }
                        if (nowNs - startNs >= maxDurationNs) break
                    }
                }
                val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                if (bytesReadTotal < 32 * 1024) error("Payload too small ($bytesReadTotal B)")
                bytesReadTotal to ((bytesReadTotal * 8.0) / (elapsedSec * 1_000_000.0))
            }

            if (attempt.isSuccess) {
                val (bytes, mbps) = attempt.getOrThrow()
                totalDownBytes = bytes
                measuredDownMbps = mbps
                serverUsed = name
                onSampleMbps(measuredDownMbps)
                lastError = null
                break
            } else {
                lastError = "$name: ${attempt.exceptionOrNull()?.message ?: "failed"}"
            }
        }

        // Real upload measurement (lightweight 1 MB payload, with 512 KB fallback)
        var measuredUpMbps = 0.0
        var totalUpBytes = 0L
        var uploadOk = false

        val uploadTargets = listOf(
            "https://speed.cloudflare.com/__up" to 1_000_000,
            "https://httpbin.org/post" to 512_000
        )

        for ((upUrl, payloadSize) in uploadTargets) {
            val attempt = runCatching {
                val payload = ByteArray(payloadSize) { idx -> (idx * 31 + 17).toByte() }
                val body = payload.toRequestBody("application/octet-stream".toMediaType())
                val req = Request.Builder()
                    .url(upUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) RouterControl/1.6")
                    .post(body)
                    .build()
                val startNs = System.nanoTime()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    resp.body?.close()
                }
                val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                payloadSize.toLong() to ((payloadSize * 8.0) / (elapsedSec * 1_000_000.0))
            }
            if (attempt.isSuccess) {
                val (bytes, mbps) = attempt.getOrThrow()
                totalUpBytes = bytes
                measuredUpMbps = mbps
                uploadOk = true
                onUploadSampleMbps(measuredUpMbps)
                break
            }
        }

        val downloadOk = measuredDownMbps > 0.0
        val snapshot = BandwidthSnapshot(
            timestampMillis = System.currentTimeMillis(),
            downloadMbps = measuredDownMbps,
            uploadMbps = measuredUpMbps,
            pingMs = pingStats.avgMs.coerceAtLeast(0),
            jitterMs = pingStats.jitterMs.coerceAtLeast(0),
            packetLossPercent = pingStats.packetLossPercent,
            wanRxBytesTotal = totalDownBytes,
            wanTxBytesTotal = totalUpBytes
        )

        SpeedTestResult(
            snapshot = snapshot,
            success = downloadOk,
            downloadSuccess = downloadOk,
            uploadSuccess = uploadOk,
            serverUsed = serverUsed,
            errorMessage = if (downloadOk) null else (lastError ?: "Check your internet connection")
        )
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
