/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.ui.webview

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.routercontrol.app.R
import com.routercontrol.app.domain.model.RouterAdminWebViewRequest
import com.routercontrol.app.ui.components.CompactButtonPadding
import com.routercontrol.app.ui.components.calm
import org.json.JSONObject
import java.util.Locale

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterAdminWebViewScreen(
    request: RouterAdminWebViewRequest,
    onClose: () -> Unit
) {
    val p = calm()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language.startsWith("ar")
    val context = LocalContext.current

    var currentUrl by remember(request.url) { mutableStateOf(request.url) }
    var progress by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val toggleSchemeUrl: () -> Unit = {
        val next = if (currentUrl.startsWith("https://", ignoreCase = true)) {
            "http://" + currentUrl.removePrefix("https://")
        } else {
            "https://" + currentUrl.removePrefix("http://")
        }
        currentUrl = next
        loadError = null
        webViewRef?.loadUrl(next)
    }

    val injectAutofill: () -> Unit = {
        val userJs = JSONObject.quote(request.username)
        val passJs = JSONObject.quote(request.password)
        val script = """
            (function() {
                var u = $userJs;
                var p = $passJs;
                function setVal(el, val) {
                    if (!el) return;
                    el.focus();
                    el.value = val;
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                }
                var passInputs = Array.from(document.querySelectorAll('input[type="password"]'))
                    .filter(function(el) { return el.offsetParent !== null; });
                if (passInputs.length > 0 && p) {
                    setVal(passInputs[0], p);
                }
                var userSelectors = [
                    'input[name*="user" i]', 'input[id*="user" i]',
                    'input[name*="login" i]', 'input[id*="login" i]',
                    'input[name*="name" i]', 'input[type="text"]'
                ];
                if (u) {
                    for (var i = 0; i < userSelectors.length; i++) {
                        var candidates = Array.from(document.querySelectorAll(userSelectors[i]))
                            .filter(function(el) { return el.offsetParent !== null && el.type !== 'password' && !el.disabled && !el.readOnly; });
                        if (candidates.length > 0) {
                            setVal(candidates[0], u);
                            break;
                        }
                    }
                }
            })();
        """.trimIndent()
        webViewRef?.evaluateJavascript(script, null)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        // Top Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val wv = webViewRef
                            if (wv != null && wv.canGoBack()) {
                                wv.goBack()
                            } else {
                                onClose()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isRtl) Lucide.ArrowRight else Lucide.ArrowLeft,
                            contentDescription = stringResource(R.string.webview_close),
                            tint = p.text,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) request.titleAr else request.titleEn,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = p.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentUrl,
                            style = MaterialTheme.typography.labelMedium,
                            color = p.sageText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        loadError = null
                        webViewRef?.reload()
                    }) {
                        Icon(Lucide.RefreshCw, contentDescription = stringResource(R.string.webview_reload_cd), tint = p.text, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                        }
                    }) {
                        Icon(Lucide.ExternalLink, contentDescription = stringResource(R.string.webview_open_browser), tint = p.text, modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isArabic) request.hintAr else request.hintEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (request.username.isNotBlank() || request.password.isNotBlank()) {
                        Button(
                            onClick = injectAutofill,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = CompactButtonPadding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.sageDeep,
                                contentColor = androidx.compose.ui.graphics.Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Lucide.KeyRound, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.webview_autofill),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = toggleSchemeUrl,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactButtonPadding
                    ) {
                        Icon(Lucide.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (currentUrl.startsWith("https://", true)) "HTTP" else "HTTPS",
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onClose,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = CompactButtonPadding
                    ) {
                        Text(stringResource(R.string.webview_close), maxLines = 1)
                    }
                }
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = p.sageDeep,
                trackColor = p.sageSoft
            )
        }

        loadError?.let { err ->
            Surface(
                color = p.orange.soft,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = p.orange.text,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            loadError = null
                            webViewRef?.loadUrl(currentUrl)
                        },
                        contentPadding = CompactButtonPadding
                    ) {
                        Text(
                            text = stringResource(R.string.webview_retry),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = toggleSchemeUrl,
                        contentPadding = CompactButtonPadding
                    ) {
                        Text(
                            text = if (currentUrl.startsWith("https://", true)) "Try HTTP" else "Try HTTPS",
                            maxLines = 1
                        )
                    }
                }
            }
        }

        var webViewInitError by remember { mutableStateOf<String?>(null) }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val initErr = webViewInitError
            if (initErr != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.webview_open_error),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = initErr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                            }
                        }
                    ) {
                        Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.webview_open_browser))
                    }
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        runCatching {
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.allowContentAccess = false
                                settings.allowFileAccess = false
                                @Suppress("DEPRECATION")
                                settings.allowFileAccessFromFileURLs = false
                                @Suppress("DEPRECATION")
                                settings.allowUniversalAccessFromFileURLs = false

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: android.graphics.Bitmap?
                                    ) {
                                        loadError = null
                                        if (!url.isNullOrBlank()) currentUrl = url
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                    }

                                    override fun onReceivedHttpAuthRequest(
                                        view: WebView?,
                                        handler: HttpAuthHandler?,
                                        host: String?,
                                        realm: String?
                                    ) {
                                        if (isPrivateLanHost(host) && request.username.isNotBlank()) {
                                            handler?.proceed(request.username, request.password)
                                        } else {
                                            super.onReceivedHttpAuthRequest(view, handler, host, realm)
                                        }
                                    }

                                    @SuppressLint("WebViewClientOnReceivedSslError")
                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?
                                    ) {
                                        val host = error?.url?.let { Uri.parse(it).host }
                                        if (isPrivateLanHost(host)) {
                                            handler?.proceed()
                                        } else {
                                            handler?.cancel()
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        req: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (req?.isForMainFrame == true) {
                                            val rawDesc = error?.description?.toString().orEmpty()
                                            loadError = when {
                                                isConnectionDropWebViewError(rawDesc) -> {
                                                    if (isArabic) {
                                                        "انقطع الاتصال بالراوتر — قد يكون يعيد التشغيل الآن أو مشغولاً ($rawDesc)"
                                                    } else {
                                                        "Connection dropped — router may be rebooting or busy ($rawDesc)"
                                                    }
                                                }
                                                rawDesc.isNotBlank() -> rawDesc
                                                isArabic -> "تعذر فتح صفحة الراوتر — جرّب إعادة المحاولة أو التبديل بين HTTP و HTTPS"
                                                else -> "Could not load router page — try Retry or switching HTTP/HTTPS"
                                            }
                                        }
                                    }
                                }
                                webViewRef = this
                                loadUrl(request.url)
                            }
                        }.getOrElse { err ->
                            webViewInitError = err.message ?: "WebView unavailable"
                            android.view.View(ctx)
                        }
                    }
                )
            }
        }
    }
}

/**
 * Allows self-signed local router HTTPS certs ONLY on RFC1918 private LAN IPs or localhost.
 * External internet domains are strictly rejected if they present an invalid SSL certificate.
 */
fun isPrivateLanHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val clean = host.trim().lowercase()
    if (clean == "localhost" || clean == "127.0.0.1") return true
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

/**
 * Detects Chromium WebView errors emitted when a local router drops/aborts
 * active TCP/TLS connections (commonly right after triggering a reboot).
 */
fun isConnectionDropWebViewError(description: String?): Boolean {
    if (description.isNullOrBlank()) return false
    val upper = description.uppercase(Locale.ROOT)
    return upper.contains("ERR_CONNECTION_ABORTED") ||
        upper.contains("ERR_CONNECTION_RESET") ||
        upper.contains("ERR_CONNECTION_CLOSED") ||
        upper.contains("ERR_CONNECTION_REFUSED") ||
        upper.contains("ERR_EMPTY_RESPONSE") ||
        upper.contains("ERR_TIMED_OUT")
}
