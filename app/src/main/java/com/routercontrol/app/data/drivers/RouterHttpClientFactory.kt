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
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
