/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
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
import javax.net.ssl.TrustManager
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
        val trustLocalCerts = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
        )
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustLocalCerts, SecureRandom())
        }
        return OkHttpClient.Builder()
            .cookieJar(if (useCookieJar) InMemoryCookieJar() else CookieJar.NO_COOKIES)
            .sslSocketFactory(sslContext.socketFactory, trustLocalCerts[0] as X509TrustManager)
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
