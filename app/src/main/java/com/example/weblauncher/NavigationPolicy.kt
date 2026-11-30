package com.example.weblauncher

import java.net.URI

/**
 * Semua keputusan blokir/lolos ada di sini (tanpa kode Android),
 * sehingga bisa diuji terpisah.
 */
class NavigationPolicy(
    private val adHosts: () -> Set<String>,
    allowedDomains: Collection<String>,
    private val blockAds: Boolean,
    private val blockExternalLinks: Boolean,
    private val blockNewTabToOtherDomain: Boolean,
    private val blockPopups: Boolean,
) {
    enum class Result { ALLOW, BLOCK }

    private val allowed = allowedDomains.map { it.lowercase().removePrefix("www.") }.toSet()

    /** Pindah halaman di tab yang sama (klik link, redirect, forward domain). */
    fun onNavigate(url: String): Result {
        val scheme = schemeOf(url)
        if (scheme != "http" && scheme != "https") return Result.BLOCK   // intent://, market://
        val host = hostOf(url)
        if (blockAds && isAd(host)) return Result.BLOCK
        if (blockExternalLinks && !isAllowedHost(host)) return Result.BLOCK
        return Result.ALLOW
    }

    /** Permintaan tab / jendela baru. ALLOW berarti dibuka di layar yang sama. */
    fun onNewWindow(url: String?, currentUrl: String?, userGesture: Boolean): Result {
        if (blockPopups && !userGesture) return Result.BLOCK
        if (url.isNullOrEmpty()) return Result.BLOCK
        if (onNavigate(url) == Result.BLOCK) return Result.BLOCK
        if (blockNewTabToOtherDomain) {
            val cur = currentUrl?.let { hostOf(it) }
            if (cur != null && rootDomain(hostOf(url)) != rootDomain(cur)) return Result.BLOCK
        }
        return Result.ALLOW
    }

    /** Gambar/skrip/iframe dari server iklan tidak dimuat. */
    fun shouldBlockResource(url: String, isMainFrame: Boolean): Boolean =
        blockAds && !isMainFrame && isAd(hostOf(url))

    fun isAd(host: String?): Boolean {
        var h = host?.lowercase() ?: return false
        val list = adHosts()
        while (true) {
            if (list.contains(h)) return true
            val dot = h.indexOf('.')
            if (dot < 0 || dot == h.lastIndexOf('.')) return false
            h = h.substring(dot + 1)
        }
    }

    fun isAllowedHost(host: String?): Boolean {
        val h = host?.lowercase()?.removePrefix("www.") ?: return false
        return allowed.any { h == it || h.endsWith(".$it") }
    }

    companion object {
        fun hostOf(url: String): String? =
            try { URI(url.trim()).host?.lowercase() } catch (_: Exception) {
                Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://([^/:?#]+)").find(url)?.groupValues?.get(1)?.lowercase()
            }

        fun schemeOf(url: String): String? =
            Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):").find(url.trim())?.groupValues?.get(1)?.lowercase()

        /** "sub.contoh.co.id" -> "contoh.co.id", "www.contoh.com" -> "contoh.com" */
        fun rootDomain(host: String?): String {
            val parts = host?.lowercase()?.split('.')?.filter { it.isNotEmpty() } ?: return ""
            if (parts.size <= 2) return parts.joinToString(".")
            val secondLevel = setOf("co", "com", "net", "org", "ac", "go", "or", "my", "web", "sch", "biz", "gov", "edu")
            val take = if (parts.last().length == 2 && parts[parts.size - 2] in secondLevel) 3 else 2
            return parts.takeLast(take).joinToString(".")
        }

        /**
         * Merapikan alamat yang diketik user:
         * "Example.com" -> "https://example.com", "http://x.com/" -> "http://x.com".
         * Mengembalikan null jika tidak terlihat seperti alamat website.
         */
        fun normalizeUrl(input: String): String? {
            var s = input.trim().removeSuffix("/")
            if (s.isEmpty() || s.contains(' ')) return null
            val scheme = schemeOf(s)
            if (scheme == null || !s.contains("://")) s = "https://$s"
            else if (scheme != "http" && scheme != "https") return null
            val host = hostOf(s) ?: return null
            if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) return null
            return s.removeSuffix("/")
        }

        /** Menggabungkan alamat dasar dengan path menu. Path yang sudah berupa URL penuh dibiarkan. */
        fun joinUrl(base: String, path: String): String {
            if (schemeOf(path) != null && path.contains("://")) return path
            if (path.isEmpty() || path == "/") return base
            return base.removeSuffix("/") + "/" + path.removePrefix("/")
        }

        /** Membaca daftar host: "domain" atau "0.0.0.0 domain", komentar dengan #. */
        fun parseHostList(lines: Sequence<String>): Set<String> {
            val set = HashSet<String>(100_000)
            lines.forEach { raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEach
                val domain = line.split(Regex("\\s+")).last().lowercase()
                if (domain != "localhost" && domain.contains('.')) set.add(domain)
            }
            return set
        }
    }
}
