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
            expHex
        )
        assertNotNull(chunked)
        assertTrue(chunked!!.length >= 128)
    }
}
