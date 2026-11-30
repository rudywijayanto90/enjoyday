package com.example.weblauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Penyimpanan pengaturan di TV (tetap ada walau aplikasi ditutup). */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("enjoyday", Context.MODE_PRIVATE)
    var url: String?
        get() = prefs.getString("url", null)
        set(v) { prefs.edit().apply { if (v == null) remove("url") else putString("url", v) }.apply() }
    /** Menu hasil baca otomatis, disimpan per alamat website. */
    fun autoMenu(base: String): List<MenuItem> {
        val raw = prefs.getString("menu:$base", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { arr.getJSONObject(it).let { o -> MenuItem(o.getString("title"), o.getString("url")) } }
        } catch (_: Exception) { emptyList() }
    }
    fun saveAutoMenu(base: String, items: List<MenuItem>) {
        val arr = org.json.JSONArray()
        items.forEach { arr.put(org.json.JSONObject().put("title", it.title).put("url", it.url)) }
        prefs.edit().putString("menu:$base", arr.toString()).apply()
    }

    var tipShown: Boolean
        get() = prefs.getBoolean("tipShown", false)
        set(v) { prefs.edit().putBoolean("tipShown", v).apply() }
    var pin: String?
        get() = prefs.getString("pin", null)
        set(v) { prefs.edit().apply { if (v == null) remove("pin") else putString("pin", v) }.apply() }
}

/**
 * Layar Pengaturan: alamat website, tes koneksi, simpan, kunci PIN, atur ulang.
 * Dinavigasi dengan tombol arah + OK (kursor disembunyikan saat layar ini terbuka).
 */
