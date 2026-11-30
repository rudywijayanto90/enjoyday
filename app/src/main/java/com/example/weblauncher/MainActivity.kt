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
        // ===== ALAMAT WEBSITE =====
        // Alamat bawaan. Bisa diganti langsung dari TV lewat menu Pengaturan.
        // Kosongkan ("") agar layar Pengaturan muncul saat aplikasi pertama kali dibuka.
        const val DEFAULT_URL = ""

        // ===== menu =====
        // Menu tetap: hanya Beranda. Menu lain DIAMBIL OTOMATIS dari navigasi website
        // setiap kali Beranda dimuat, lalu disimpan (tetap stabil saat pindah halaman).
        // Path ("/film") digabung dengan alamat dari Pengaturan; URL penuh dibiarkan.
        val FIXED_MENU = listOf(
            MenuItem("Beranda", "/"),
        )
        const val AUTO_MENU = true

        const val APP_TITLE = "Enjoyday"   // judul di atas menu
        const val SIDEBAR_WIDTH_DP = 220
        const val ACCENT = 0xFF3B82F6.toInt()  // warna item aktif

        // false = navigasi FOKUS (disarankan): tombol arah melompat ke link/gambar/tombol terdekat
        // true  = mulai dengan mode kursor seperti mouse
        // Di TV, TAHAN tombol OK ±1 detik untuk berpindah antara mode fokus dan mode kursor.
        const val USE_CURSOR = false

        // ===== VIDEO =====
        // true = begitu video mulai diputar, otomatis layar penuh (sidebar & kursor disembunyikan)
        const val AUTO_FULLSCREEN_VIDEO = true

        // ===== PEMBLOKIR IKLAN =====
        const val BLOCK_ADS = true             // blokir server iklan & pelacak
        const val BLOCK_POPUPS = true          // blokir pop-up otomatis; tab baru yang aman dibuka di layar yang sama

        // false = pindah halaman ke URL / domain baru DILOLOSKAN (misal website pindah domain).
        //         Yang diblokir hanya domain iklan yang terdaftar.
        // true  = hanya boleh pindah ke domain yang ada di menu (paling ketat)
        const val BLOCK_EXTERNAL_LINKS = false

        // Tab baru (target="_blank" / window.open) ke domain LAIN hampir selalu iklan,
        // jadi tetap diblokir. Tab baru ke domain yang sama dibuka di layar yang sama.
        const val BLOCK_NEW_TAB_TO_OTHER_DOMAIN = true

        // Domain tambahan yang boleh dibuka walau tidak ada di menu
        // (misal halaman login atau pembayaran). Subdomain otomatis ikut.
        val EXTRA_ALLOWED_DOMAINS = listOf<String>(
            // "accounts.google.com",
        )
    }

    private lateinit var root: FrameLayout
    private lateinit var sidebar: LinearLayout
    private lateinit var webView: WebView
    private lateinit var cursor: CursorView
    private lateinit var tapFlash: TapFlashView
    private val menuButtons = mutableListOf<TextView>()

    private var showingError = false
    private var failedUrl: String = ""
    private var activeIndex = 0

    private var menu: List<MenuItem> = FIXED_MENU
    private lateinit var menuList: LinearLayout

    private lateinit var store: SettingsStore
    private lateinit var settingsPanel: SettingsPanel
    private lateinit var settingsButton: TextView
    private var baseUrl: String? = null
    private val settingsOpen get() = settingsPanel.visibility == View.VISIBLE

    private fun urlFor(item: MenuItem) = NavigationPolicy.joinUrl(baseUrl ?: "", item.url)

    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private var policy: NavigationPolicy = buildPolicy()

    private fun buildPolicy() =
        NavigationPolicy(
            adHosts = { AdBlocker.currentHosts() },
            allowedDomains = menu.mapNotNull { NavigationPolicy.hostOf(urlFor(it)) } + EXTRA_ALLOWED_DOMAINS,
            blockAds = BLOCK_ADS,
            blockExternalLinks = BLOCK_EXTERNAL_LINKS,
            blockNewTabToOtherDomain = BLOCK_NEW_TAB_TO_OTHER_DOMAIN,
            blockPopups = BLOCK_POPUPS,
        )
    private var lastBlockedToast = 0L
    private var cursorMode = USE_CURSOR
    private var swallowOkUp = false
    private var webTyping = false   // true saat kolom teks di website sedang aktif

    private val dp get() = resources.displayMetrics.density

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BLOCK_ADS) AdBlocker.init(this)
        store = SettingsStore(this)
        baseUrl = store.url ?: DEFAULT_URL.ifBlank { null }?.let { NavigationPolicy.normalizeUrl(it) }
        menu = FIXED_MENU + (baseUrl?.let { if (AUTO_MENU) store.autoMenu(it) else null } ?: emptyList())
        policy = buildPolicy()

        root = FrameLayout(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        sidebar = buildSidebar()
        webView = WebView(this)
        content.addView(sidebar, LinearLayout.LayoutParams((SIDEBAR_WIDTH_DP * dp).toInt(), MATCH))
        content.addView(webView, LinearLayout.LayoutParams(0, MATCH, 1f))

        cursor = CursorView(this)
        settingsPanel = SettingsPanel(this, store, NavigationPolicy.normalizeUrl(DEFAULT_URL) ?: "") { url -> applyNewUrl(url) }
        settingsPanel.visibility = View.GONE
        root.addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(settingsPanel, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(cursor, FrameLayout.LayoutParams(MATCH, MATCH))
        tapFlash = TapFlashView(this)
        root.addView(tapFlash, FrameLayout.LayoutParams(MATCH, MATCH))
        cursor.visibility = if (cursorMode) View.VISIBLE else View.GONE
        setContentView(root)

        setupWebView()

        webView.requestFocus()
        if (!cursorMode && !store.tipShown) {
            store.tipShown = true
            Toast.makeText(this, "Tips: tombol arah untuk memilih, OK untuk membuka. Tahan OK untuk mode kursor.", Toast.LENGTH_LONG).show()
        }

        when {
            baseUrl == null -> openSettings()                 // pertama kali: minta alamat website
            savedInstanceState != null -> webView.restoreState(savedInstanceState)
            else -> openMenu(0)
        }
    }

    // ---------- PENGATURAN ----------

    private fun requestOpenSettings() {
        val pin = store.pin
        if (pin == null) { openSettings(); return }
        val field = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "PIN"
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Masukkan PIN pengaturan")
            .setView(field)
            .setPositiveButton("Buka") { _, _ ->
                if (field.text.toString() == pin) openSettings()
                else Toast.makeText(this, "PIN salah", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun openSettings() {
        cursor.visibility = View.GONE          // di Pengaturan pakai tombol arah + OK
        settingsPanel.bringToFront()
        settingsPanel.open(baseUrl)
    }

    private fun closeSettings() {
        settingsPanel.visibility = View.GONE
        if (cursorMode) { cursor.visibility = View.VISIBLE; cursor.bringToFront() }
        webView.requestFocus()
    }

    private fun applyNewUrl(url: String) {
        val changed = url != baseUrl
        store.url = url
        baseUrl = url
        menu = FIXED_MENU + (if (AUTO_MENU) store.autoMenu(url) else emptyList())
        activeIndex = 0
        renderMenuButtons()
        policy = buildPolicy()
        closeSettings()
        Toast.makeText(this, "Alamat disimpan: $url", Toast.LENGTH_SHORT).show()
        if (changed) webView.clearHistory()
        openMenu(0)
    }

    // ---------- SIDEBAR menu ----------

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

        menuList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        renderMenuButtons()
        bar.addView(ScrollView(this).apply { addView(menuList) }, LinearLayout.LayoutParams(MATCH, 0, 1f))

        settingsButton = TextView(this).apply {
            text = "⚙  Pengaturan"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * dp).toInt(), 0, (12 * dp).toInt(), 0)
            isFocusable = true
            isClickable = true
            background = itemBackground()
            setOnClickListener { requestOpenSettings() }
            setOnKeyListener(sidebarKeys)
        }
        bar.addView(settingsButton, LinearLayout.LayoutParams(MATCH, (52 * dp).toInt()))

        val hint = TextView(this).apply {
            text = "menu: sembunyikan / tampilkan"
            setTextColor(0xFF94A3B8.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding((12 * dp).toInt(), (12 * dp).toInt(), 0, 0)
        }
        bar.addView(hint)
        return bar
    }

    /** Di sidebar: tombol KANAN kembali ke isi website. */
    private val sidebarKeys = View.OnKeyListener { _, code, ev ->
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT && !cursorMode) {
            if (ev.action == KeyEvent.ACTION_UP) focusWeb()
            true
        } else false
    }

    /** Pindahkan sorotan di halaman. Di tepi kiri (atau bila skrip belum siap) -> buka sidebar. */
    private fun webMove(dir: String) {
        if (!webView.hasFocus()) webView.requestFocus()
        webView.evaluateJavascript("window.__efMove ? window.__efMove('$dir') : 'noscript'") { r ->
            val res = r ?: "noscript"
            when {
                res.contains("edge") -> focusSidebar()
                res.contains("noscript") || res == "null" -> {
                    webView.evaluateJavascript(FocusNav.JS, null)      // suntik ulang lalu tetap bisa ke sidebar
                    if (dir == "left") focusSidebar()
                }
            }
        }
    }

    private fun webActivate() {
        webView.evaluateJavascript("window.__efActivate ? window.__efActivate() : 'noscript'") { r ->
            if (r == null || r.contains("noscript") || r == "null") webView.evaluateJavascript(FocusNav.JS, null)
        }
    }

    private fun focusSidebar() {
        if (cursorMode) return
        sidebar.visibility = View.VISIBLE
        (menuButtons.getOrNull(activeIndex) ?: menuButtons.firstOrNull())?.requestFocus()
    }

    private fun focusWeb() {
        webView.requestFocus()
        webView.evaluateJavascript("window.__efEnter && window.__efEnter();", null)
    }

    /** Sentuhan asli pada posisi tertentu di website (dipakai navigasi fokus). */
    private fun tapWebView(x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val upEv = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0)
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        upEv.source = InputDevice.SOURCE_TOUCHSCREEN
        webView.dispatchTouchEvent(down)
        webView.dispatchTouchEvent(upEv)
        down.recycle(); upEv.recycle()
        // Tampilkan titik yang disentuh (posisi webView dihitung dari tepi layar)
        tapFlash.flash(webView.left + (webView.parent as View).left + x, webView.top + y)
    }

    private fun setCursorMode(on: Boolean) {
        cursorMode = on
        cursor.visibility = if (on) View.VISIBLE else View.GONE
        if (on) cursor.bringToFront() else focusWeb()
        Toast.makeText(this, if (on) "Mode kursor aktif (tahan OK untuk kembali)" else "Mode fokus aktif", Toast.LENGTH_SHORT).show()
    }

    /** Halaman utama website (alamat dasar, atau ke mana ia dialihkan). */
    private fun isHomePage(url: String): Boolean {
        val base = baseUrl ?: return false
        val path = try { java.net.URI(url).path ?: "" } catch (_: Exception) { return false }
        val basePath = try { java.net.URI(base).path ?: "" } catch (_: Exception) { "" }
        val sameSite = NavigationPolicy.rootDomain(NavigationPolicy.hostOf(url)) ==
                NavigationPolicy.rootDomain(NavigationPolicy.hostOf(base))
        // Ikut website yang pindah domain: halaman "/" di domain mana pun saat sedang di Beranda
        val atHome = path.trimEnd('/') == basePath.trimEnd('/')
        return atHome && (sameSite || activeIndex == 0)
    }

    /** Membuat ulang tombol menu di sidebar sesuai daftar menu saat ini. */
    private fun renderMenuButtons() {
        menuList.removeAllViews()
        menuButtons.clear()
        menu.forEachIndexed { i, item ->
            val btn = TextView(this).apply {
                text = item.title
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER_VERTICAL
                setPadding((16 * dp).toInt(), 0, (12 * dp).toInt(), 0)
                isSingleLine = true
                ellipsize = android.text.TextUtils.TruncateAt.END
                isFocusable = true
                isClickable = true
                background = itemBackground()
                setOnClickListener { openMenu(i) }
                setOnKeyListener(sidebarKeys)
            }
            val lp = LinearLayout.LayoutParams(MATCH, (52 * dp).toInt())
            lp.bottomMargin = (6 * dp).toInt()
            menuList.addView(btn, lp)
            menuButtons.add(btn)
        }
        updateActive(activeIndex.coerceAtMost(menu.size - 1))
    }

    /** Hasil baca menu dari website: simpan & tampilkan jika berubah. */
    private fun onAutoMenu(json: String) {
        val base = baseUrl ?: return
        val items = try {
            val arr = org.json.JSONArray(json)
            (0 until minOf(arr.length(), AutoMenu.MAX_ITEMS)).map {
                arr.getJSONObject(it).let { o -> MenuItem(o.getString("title"), o.getString("url")) }
            }
        } catch (_: Exception) { return }
        if (items.isEmpty()) return                       // website tidak punya menu terbaca: biarkan yang lama
        val newMenu = FIXED_MENU + items
        if (newMenu == menu) return
        store.saveAutoMenu(base, items)
        val focusWasInSidebar = menuButtons.any { it.hasFocus() }
        menu = newMenu
        policy = buildPolicy()
        renderMenuButtons()
        webView.url?.let { syncActiveWithUrl(it) }
        if (focusWasInSidebar) menuButtons.getOrNull(activeIndex)?.requestFocus()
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
        if (baseUrl == null) { openSettings(); return }
        webView.loadUrl(urlFor(menu[i]))
    }

    private fun updateActive(index: Int) {
        menuButtons.forEachIndexed { i, b -> b.isSelected = i == index }
    }

    /** Tandai menu yang paling cocok dengan URL yang sedang dibuka. */
    private fun syncActiveWithUrl(url: String) {
        val clean = url.removeSuffix("/")
        val match = menu.withIndex()
            .filter { clean.startsWith(urlFor(it.value).removeSuffix("/")) }
            .maxByOrNull { urlFor(it.value).length }
        if (match != null) { activeIndex = match.index; updateActive(match.index) }
    }

    private fun toggleSidebar() {
        if (sidebar.visibility == View.VISIBLE) {
            sidebar.visibility = View.GONE
            focusWeb()
        } else {
            sidebar.visibility = View.VISIBLE
            if (!cursorMode) menuButtons.getOrNull(activeIndex)?.requestFocus()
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
            @JavascriptInterface
            fun onMenu(json: String) = runOnUiThread { onAutoMenu(json) }
        }, "EnjoydayApp")

        // Jembatan navigasi fokus: sentuhan asli & pindah ke sidebar
        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun tap(fx: Double, fy: Double) = runOnUiThread {
                tapWebView((fx * webView.width).toFloat(), (fy * webView.height).toFloat())
            }
            @JavascriptInterface
            fun edge(dir: String) = runOnUiThread {
                if (dir == "left") focusSidebar()
            }
            @JavascriptInterface
            fun typing(on: Boolean) = runOnUiThread { webTyping = on }
        }, "EnjoydayNav")
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true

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

            override fun onPageCommitVisible(view: WebView, url: String?) {
                if (url != null && !url.startsWith("data:")) view.evaluateJavascript(FocusNav.JS, null)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (url != null && !url.startsWith("data:")) view.evaluateJavascript(FocusNav.JS, null)
                // Di halaman Beranda: baca menu navigasi website untuk sidebar
                if (AUTO_MENU && url != null && isHomePage(url)) view.evaluateJavascript(AutoMenu.JS, null)
                if (BLOCK_ADS && url != null && !url.startsWith("data:")) {
                    view.evaluateJavascript(AdBlocker.HIDE_ADS_JS, null)
                }
                if (AUTO_FULLSCREEN_VIDEO && url != null && !url.startsWith("data:")) {
                    view.evaluateJavascript(VIDEO_FULLSCREEN_JS, null)
                }
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                webTyping = false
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
                view.isFocusable = true
                view.isFocusableInTouchMode = true
                view.requestFocus()
                // Kursor (jika mode kursor aktif) dan tanda sentuhan tetap di atas video
                if (cursorMode) cursor.bringToFront() else cursor.visibility = View.GONE
                tapFlash.bringToFront()
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                Toast.makeText(this@MainActivity,
                    "OK: putar/jeda · Kiri/Kanan: mundur/maju 10 dtk · BACK: keluar", Toast.LENGTH_SHORT).show()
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
        if (cursorMode) cursor.visibility = View.VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /**
     * Putar/jeda video di layar penuh.
     * 1) Jika videonya ada di halaman utama: diputar/dijeda langsung lewat skrip (paling andal).
     * 2) Jika di dalam pemutar tertanam (iframe): sentuh bagian tengah layar, tempat tombol play.
     */
    private fun videoPlayPause(fs: View) {
        webView.evaluateJavascript(VIDEO_CTRL_JS.replace("ACTION", "toggle")) { res ->
            if (res == null || res.contains("none")) tapCenter(fs)
        }
    }

    private fun videoSeek(fs: View, seconds: Int, ev: KeyEvent) {
        webView.evaluateJavascript(VIDEO_CTRL_JS.replace("ACTION", "seek:$seconds")) { res ->
            // Tidak ada akses ke video: teruskan tombol ke pemutar (banyak pemutar memakai panah untuk maju/mundur)
            if (res == null || res.contains("none")) {
                fs.dispatchKeyEvent(KeyEvent(ev.action, ev.keyCode))
                fs.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, ev.keyCode))
            }
        }
    }

    private fun tapCenter(target: View) {
        val x = target.width / 2f
        val y = target.height / 2f
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val upEv = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0)
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        upEv.source = InputDevice.SOURCE_TOUCHSCREEN
        target.dispatchTouchEvent(down)
        target.dispatchTouchEvent(upEv)
        down.recycle(); upEv.recycle()
        tapFlash.flash(x, y)
    }

    /** Skrip kendali video di halaman utama. ACTION = "toggle" atau "seek:<detik>". */
    private val VIDEO_CTRL_JS = """
        (function(){
          var f = document.fullscreenElement || document.webkitFullscreenElement;
          var v = f && (f.tagName === 'VIDEO' ? f : f.querySelector && f.querySelector('video'));
          if (!v) { var all = document.querySelectorAll('video');
            for (var i = 0; i < all.length; i++) { if (!all[i].paused || all[i].currentTime > 0) { v = all[i]; break; } }
            if (!v && all.length === 1) v = all[0]; }
          if (!v) return 'none';
          var a = 'ACTION';
          if (a === 'toggle') { if (v.paused) { var p = v.play(); if (p && p.catch) p.catch(function(){}); return 'play'; } v.pause(); return 'pause'; }
          if (a.indexOf('seek:') === 0) { v.currentTime = Math.max(0, v.currentTime + parseFloat(a.slice(5))); return 'seek'; }
          return 'none';
        })();
    """.trimIndent()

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

        // Layar Pengaturan terbuka: navigasi biasa dengan tombol arah, BACK untuk menutup
        if (settingsOpen) {
            if (code == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) {
                    if (baseUrl == null) finish() else closeSettings()
                }
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        val up = event.action == KeyEvent.ACTION_UP

        // Tahan OK ±1 detik: ganti mode fokus <-> kursor
        val okKey = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
        if (okKey) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount > 0) {
                if (event.repeatCount == 15) { swallowOkUp = true; setCursorMode(!cursorMode) }
                return true
            }
            if (up && swallowOkUp) { swallowOkUp = false; return true }
        }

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
        if (showingError && isOk && (cursorMode || webView.hasFocus())) {
            if (up) { showingError = false; webView.loadUrl(failedUrl.ifEmpty { urlFor(menu[0]) }) }
            return true
        }

        // ----- Layar penuh (mode fokus): kendali video dengan remote -----
        val fs = fullscreenView
        if (fs != null && !cursorMode) {
            when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (up) videoPlayPause(fs)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    if (event.action == KeyEvent.ACTION_DOWN) videoSeek(fs, -10, event)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    if (event.action == KeyEvent.ACTION_DOWN) videoSeek(fs, 10, event)
                    return true
                }
            }
            return super.dispatchKeyEvent(event)
        }

        // ----- Mode fokus: tombol arah & OK ditangani aplikasi, lalu diteruskan ke skrip halaman -----
        if (!cursorMode) {
            val inSidebar = sidebar.visibility == View.VISIBLE && sidebar.hasFocus()
            if (!inSidebar && !webTyping) {
                val dir = when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> "up"
                    KeyEvent.KEYCODE_DPAD_DOWN -> "down"
                    KeyEvent.KEYCODE_DPAD_LEFT -> "left"
                    KeyEvent.KEYCODE_DPAD_RIGHT -> "right"
                    else -> null
                }
                if (dir != null) {
                    if (event.action == KeyEvent.ACTION_DOWN) webMove(dir)
                    return true
                }
                if (isOk) {
                    if (up) webActivate()
                    return true
                }
            }
            return super.dispatchKeyEvent(event)
        }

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
        (menuButtons + settingsButton).forEach { b ->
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
