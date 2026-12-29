/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.drivers

import com.routercontrol.app.data.drivers.RouterCredentials
import com.routercontrol.app.data.drivers.tplink.TpLinkDriver
import com.routercontrol.app.ui.accesspoints.compactMapLabel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class TpLinkDriverTest {

    @Test
    fun matchesTpLinkFingerprint_detectsRe200AndRe315AndLegacyWebUi() {
        assertTrue(TpLinkDriver.matchesTpLinkFingerprint("<html><title>RE315</title></html>", ""))
        assertTrue(TpLinkDriver.matchesTpLinkFingerprint("<html><title>RE200 Range Extender</title></html>", ""))
        assertTrue(TpLinkDriver.matchesTpLinkFingerprint("location='/webpages/login.html'", ""))
        assertTrue(TpLinkDriver.matchesTpLinkFingerprint("", "tp-link httpd"))
        assertTrue(TpLinkDriver.matchesTpLinkFingerprint("", "", "basic realm=\"re200\""))
        assertFalse(TpLinkDriver.matchesTpLinkFingerprint("<html><title>Generic Camera</title></html>", "nginx"))
    }

    @Test
    fun extractRsaKeyPairAndStokAndRebootResult_parseProperly() {
        val keysJson = """{"success":true,"data":{"password":["aabbccdd1122","10001"],"username":""}}"""
        val pair = TpLinkDriver.extractRsaKeyPair(keysJson, "password")
        assertNotNull(pair)
        assertEquals("aabbccdd1122", pair!!.first)
        assertEquals("10001", pair.second)

        val stokJson = """{"success":true,"data":{"stok":"9f8e7d6c5b4a"}}"""
        assertEquals("9f8e7d6c5b4a", TpLinkDriver.extractLuciStok(stokJson))

        assertTrue(TpLinkDriver.isTpLinkLuciRebootOk("""{"success":true}"""))
        assertTrue(TpLinkDriver.isTpLinkLuciRebootOk("""{"errorcode":"0"}"""))
        assertTrue(TpLinkDriver.isTpLinkLuciRebootOk(""))
        assertFalse(TpLinkDriver.isTpLinkLuciRebootOk("""{"success":false,"errorcode":"timeout"}"""))
        assertFalse(TpLinkDriver.isTpLinkLuciRebootOk("""{"errorcode":"701"}"""))
    }

    @Test
    fun aesAndRsaHelpers_roundTripAccurately() {
        val key = "1234567890123456"
        val iv = "6543210987654321"
        val plain = "operation=reboot"
        val enc = TpLinkDriver.aesCbcEncryptBase64(plain, key, iv)
        assertNotNull(enc)
        assertEquals(plain, TpLinkDriver.aesCbcDecryptBase64(enc!!, key, iv))

        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }
        val kp = kpg.generateKeyPair()
        val pub = kp.public as RSAPublicKey
        val modHex = pub.modulus.toString(16)
        val expHex = pub.publicExponent.toString(16)

        val rsaHex = TpLinkDriver.encryptRsaPkcs1Hex("MySecretPass", modHex, expHex)
        assertNotNull(rsaHex)
        assertTrue(rsaHex!!.length >= 128)

        val chunked = TpLinkDriver.encryptRsaChunkedHex(
            "k=$key&i=$iv&h=0123456789abcdef0123456789abcdef&s=1234567890",
            modHex,
            expHex,
            maxChunkBytes = 53
        )
        assertNotNull(chunked)
        assertTrue(chunked!!.length >= 128)
    }

    @Test
    fun re315MerGdprHelpers_xorHashAndParamParserWorkAccurately() {
        // Verify dictionary-XOR hash produces deterministic non-empty ASCII session token
        val hashed = TpLinkDriver.tpXorEncrypt("RDpbLfCPsJZ7fiv", "MyPass123!")
        assertEquals(15, hashed.length)
        assertEquals(hashed, TpLinkDriver.tpXorEncrypt("RDpbLfCPsJZ7fiv", "MyPass123!"))

        // Verify exact 6-line RE315 `POST /?code=7&asyn=1` HTTP 401 challenge parser (strips leading `00007`)
        val sampleKey = "ikAMDWvt,B,K3,0jfE!M!AVq~Vx7{SB3~"
        val sampleDict = "A".repeat(255)
        val liveBody = "00007\r\n00004\r\n00023\r\n$sampleKey\r\n$sampleDict\r\n00000\r\n"
        val parsedChallenge = TpLinkDriver.parseMerAuthChallenge(liveBody)
        assertEquals(4, parsedChallenge.statusCode)
        assertEquals(23, parsedChallenge.attemptsOrInfo)
        assertEquals(sampleKey, parsedChallenge.challengeKey)
        assertEquals(sampleDict, parsedChallenge.challengeDict)
        assertTrue(parsedChallenge.isConfirmedMer)
        assertFalse(parsedChallenge.isLockedOut)

        // Verify lockout status (`00001`) is detected before attempting login (both full and terse forms)
        val lockedBody = "00007\r\n00001\r\n00010\r\n$sampleKey\r\n$sampleDict\r\n00000\r\n"
        assertTrue(TpLinkDriver.parseMerAuthChallenge(lockedBody).isLockedOut)
        assertTrue(TpLinkDriver.parseMerAuthChallenge("00007\r\n00001\r\n").isLockedOut)

        // Verify non-MER responses (RE200 HTML login page, 403 error page, JSON) are NOT confirmed as MER
        assertFalse(TpLinkDriver.parseMerAuthChallenge("<!DOCTYPE html>\n<html>\n<head>\n<title>RE200</title>\n</head>").isConfirmedMer)
        assertFalse(TpLinkDriver.parseMerAuthChallenge("<html>\n<head>\n<title>403 Forbidden</title>\n</head>").isConfirmedMer)
        assertFalse(TpLinkDriver.parseMerAuthChallenge("403\nForbidden").isConfirmedMer)
        assertFalse(TpLinkDriver.parseMerAuthChallenge("""{"success":false,"errorcode":"701"}""").isConfirmedMer)
        assertFalse(TpLinkDriver.isMerStatusOk("000000"))
        assertTrue(TpLinkDriver.isMerStatusOk("00000\r\n"))

        // Verify two-stage RE315 session ID (`doEncrypt` then `localLoginProxy.auth`)
        val sessionId = TpLinkDriver.computeMerSessionId("MyPass123!", sampleKey, sampleDict)
        assertEquals(sampleKey.length, sessionId.length)
        val expectedStage1 = TpLinkDriver.tpXorEncrypt("MyPass123!", "RDpbLfCPsJZ7fiv")
        assertEquals(
            TpLinkDriver.tpXorEncrypt(sampleKey, expectedStage1, sampleDict),
            sessionId
        )

        // Verify `code=16` `get` response (`ee\r\nnn\r\nseq`) parser
        val sampleNn = "a".repeat(128)
        val parsed = TpLinkDriver.parseMerGdprParams("010001\r\n$sampleNn\r\n987654321\r\n")
        assertNotNull(parsed)
        assertEquals("010001", parsed!!.first)
        assertEquals(sampleNn, parsed.second)
        assertEquals(987654321L, parsed.third)

        // Verify optional `00000` status prefix is skipped cleanly
        val parsedWithPrefix = TpLinkDriver.parseMerGdprParams("00000\r\n010001\r\n$sampleNn\r\n42\r\n")
        assertNotNull(parsedWithPrefix)
        assertEquals(42L, parsedWithPrefix!!.third)

        // Verify RE315 JS markers detected by fingerprint
        assertTrue(TpLinkDriver.matchesTpLinkFingerprint("<script src='js/libs/tpEncrypt.min.js'></script>", ""))
    }

    private inline fun withMockHttpServer(
        crossinline handler: (pathAndQuery: String, requestBody: String) -> Pair<Int, String>,
        block: (baseUrl: String) -> Unit
    ) {
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val running = AtomicBoolean(true)
        val worker = thread(isDaemon = true) {
            while (running.get()) {
                val socket = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                socket.use { sock ->
                    val input = BufferedInputStream(sock.getInputStream())
                    val headerBuf = StringBuilder()
                    var cur: Int
                    while (input.read().also { cur = it } != -1) {
                        headerBuf.append(cur.toChar())
                        if (headerBuf.endsWith("\r\n\r\n")) break
                    }
                    val headers = headerBuf.toString()
                    if (headers.isBlank()) return@use
                    val requestLine = headers.lineSequence().firstOrNull().orEmpty()
                    val path = requestLine.split(' ').getOrNull(1).orEmpty()
                    val contentLength = Regex("""Content-Length:\s*(\d+)""", RegexOption.IGNORE_CASE)
                        .find(headers)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    val bodyBytes = ByteArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = input.read(bodyBytes, read, contentLength - read)
                        if (n <= 0) break
                        read += n
                    }
                    val reqBody = String(bodyBytes, 0, read, Charsets.UTF_8)
                    val (code, respBody) = handler(path, reqBody)
                    val respBytes = respBody.toByteArray(Charsets.UTF_8)
                    val reason = when (code) {
                        200 -> "OK"
                        401 -> "Unauthorized"
                        403 -> "Forbidden"
                        else -> "Not Found"
                    }
                    val responseHeader =
                        "HTTP/1.1 $code $reason\r\n" +
                            "Content-Type: text/plain; charset=utf-8\r\n" +
                            "Content-Length: ${respBytes.size}\r\n" +
                            "Connection: close\r\n\r\n"
                    val out = sock.getOutputStream()
                    out.write(responseHeader.toByteArray(Charsets.US_ASCII))
                    out.write(respBytes)
                    out.flush()
                }
            }
        }
        try {
            block("http://127.0.0.1:${server.localPort}")
        } finally {
            running.set(false)
            runCatching { server.close() }
            worker.join(1000)
        }
    }

    @Test
    fun login_re200HtmlOr403OnMerEndpoint_fallsThroughToLuciSuccessfully() = runBlocking {
        val kpg = KeyPairGenerator.getInstance("RSA").apply { initialize(512) }
        val pub = kpg.generateKeyPair().public as RSAPublicKey
        val modHex = pub.modulus.toString(16)
        val expHex = pub.publicExponent.toString(16)

        for ((merStatus, merBody) in listOf(
            200 to "<!DOCTYPE html>\n<html>\n<head><title>RE200</title></head>\n<body>Login</body></html>",
            403 to "<html>\n<head>\n<title>403 Forbidden</title>\n</head></html>"
        )) {
            val hitPaths = CopyOnWriteArrayList<String>()
            withMockHttpServer(
                handler = { uri, reqBody ->
                    hitPaths.add("$uri|$reqBody")
                    when {
                        uri.startsWith("/?code=16") || uri.startsWith("/?code=7") -> merStatus to merBody
                        uri.contains("form=login") && reqBody.contains("operation=read") ->
                            200 to """{"success":true,"data":{"password":["$modHex","$expHex"],"username":""}}"""
                        uri.contains("form=login") && reqBody.contains("operation=login") ->
                            200 to """{"success":true,"data":{"stok":"re200stok123"}}"""
                        else -> 404 to ""
                    }
                }
            ) { baseUrl ->
                val res = TpLinkDriver().login(RouterCredentials(baseUrl, "admin", "Secret123"))
                assertTrue("Expected RE200 LuCI login success for MER HTTP $merStatus, got: ${res.message}", res.success)
                assertTrue(res.message.contains("LuCI", ignoreCase = true))
                assertFalse(
                    "Should never send MER auth attempt (code=7&asyn=0) to RE200",
                    hitPaths.any { it.startsWith("/?code=7&asyn=0") }
                )
            }
        }
    }

    @Test
    fun login_confirmedRe315MerRejectionOrLockout_stopsWithoutProbingLuci() = runBlocking {
        val sampleKey = "ikAMDWvt,B,K3,0jfE!M!AVq~Vx7{SB3~"
        val sampleDict = "A".repeat(255)

        // Case 1: RE315 rejects password on `code=7&asyn=0`
        val rejectPaths = CopyOnWriteArrayList<String>()
        withMockHttpServer(
            handler = { uri, _ ->
                rejectPaths.add(uri)
                when {
                    uri.startsWith("/?code=16") -> 404 to ""
                    uri.startsWith("/?code=7&asyn=1") ->
                        401 to "00007\r\n00004\r\n00023\r\n$sampleKey\r\n$sampleDict\r\n00000\r\n"
                    uri.startsWith("/?code=7&asyn=0") ->
                        401 to "00007\r\n00004\r\n00022\r\n$sampleKey\r\n$sampleDict\r\n00000\r\n"
                    else -> 404 to ""
                }
            }
        ) { baseUrl ->
            val res = TpLinkDriver().login(RouterCredentials(baseUrl, "admin", "WrongPass"))
            assertFalse(res.success)
            assertTrue(res.message.contains("MER auth rejected", ignoreCase = true))
            assertFalse(rejectPaths.any { it.contains("/cgi-bin/luci") })
        }

        // Case 2: RE315 reports lockout on `code=7&asyn=1`
        val lockedPaths = CopyOnWriteArrayList<String>()
        withMockHttpServer(
            handler = { uri, _ ->
                lockedPaths.add(uri)
                when {
                    uri.startsWith("/?code=16") -> 404 to ""
                    uri.startsWith("/?code=7&asyn=1") ->
                        401 to "00007\r\n00001\r\n00010\r\n$sampleKey\r\n$sampleDict\r\n00000\r\n"
                    else -> 404 to ""
                }
            }
        ) { baseUrl ->
            val res = TpLinkDriver().login(RouterCredentials(baseUrl, "admin", "AnyPass"))
            assertFalse(res.success)
            assertTrue(res.message.contains("locked for 2 hours", ignoreCase = true))
            assertFalse(lockedPaths.any { it.startsWith("/?code=7&asyn=0") })
            assertFalse(lockedPaths.any { it.contains("/cgi-bin/luci") })
        }
    }

    @Test
    fun compactMapLabel_formatsAccessPointNamesCleanly() {
        assertEquals("Corridor", compactMapLabel("Access Point Corridor"))
        assertEquals("Living Room", compactMapLabel("AP Living Room"))
        assertEquals("TP-Link .12", compactMapLabel("TP-Link (192.168.100.12)"))
        assertEquals("RE315", compactMapLabel("RE315"))
        assertEquals("Access Point", compactMapLabel("Access Point"))
        assertEquals("AP", compactMapLabel("   "))
    }
}
