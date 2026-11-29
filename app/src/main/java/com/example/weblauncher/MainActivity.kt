package com.example.weblauncher

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.*
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

data class MenuItem(val title: String, val url: String)

class MainActivity : Activity() {

    companion object {
        // ===== ATUR MENU DI SINI =====
        // Item pertama otomatis dibuka saat aplikasi dijalankan.
        // URL boleh dari website mana saja, menu tetap tampil sama.
        val MENU = listOf(
            MenuItem("Beranda", "https://www.example.com"),
            MenuItem("Produk", "https://www.example.com/produk"),
            MenuItem("Berita", "https://www.example.com/berita"),
            MenuItem("Tentang", "https://www.example.com/tentang"),
            MenuItem("Kontak", "https://www.example.com/kontak"),
            // MenuItem("YouTube", "https://www.youtube.com/@channelkamu"),
        )

        const val APP_TITLE = "Enjoyday"   // judul di atas menu
        const val SIDEBAR_WIDTH_DP = 220
        const val ACCENT = 0xFF3B82F6.toInt()  // warna item aktif

        // true  = remote menggerakkan kursor seperti mouse
        // false = navigasi D-pad biasa
        const val USE_CURSOR = true

        // ===== VIDEO =====
        // true = begitu video mulai diputar, otomatis layar penuh (sidebar & kursor disembunyikan)
        const val AUTO_FULLSCREEN_VIDEO = true

        // ===== PEMBLOKIR IKLAN =====
        const val BLOCK_ADS = true             // blokir server iklan & pelacak
        const val BLOCK_POPUPS = true          // blokir pop-up otomatis; tab baru yang aman dibuka di layar yang sama

        // false = pindah halaman ke URL / domain baru DILOLOSKAN (misal website pindah domain).
        //         Yang diblokir hanya domain iklan yang terdaftar.
        // true  = hanya boleh pindah ke domain yang ada di MENU (paling ketat)
        const val BLOCK_EXTERNAL_LINKS = false

        // Tab baru (target="_blank" / window.open) ke domain LAIN hampir selalu iklan,
        // jadi tetap diblokir. Tab baru ke domain yang sama dibuka di layar yang sama.
        const val BLOCK_NEW_TAB_TO_OTHER_DOMAIN = true

        // Domain tambahan yang boleh dibuka walau tidak ada di MENU
        // (misal halaman login atau pembayaran). Subdomain otomatis ikut.
        val EXTRA_ALLOWED_DOMAINS = listOf<String>(
            // "accounts.google.com",
        )
    }

    private lateinit var root: FrameLayout
    private lateinit var sidebar: LinearLayout
    private lateinit var webView: WebView
    private lateinit var cursor: CursorView
    private val menuButtons = mutableListOf<TextView>()

    private var showingError = false
    private var failedUrl: String = MENU.first().url
    private var activeIndex = 0

    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private val policy: NavigationPolicy by lazy {
        NavigationPolicy(
            adHosts = { AdBlocker.currentHosts() },
            allowedDomains = MENU.mapNotNull { NavigationPolicy.hostOf(it.url) } + EXTRA_ALLOWED_DOMAINS,
            blockAds = BLOCK_ADS,
            blockExternalLinks = BLOCK_EXTERNAL_LINKS,
            blockNewTabToOtherDomain = BLOCK_NEW_TAB_TO_OTHER_DOMAIN,
            blockPopups = BLOCK_POPUPS,
        )
    }
    private var lastBlockedToast = 0L