class SettingsPanel(
    private val activity: Activity,
    private val store: SettingsStore,
    private val defaultUrl: String,
    private val onSave: (String) -> Unit,
) : ScrollView(activity) {

    private val dp = resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    private val title: TextView
    private val subtitle: TextView
    private val optionsCard: LinearLayout
    private val backHint: TextView
    private val saveButton: TextView
    private val input: EditText
    private val status: TextView
    private val pinSwitch: Switch

    init {
        setBackgroundColor(0xFF0B1120.toInt())
        isFillViewport = true
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(48), px(32), px(48), px(32))
        }
        addView(col)

        title = text("Pengaturan", 28f, Color.WHITE, bold = true)
        col.addView(title)
        subtitle = text("Atur website yang dimuat oleh Enjoyday", 14f, 0xFF94A3B8.toInt()).apply {
            setPadding(0, px(4), 0, px(20))
        }
        col.addView(subtitle)

        // --- Kartu alamat website ---
        val card = card()
        col.addView(card, lp(bottom = 16))
        card.addView(text("Alamat website", 16f, Color.WHITE, bold = true))
        input = EditText(activity).apply {
            setSingleLine()
            hint = "contoh: namawebsite.com"
            setHintTextColor(0xFF94A3B8.toInt())
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_DONE
            background = focusBg(0xFF0B1120.toInt(), 12)
            setPadding(px(16), px(12), px(16), px(12))
            setOnEditorActionListener { _, id, _ ->
                if (id == EditorInfo.IME_ACTION_DONE) { hideKeyboard(); testConnection(); true } else false
            }
        }
        card.addView(input, lp(top = 10))
        card.addView(text("Cukup ketik nama domain. Awalan https:// ditambahkan otomatis.", 13f, 0xFF94A3B8.toInt()), lp(top = 8))

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        card.addView(row, lp(top = 16))
        status = text("Belum dites", 14f, 0xFF94A3B8.toInt())
        row.addView(status, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(button("Tes koneksi", primary = false) { testConnection() })
        saveButton = button("Simpan & muat ulang", primary = true) { save() }
        row.addView(saveButton,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = px(12) })

        // --- Kartu opsi lain ---
        val card2 = card()
        optionsCard = card2
        col.addView(card2, lp())
        val pinRow = optionRow(card2, "Kunci pengaturan dengan PIN", "Agar alamat website tidak diubah orang lain")
        pinSwitch = Switch(activity).apply {
            isFocusable = true
            background = focusBg(Color.TRANSPARENT, 24)
            setPadding(px(8), px(8), px(8), px(8))
            setOnClickListener { onPinToggled(isChecked) }
        }
        pinRow.addView(pinSwitch)

        val resetRow = optionRow(card2, "Kembalikan ke alamat awal", "Memakai alamat bawaan aplikasi")
        resetRow.addView(button("Atur ulang", primary = false) {
            input.setText(defaultUrl.removePrefix("https://"))
            setStatus("Alamat awal dimasukkan. Tekan Simpan untuk memakainya.", 0xFF94A3B8.toInt())
        })

        backHint = text("Tekan BACK untuk menutup pengaturan", 13f, 0xFF94A3B8.toInt())
        col.addView(backHint, lp(top = 16))
    }

    /** Dipanggil setiap kali layar dibuka. */
    fun open(currentUrl: String?) {
        val firstRun = currentUrl == null
        title.text = if (firstRun) "Selamat datang di Enjoyday" else "Pengaturan"
        subtitle.text = if (firstRun) "Masukkan alamat website untuk memulai. Menu akan disusun otomatis dari website."
                        else "Atur website yang dimuat oleh Enjoyday"
        saveButton.text = if (firstRun) "Mulai" else "Simpan & muat ulang"
        optionsCard.visibility = if (firstRun) View.GONE else View.VISIBLE
        backHint.text = if (firstRun) "Tekan BACK untuk keluar" else "Tekan BACK untuk menutup pengaturan"
        input.setText(currentUrl?.removePrefix("https://") ?: "")
        input.setSelection(input.text.length)
        pinSwitch.isChecked = store.pin != null
        setStatus("Belum dites", 0xFF94A3B8.toInt())
        visibility = View.VISIBLE
        input.requestFocus()
    }

    private fun save() {
        val url = NavigationPolicy.normalizeUrl(input.text.toString())
        if (url == null) { setStatus("Alamat tidak valid. Contoh: namawebsite.com", 0xFFFCA5A5.toInt()); return }
        hideKeyboard()
        onSave(url)
    }

    private fun testConnection() {
        val url = NavigationPolicy.normalizeUrl(input.text.toString())
        if (url == null) { setStatus("Alamat tidak valid. Contoh: namawebsite.com", 0xFFFCA5A5.toInt()); return }
        setStatus("Mengecek $url …", 0xFF94A3B8.toInt())
        thread(name = "tes-koneksi") {
            val (ok, msg) = checkUrl(url)
            activity.runOnUiThread { setStatus(msg, if (ok) 0xFF86EFAC.toInt() else 0xFFFCA5A5.toInt()) }
        }
    }

    /** Membuka alamat (mengikuti maksimal 5 pengalihan) dan melaporkan hasilnya. */
    private fun checkUrl(url: String): Pair<Boolean, String> = try {
        val start = URL(url)
        var target = start
        var hops = 0
        var code: Int
        while (true) {
            val conn = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) Enjoyday")
            }
            code = conn.responseCode
            val loc = conn.getHeaderField("Location")
            conn.disconnect()
            if (code in 300..399 && loc != null && hops < 5) { target = URL(target, loc); hops++ } else break
        }
        val moved = target.host != start.host
        if (code < 400) true to ("Terhubung · website bisa dimuat" + if (moved) " (diarahkan ke ${target.host})" else "")
        else false to "Website membalas dengan kode $code"
    } catch (e: Exception) {
        false to "Tidak bisa terhubung (${e.javaClass.simpleName})"
    }

    private fun onPinToggled(on: Boolean) {
        if (!on) { store.pin = null; Toast.makeText(activity, "Kunci PIN dimatikan", Toast.LENGTH_SHORT).show(); return }
        val field = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = "4 angka"
        }
        AlertDialog.Builder(activity)
            .setTitle("Buat PIN pengaturan")
            .setView(field)
            .setPositiveButton("Simpan") { _, _ ->
                val pin = field.text.toString()
                if (pin.length >= 4) { store.pin = pin; Toast.makeText(activity, "PIN disimpan", Toast.LENGTH_SHORT).show() }
                else { pinSwitch.isChecked = false; Toast.makeText(activity, "PIN minimal 4 angka", Toast.LENGTH_SHORT).show() }
            }
            .setNegativeButton("Batal") { _, _ -> pinSwitch.isChecked = false }
            .setOnCancelListener { pinSwitch.isChecked = store.pin != null }
            .show()
    }

    private fun setStatus(msg: String, color: Int) { status.text = msg; status.setTextColor(color) }

    private fun hideKeyboard() {
        (activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.windowToken, 0)
    }

    // ---------- bantuan tampilan ----------

    private fun text(t: String, sp: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        text = t; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card() = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply { cornerRadius = 14 * dp; setColor(0xFF111827.toInt()); setStroke(px(1), 0xFF1E293B.toInt()) }
        setPadding(px(24), px(20), px(24), px(20))
    }

    private fun optionRow(parent: LinearLayout, title: String, sub: String): LinearLayout {
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, px(8), 0, px(8)) }
        val texts = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, 16f, Color.WHITE, bold = true))
        texts.addView(text(sub, 13f, 0xFF94A3B8.toInt()))
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(row)
        return row
    }

    private fun button(label: String, primary: Boolean, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        isFocusable = true; isClickable = true
        setPadding(px(20), px(12), px(20), px(12))
        background = focusBg(if (primary) 0xFF2563EB.toInt() else Color.TRANSPARENT, 24, border = if (primary) 0 else 0xFF475569.toInt())
        setOnClickListener { onClick() }
        setOnKeyListener { _, code, ev ->
            if (ev.action == KeyEvent.ACTION_UP && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) { performClick(); true } else false
        }
    }

    private fun focusBg(fill: Int, radius: Int, border: Int = 0xFF334155.toInt()): StateListDrawable {
        fun shape(stroke: Int, w: Int) = GradientDrawable().apply {
            cornerRadius = radius * dp; setColor(fill); setStroke(px(w), stroke)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(Color.WHITE, 3))
            addState(intArrayOf(), shape(if (border == 0) fill else border, 2))
        }
    }

    private fun lp(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = px(top); bottomMargin = px(bottom)
        }
}
