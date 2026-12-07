package dev.nabos.reshare

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity

/**
 * Instagram's own login page in a WebView. The session cookie lands in the app-wide
 * CookieManager, which the fetcher's WebView shares, so private posts become reachable.
 * The password goes to Instagram only; the app never sees it.
 */
class LoginActivity : ComponentActivity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = Instagram.userAgent(context)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (Instagram.isLoggedIn() && !url.contains("/accounts/login")) {
                        CookieManager.getInstance().flush()
                        Toast.makeText(context, "Logged in to Instagram", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
            }
        }
        setContentView(web)
        web.loadUrl("${Instagram.ORIGIN}/accounts/login/")
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
