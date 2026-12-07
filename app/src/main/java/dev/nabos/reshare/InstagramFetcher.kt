package dev.nabos.reshare

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class FetchError(message: String) : Exception(message)

object Instagram {
    const val ORIGIN = "https://www.instagram.com"

    fun isLoggedIn(): Boolean =
        CookieManager.getInstance().getCookie(ORIGIN)?.contains("sessionid=") == true

    fun logOut() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
    }

    /**
     * Desktop Chrome user agent with this WebView's real Chrome version: Instagram's logged-out
     * post query is the desktop one, and a version matching the TLS fingerprint looks least odd.
     */
    fun userAgent(context: Context): String {
        val version = Regex("""Chrome/([\d.]+)""")
            .find(android.webkit.WebSettings.getDefaultUserAgent(context))?.groupValues?.get(1)
            ?: "140.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$version Safari/537.36"
    }
}

/**
 * Looks up a post's media through a WebView sitting on instagram.com (see assets/fetch.js).
 * Create and use on the main thread; [webView] must stay attached to a window while fetching.
 */
@SuppressLint("SetJavaScriptEnabled")
class InstagramFetcher(private val context: Context) {
    private var result: CompletableDeferred<String>? = null
    private val script = context.assets.open("fetch.js").bufferedReader().use { it.readText() }

    val webView: WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.userAgentString = Instagram.userAgent(context)
        addJavascriptInterface(Bridge(), "Reshare")
    }

    private inner class Bridge {
        @JavascriptInterface fun done(media: String) { result?.complete(media) }
        @JavascriptInterface fun fail(reason: String) { result?.completeExceptionally(FetchError(reason)) }
    }

    suspend fun fetch(code: String): Post = withContext(Dispatchers.Main) {
        val pending = CompletableDeferred<String>().also { result = it }
        val call = "reshareFetch(${JSONObject.quote(code)}, ${JSONObject.quote(Links.mediaId(code))}, " +
            "${Instagram.isLoggedIn()});"
        webView.webViewClient = object : WebViewClient() {
            private var started = false

            // Never navigate away from Instagram (the JS bridge is exposed to whatever is loaded).
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.host?.endsWith("instagram.com") != true

            override fun onPageFinished(view: WebView, url: String) {
                if (started) return
                started = true
                view.evaluateJavascript(script + "\n" + call, null)
            }
        }
        // A tiny same-origin document to run from; the real work is fetch() calls in the script.
        webView.loadUrl("${Instagram.ORIGIN}/robots.txt")
        val media = try {
            withTimeout(45_000) { pending.await() }
        } catch (e: FetchError) {
            throw FetchError(explain(code, e.message.orEmpty()))
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw FetchError("Instagram didn't answer in time. Check your connection.")
        }
        val post = parsePost(code, JSONObject(media))
        if (post.items.isEmpty()) throw FetchError("This post has no photo or video to share.")
        post
    }

    private fun explain(code: String, reason: String): String = when {
        reason == "login" || Links.isPrivateShortcode(code) || reason.contains("Restricted") ->
            if (Instagram.isLoggedIn()) "Instagram refused this post, even logged in ($reason)."
            else "This post needs an Instagram login. Open Reshare and log in, then share again."
        reason == "empty" ->
            "Instagram returned nothing for this post." +
                if (Instagram.isLoggedIn()) "" else " Logging in (open Reshare) usually fixes this."
        else -> "Instagram: $reason"
    }

    fun destroy() {
        result?.cancel()
        webView.destroy()
    }
}
