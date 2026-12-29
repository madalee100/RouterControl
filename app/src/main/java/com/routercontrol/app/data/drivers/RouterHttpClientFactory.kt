/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.drivers

import android.annotation.SuppressLint
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager

class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()
    private val lock = Any()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            val list = store.getOrPut(url.host) { mutableListOf() }
            cookies.forEach { newCookie ->
                list.removeAll { it.name == newCookie.name }
                list.add(newCookie)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            return store[url.host]?.filter { it.expiresAt >= now }?.toList() ?: emptyList()
        }
    }

    fun clear() {
        synchronized(lock) {
            store.clear()
        }
    }
}

object RouterHttpClientFactory {

    /**
     * Creates an OkHttpClient configured for local router admin panels (cookie sessions,
     * short LAN timeouts, and tolerance for router self-signed local HTTPS certificates).
     */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    fun createLocalRouterClient(timeoutSeconds: Long = 10, useCookieJar: Boolean = true): OkHttpClient {
        // Self-signed certificates are tolerated ONLY for private-LAN peers (routers/APs).
        // Any public / remote-access host (DDNS, workers.dev, ...) goes through the normal
        // system trust store, so credentials can never be sent to a man-in-the-middle.
        val trustManager = LanOnlyLenientTrustManager(systemTrustManager())
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        }
        return OkHttpClient.Builder()
            .cookieJar(if (useCookieJar) InMemoryCookieJar() else CookieJar.NO_COOKIES)
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .hostnameVerifier { hostname, session ->
                if (isPrivateLanHost(hostname)) {
                    true
                } else {
                    HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)
                }
            }
            .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }


    private fun systemTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    /** True only for loopback / RFC1918 / link-local peers (never for public or CGNAT addresses). */
    internal fun isLanPeer(address: InetAddress?): Boolean =
        address != null && (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress)

    /**
     * Validates certificates with the platform trust store, except for LAN peers where
     * router self-signed certificates are accepted.
     */
    @SuppressLint("CustomX509TrustManager")
    private class LanOnlyLenientTrustManager(
        private val delegate: X509TrustManager
    ) : X509ExtendedTrustManager() {
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) {
            if (isLanPeer(socket?.inetAddress)) return
            if (delegate is X509ExtendedTrustManager) delegate.checkServerTrusted(chain, authType, socket)
            else delegate.checkServerTrusted(chain, authType)
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) {
            if (delegate is X509ExtendedTrustManager) delegate.checkServerTrusted(chain, authType, engine)
            else delegate.checkServerTrusted(chain, authType)
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
            delegate.checkServerTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket?) =
            delegate.checkClientTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine?) =
            delegate.checkClientTrusted(chain, authType)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            delegate.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers
    }

    internal fun isPrivateLanHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val clean = host.trim().lowercase()
        if (clean == "localhost" || clean == "127.0.0.1" || clean.endsWith(".local")) return true
        val parts = clean.split(".")
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return when (octets[0]) {
            10 -> true
            192 -> octets[1] == 168
            172 -> octets[1] in 16..31
            else -> false
        }
    }
}
