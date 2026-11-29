package com.example.weblauncher

import android.content.Context
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import kotlin.concurrent.thread

/**
 * Pemblokir iklan sederhana berbasis daftar domain.
 * Daftar lengkap ada di assets/adblock_hosts.txt (sumber: StevenBlack/hosts, lisensi MIT).
 * Tambahkan domain sendiri di file itu atau di BUILT_IN, satu domain per baris.
 */
object AdBlocker {

    private val BUILT_IN = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "pagead2.googlesyndication.com", "googletagservices.com",
        "adnxs.com", "taboola.com", "outbrain.com", "popads.net", "popcash.net",
        "propellerads.com", "adsterra.com", "exoclick.com", "juicyads.com",
        "mgid.com", "revcontent.com", "onclickads.net", "adcash.com", "hilltopads.net"
    )

    @Volatile private var hosts: Set<String> = BUILT_IN

    /** Dipanggil sekali saat aplikasi dibuka; daftar dimuat di background. */
    fun init(context: Context) {
        thread(name = "adblock-load") {
            val set = HashSet<String>(BUILT_IN)
            try {
                context.assets.open("adblock_hosts.txt").bufferedReader().useLines { lines ->
                    set.addAll(NavigationPolicy.parseHostList(lines))
                }
            } catch (_: Exception) { /* file tidak ada: pakai daftar bawaan saja */ }
            hosts = set
        }
    }

    /** Daftar host iklan yang sedang aktif. */
    fun currentHosts(): Set<String> = hosts

    fun emptyResponse() =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /** CSS untuk menyembunyikan wadah iklan yang umum. */
    val HIDE_ADS_JS = """
        (function(){
          if (document.getElementById('__wl_adblock')) return;
          var s = document.createElement('style');
          s.id = '__wl_adblock';
          s.textContent = [
            'ins.adsbygoogle', '[id^="google_ads"]', '[id^="div-gpt-ad"]',
            'iframe[src*="doubleclick"]', 'iframe[src*="googlesyndication"]',
            '[class*="adsbygoogle"]', '.ad-banner', '.ad-container', '.ads-container',
            '[data-ad-slot]', '[data-ad-client]'
          ].join(',') + '{display:none !important;}';
          (document.head || document.documentElement).appendChild(s);
        })();
    """.trimIndent()
}
