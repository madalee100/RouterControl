package com.routercontrol.app.drivers

import com.routercontrol.app.data.drivers.RouterHttpClientFactory
import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanTrustTest {
    @Test
    fun lanPeersAreLenient() {
        assertTrue(RouterHttpClientFactory.isLanPeer(InetAddress.getByName("192.168.1.1")))
        assertTrue(RouterHttpClientFactory.isLanPeer(InetAddress.getByName("10.0.0.1")))
        assertTrue(RouterHttpClientFactory.isLanPeer(InetAddress.getByName("172.16.5.5")))
        assertTrue(RouterHttpClientFactory.isLanPeer(InetAddress.getByName("127.0.0.1")))
    }

    @Test
    fun publicPeersRequireValidCertificates() {
        assertFalse(RouterHttpClientFactory.isLanPeer(InetAddress.getByName("8.8.8.8")))
        assertFalse(RouterHttpClientFactory.isLanPeer(InetAddress.getByName("104.16.1.1")))
        assertFalse(RouterHttpClientFactory.isLanPeer(InetAddress.getByName("100.64.0.1")))
        assertFalse(RouterHttpClientFactory.isLanPeer(null))
    }
}
