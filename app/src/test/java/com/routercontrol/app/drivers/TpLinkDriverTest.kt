/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.drivers

import com.routercontrol.app.data.drivers.tplink.TpLinkDriver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey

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
        assertFalse(parsedChallenge.isLockedOut)

        // Verify lockout status (`00001`) is detected before attempting login
        val lockedBody = "00007\r\n00001\r\n00010\r\n$sampleKey\r\n$sampleDict\r\n00000\r\n"
        assertTrue(TpLinkDriver.parseMerAuthChallenge(lockedBody).isLockedOut)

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
}