    private val dp get() = resources.displayMetrics.density

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BLOCK_ADS) AdBlocker.init(this)

        root = FrameLayout(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        sidebar = buildSidebar()
        webView = WebView(this)
        content.addView(sidebar, LinearLayout.LayoutParams((SIDEBAR_WIDTH_DP * dp).toInt(), MATCH))
        content.addView(webView, LinearLayout.LayoutParams(0, MATCH, 1f))

        cursor = CursorView(this)
        root.addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(cursor, FrameLayout.LayoutParams(MATCH, MATCH))
        cursor.visibility = if (USE_CURSOR) View.VISIBLE else View.GONE
        setContentView(root)

        setupWebView()

        if (savedInstanceState != null) webView.restoreState(savedInstanceState)
        else openMenu(0)
    }

    // ---------- SIDEBAR MENU ----------

    private fun buildSidebar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0F172A.toInt())
            setPadding((12 * dp).toInt(), (24 * dp).toInt(), (12 * dp).toInt(), (24 * dp).toInt())
        }

        val title = TextView(this).apply {
            text = APP_TITLE
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12 * dp).toInt(), 0, 0, (24 * dp).toInt())
            // Logo play di kiri judul
            val logo = getDrawable(R.drawable.ic_launcher)
            logo?.setBounds(0, 0, (30 * dp).toInt(), (30 * dp).toInt())
            setCompoundDrawables(logo, null, null, null)
            compoundDrawablePadding = (12 * dp).toInt()
        }
        bar.addView(title)

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        MENU.forEachIndexed { i, item ->
            val btn = TextView(this).apply {
                text = item.title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * dp).toInt(), 0, (12 * dp).toInt(), 0)
                isFocusable = true
                isClickable = true
                background = itemBackground()
                setOnClickListener { openMenu(i) }
            }
            val lp = LinearLayout.LayoutParams(MATCH, (52 * dp).toInt())
            lp.bottomMargin = (6 * dp).toInt()
            list.addView(btn, lp)
            menuButtons.add(btn)
        }
        bar.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val hint = TextView(this).apply {
            text = "MENU: sembunyikan / tampilkan"
            setTextColor(0xFF94A3B8.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding((12 * dp).toInt(), (12 * dp).toInt(), 0, 0)
        }
        bar.addView(hint)
        return bar
    }

    private fun itemBackground(): StateListDrawable {
        fun shape(color: Int, strokeColor: Int = Color.TRANSPARENT) = GradientDrawable().apply {
            cornerRadius = 10 * dp
            setColor(color)
            setStroke((2 * dp).toInt(), strokeColor)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(0x33FFFFFF, Color.WHITE))
            addState(intArrayOf(android.R.attr.state_hovered), shape(0x33FFFFFF, Color.WHITE))
            addState(intArrayOf(android.R.attr.state_pressed), shape(0x55FFFFFF))
            addState(intArrayOf(android.R.attr.state_selected), shape(ACCENT))
            addState(intArrayOf(), shape(Color.TRANSPARENT))
        }
    }

    private fun openMenu(i: Int) {
        activeIndex = i
        updateActive(i)
        showingError = false
        webView.loadUrl(MENU[i].url)
    }

    private fun updateActive(index: Int) {
        menuButtons.forEachIndexed { i, b -> b.isSelected = i == index }
    }

    /** Tandai menu yang paling cocok dengan URL yang sedang dibuka. */
    private fun syncActiveWithUrl(url: String) {
        val clean = url.removeSuffix("/")
        val match = MENU.withIndex()
            .filter { clean.startsWith(it.value.url.removeSuffix("/")) }
            .maxByOrNull { it.value.url.length }
        if (match != null) { activeIndex = match.index; updateActive(match.index) }
    }

    private fun toggleSidebar() {
        if (sidebar.visibility == View.VISIBLE) {
            sidebar.visibility = View.GONE
            webView.requestFocus()
        } else {
            sidebar.visibility = View.VISIBLE
            if (!USE_CURSOR) menuButtons.getOrNull(activeIndex)?.requestFocus()
        }
    }

    // ---------- WEBVIEW ----------

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            if (BLOCK_POPUPS) {
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(true)   // agar window.open & target=_blank bisa dicegat
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        // Jembatan dari halaman web: dipanggil saat video mulai diputar
        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun onVideoPlay() = runOnUiThread { enterVideoMode() }
        }, "EnjoydayApp")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                // Tolak: intent:// & market:// (membuka aplikasi lain), domain iklan, domain asing
                if (policy.onNavigate(request.url.toString()) == NavigationPolicy.Result.BLOCK) {
                    notifyBlocked(); return true
                }
                return false
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (policy.shouldBlockResource(request.url.toString(), request.isForMainFrame)) {
                    return AdBlocker.emptyResponse()
                }
                return null
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (BLOCK_ADS && url != null && !url.startsWith("data:")) {
                    view.evaluateJavascript(AdBlocker.HIDE_ADS_JS, null)
                }
                if (AUTO_FULLSCREEN_VIDEO && url != null && !url.startsWith("data:")) {
                    view.evaluateJavascript(VIDEO_FULLSCREEN_JS, null)
                }
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (url != null && !url.startsWith("data:")) {
                    showingError = false
                    syncActiveWithUrl(url)
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    failedUrl = request.url.toString()
                    showError()
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                fullscreenView = view
                fullscreenCallback = callback
                view.setBackgroundColor(Color.BLACK)
                root.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
                // Layar penuh: kursor disembunyikan, remote dikendalikan pemutar video
                cursor.visibility = View.GONE
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            override fun onHideCustomView() = exitFullscreen()

            // Permintaan tab / jendela baru (target="_blank", window.open)
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean,
                                        resultMsg: android.os.Message): Boolean {
                // Pop-up yang muncul sendiri tanpa diklik = hampir pasti iklan
                if (BLOCK_POPUPS && !isUserGesture) { notifyBlocked(); return false }

                // Cara cepat: alamat link yang baru saja diklik
                val hit = view.hitTestResult
                val link = hit.extra
                if (link != null && (hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                            hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)) {
                    openNewTabHere(link)
                    return false
                }

                // Cara lain (window.open): tangkap alamatnya lewat WebView sementara
                val temp = WebView(this@MainActivity)
                temp.webViewClient = object : WebViewClient() {
                    private var handled = false
                    private fun take(v: WebView, url: String?) {
                        if (handled || url.isNullOrEmpty() || url == "about:blank") return
                        handled = true
                        v.stopLoading()
                        openNewTabHere(url)
                        v.post { v.destroy() }
                    }
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                        take(v, r.url.toString()); return true
                    }
                    override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) = take(v, url)
                }
                (resultMsg.obj as WebView.WebViewTransport).webView = temp
                resultMsg.sendToTarget()
                return true
            }
        }
    }

    /** Tab baru tidak dibuka terpisah: jika aman, dimuat di layar yang sama; jika tidak, diblokir. */
    private fun openNewTabHere(url: String) {
        if (policy.onNewWindow(url, webView.url, true) == NavigationPolicy.Result.ALLOW) webView.loadUrl(url)
        else notifyBlocked()
    }

    private fun notifyBlocked() {
        val now = SystemClock.uptimeMillis()
        if (now - lastBlockedToast > 2500) {
            lastBlockedToast = now
            Toast.makeText(this, "Link iklan diblokir", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showError() {
        showingError = true
        val html = """
            <html><body style="background:#111;color:#eee;font-family:sans-serif;
            display:flex;align-items:center;justify-content:center;height:100vh;margin:0;text-align:center">
            <div><h1>Tidak dapat terhubung</h1>
            <p>Periksa koneksi internet TV, lalu tekan <b>OK</b> untuk mencoba lagi,<br>
            atau pilih menu lain.</p></div></body></html>""".trimIndent()
        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }

    private fun exitFullscreen() {
        fullscreenView?.let { root.removeView(it) }
        fullscreenCallback?.onCustomViewHidden()
        fullscreenView = null
        fullscreenCallback = null
        if (USE_CURSOR) cursor.visibility = View.VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Video mulai diputar: sembunyikan sidebar agar video memenuhi layar. */
    private fun enterVideoMode() {
        if (!AUTO_FULLSCREEN_VIDEO) return
        if (sidebar.visibility == View.VISIBLE) sidebar.visibility = View.GONE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /**
     * Disuntikkan ke setiap halaman: saat ada <video> mulai diputar,
     * beri tahu aplikasi lalu minta pemutar masuk layar penuh.
     */
    private val VIDEO_FULLSCREEN_JS = """
        (function(){
          if (window.__enjoydayVideo) return; window.__enjoydayVideo = true;
          document.addEventListener('play', function(e){
            var v = e.target;
            if (!v || v.tagName !== 'VIDEO') return;
            try { if (window.EnjoydayApp) EnjoydayApp.onVideoPlay(); } catch(_) {}
            if (document.fullscreenElement || document.webkitFullscreenElement) return;
            var req = v.requestFullscreen || v.webkitRequestFullscreen || v.webkitEnterFullscreen;
            if (req) { try { var r = req.call(v); if (r && r.catch) r.catch(function(){}); } catch(_) {} }
          }, true);
        })();
    """.trimIndent()

    // ---------- REMOTE ----------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val up = event.action == KeyEvent.ACTION_UP

        if (code == KeyEvent.KEYCODE_BACK) {
            if (up) when {
                fullscreenView != null -> exitFullscreen()
                sidebar.visibility != View.VISIBLE -> toggleSidebar()
                !showingError && webView.canGoBack() -> webView.goBack()
                activeIndex != 0 || showingError -> openMenu(0)   // kembali ke Beranda
                else -> finish()
            }
            return true
        }

        if (code == KeyEvent.KEYCODE_MENU) {
            if (up) toggleSidebar()
            return true
        }

        val isOk = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER ||
                code == KeyEvent.KEYCODE_NUMPAD_ENTER

        // Layar error: OK = coba lagi (kecuali sedang memilih menu di mode D-pad)
        if (showingError && isOk && (USE_CURSOR || webView.hasFocus())) {
            if (up) { showingError = false; webView.loadUrl(failedUrl) }
            return true
        }

        if (!USE_CURSOR || fullscreenView != null) return super.dispatchKeyEvent(event)

        when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (event.action == KeyEvent.ACTION_DOWN) moveCursor(code, event.repeatCount)
                return true
            }
        }
        if (isOk) {
            if (up) clickAtCursor()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun moveCursor(code: Int, repeat: Int) {
        val step = (12f + repeat * 4f).coerceAtMost(48f) * dp
        var dx = 0f; var dy = 0f
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> dy = -step
            KeyEvent.KEYCODE_DPAD_DOWN -> dy = step
            KeyEvent.KEYCODE_DPAD_LEFT -> dx = -step
            KeyEvent.KEYCODE_DPAD_RIGHT -> dx = step
        }
        val w = root.width.toFloat(); val h = root.height.toFloat()
        val nx = cursor.cx + dx; val ny = cursor.cy + dy
        val m = cursor.radius

        // Gulir halaman hanya jika kursor berada di area web dan menyentuh tepi
        val overWeb = cursor.cx >= webView.left
        if (overWeb) {
            var sx = 0f; var sy = 0f
            if (nx > w - m) sx = dx
            if (ny < m || ny > h - m) sy = dy
            if (sx != 0f || sy != 0f) webView.evaluateJavascript(
                "window.scrollBy(${(sx / dp).toInt() * 3}, ${(sy / dp).toInt() * 3});", null)
        }

        cursor.cx = nx.coerceIn(m, w - m)
        cursor.cy = ny.coerceIn(m, h - m)
        cursor.invalidate()
        updateHover()
    }

    /** Sorot item menu yang sedang ditunjuk kursor. */
    private fun updateHover() {
        val r = Rect(); val loc = IntArray(2); val rootLoc = IntArray(2)
        root.getLocationOnScreen(rootLoc)
        menuButtons.forEach { b ->
            b.getLocationOnScreen(loc)
            r.set(loc[0] - rootLoc[0], loc[1] - rootLoc[1],
                loc[0] - rootLoc[0] + b.width, loc[1] - rootLoc[1] + b.height)
            b.isHovered = sidebar.visibility == View.VISIBLE &&
                    r.contains(cursor.cx.toInt(), cursor.cy.toInt())
        }
    }

    private fun clickAtCursor() {
        val t = SystemClock.uptimeMillis()
        val x = cursor.cx; val y = cursor.cy
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val upEv = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0)
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        upEv.source = InputDevice.SOURCE_TOUCHSCREEN
        // Dikirim ke seluruh layar, jadi bisa mengklik menu maupun isi web
        root.dispatchTouchEvent(down)
        root.dispatchTouchEvent(upEv)
        down.recycle(); upEv.recycle()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() { super.onPause(); webView.onPause(); CookieManager.getInstance().flush() }
    override fun onResume() { super.onResume(); webView.onResume() }
    override fun onDestroy() { webView.destroy(); super.onDestroy() }

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
}
