package com.netlify.fit

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebViewAssetLoader
import com.netlify.fit.data.AppScanner
import com.netlify.fit.data.CompatEngine
import com.netlify.fit.data.DeviceScanner
import com.netlify.fit.data.KnownApps
import com.netlify.fit.data.ScanJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Arayüzün tamamı app/src/main/assets/index.html içindedir.
 * Bu sınıf yalnızca WebView'i açar ve telefon bilgisini JS köprüsüyle sayfaya verir.
 */
class MainActivity : ComponentActivity() {

    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val root = FrameLayout(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.netlify_bg))
        }
        web = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        root.addView(web)
        setContentView(root)

        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }

        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        // index.html güvenli https://appassets.androidplatform.net/assets/ adresinden sunulur.
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            // Uygulama dışına çıkan bağlantıları engelle
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.host != WebViewAssetLoader.DEFAULT_DOMAIN
        }
        web.addJavascriptInterface(Bridge(applicationContext, dark), "NetlifyNative")
        web.loadUrl("https://${WebViewAssetLoader.DEFAULT_DOMAIN}/assets/index.html")

        // Geri tuşu: önce sayfadaki açık sheet'i kapat
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("(window.__netlifyBack && window.__netlifyBack()) === true") { r ->
                    if (r != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    override fun onDestroy() {
        web.removeJavascriptInterface("NetlifyNative")
        web.destroy()
        super.onDestroy()
    }

    /** index.html içinden window.NetlifyNative olarak erişilir. */
    inner class Bridge(private val ctx: Context, private val dark: Boolean) {

        @JavascriptInterface
        fun isDark(): Boolean = dark

        /** Telefon bilgisi (hızlı). */
        @JavascriptInterface
        fun getDevice(): String = ScanJson.device(DeviceScanner.scan(ctx)).toString()

        /** Uygulama taramasını başlatır; bitince window.__netlifyOnScan(json) çağrılır. */
        @JavascriptInterface
        fun requestScan() {
            lifecycleScope.launch {
                val json = withContext(Dispatchers.Default) {
                    val device = DeviceScanner.scan(ctx)
                    val known = KnownApps.load(ctx)
                    val apps = AppScanner.scan(ctx)
                    val arr = JSONArray()
                    apps.sortedBy { it.label.lowercase() }
                        .forEach { arr.put(ScanJson.app(it, CompatEngine.evaluate(device, it, known))) }
                    JSONObject().put("device", ScanJson.device(device)).put("apps", arr).toString()
                }
                web.evaluateJavascript("window.__netlifyOnScan(${JSONObject.quote(json)})", null)
            }
        }
    }
}
