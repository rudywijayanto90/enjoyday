import com.example.weblauncher.NavigationPolicy
import com.example.weblauncher.NavigationPolicy.Result.*
import java.io.File

var pass = 0; var fail = 0
fun check(name: String, actual: Any?, expected: Any?) {
    if (actual == expected) { pass++; println("  LULUS  $name") }
    else { fail++; println("  GAGAL  $name  -> dapat $actual, harusnya $expected") }
}

fun main() {
    val hosts = File("./app/src/main/assets/adblock_hosts.txt")
        .bufferedReader().useLines { NavigationPolicy.parseHostList(it) } +
        setOf("doubleclick.net", "googlesyndication.com", "popads.net", "adsterra.com")
    println("Daftar iklan termuat: ${hosts.size} domain\n")

    // Konfigurasi sama dengan aplikasi saat ini
    val p = NavigationPolicy({ hosts }, listOf("situsku.com"),
        blockAds = true, blockExternalLinks = false, blockNewTabToOtherDomain = true, blockPopups = true)
    val here = "https://www.situsku.com/film/judul-a"

    println("1. Pindah halaman di tab yang sama")
    check("link halaman lain di situs yang sama", p.onNavigate("https://www.situsku.com/film/judul-b"), ALLOW)
    check("forward ke domain baru (situsku2.net)", p.onNavigate("https://situsku2.net/film/judul-a"), ALLOW)
    check("forward ke domain baru (situsku.co.id)", p.onNavigate("https://www.situsku.co.id/"), ALLOW)
    check("pindah ke domain iklan (doubleclick)", p.onNavigate("https://ad.doubleclick.net/click?x=1"), BLOCK)
    check("pindah ke domain iklan (popads)", p.onNavigate("https://serve.popads.net/x"), BLOCK)
    check("intent:// (membuka aplikasi lain)", p.onNavigate("intent://scan/#Intent;scheme=zxing;end"), BLOCK)
    check("market:// (Play Store)", p.onNavigate("market://details?id=com.iklan"), BLOCK)

    println("\n2. Tab baru / pop-up")
    check("pop-up muncul sendiri tanpa diklik", p.onNewWindow("https://situsku.com/x", here, userGesture = false), BLOCK)
    check("tab baru ke situs yang sama", p.onNewWindow("https://situsku.com/film/judul-c", here, true), ALLOW)
    check("tab baru ke subdomain situs yang sama", p.onNewWindow("https://cdn.situsku.com/play", here, true), ALLOW)
    check("tab baru ke domain lain (pola iklan klik)", p.onNewWindow("https://promo-hebat.xyz/win", here, true), BLOCK)
    check("tab baru ke domain iklan", p.onNewWindow("https://www.adsterra.com/x", here, true), BLOCK)
    check("tab baru setelah situs pindah domain", p.onNewWindow("https://situsku2.net/eps-2", "https://situsku2.net/eps-1", true), ALLOW)

    println("\n3. Gambar / skrip / iframe")
    check("skrip iklan Google (googlesyndication)", p.shouldBlockResource("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", false), true)
    check("gambar dari situs sendiri", p.shouldBlockResource("https://www.situsku.com/img/poster.jpg", false), false)
    check("iframe pemutar video dari domain lain", p.shouldBlockResource("https://player.videohost.example/embed/123", false), false)
    check("halaman utama tidak pernah diblokir di sini", p.shouldBlockResource("https://ad.doubleclick.net/", true), false)

    println("\n4. Mode ketat (BLOCK_EXTERNAL_LINKS = true)")
    val strict = NavigationPolicy({ hosts }, listOf("situsku.com"), true, true, true, true)
    check("domain baru ditolak di mode ketat", strict.onNavigate("https://situsku2.net/"), BLOCK)
    check("situs sendiri tetap boleh", strict.onNavigate("https://m.situsku.com/"), ALLOW)

    println("\n5. Fungsi bantu")
    check("rootDomain www.situsku.com", NavigationPolicy.rootDomain("www.situsku.com"), "situsku.com")
    check("rootDomain a.b.situsku.co.id", NavigationPolicy.rootDomain("a.b.situsku.co.id"), "situsku.co.id")


    println("\n6. Pengaturan URL (merapikan alamat yang diketik)")
    check("namawebsite.com", NavigationPolicy.normalizeUrl("namawebsite.com"), "https://namawebsite.com")
    check("  NamaWebsite.com/  (spasi & garis miring)", NavigationPolicy.normalizeUrl("  NamaWebsite.com/  ")?.lowercase(), "https://namawebsite.com")
    check("www.namawebsite.com", NavigationPolicy.normalizeUrl("www.namawebsite.com"), "https://www.namawebsite.com")
    check("http://namawebsite.com (http dipertahankan)", NavigationPolicy.normalizeUrl("http://namawebsite.com"), "http://namawebsite.com")
    check("https://namawebsite.com/film", NavigationPolicy.normalizeUrl("https://namawebsite.com/film"), "https://namawebsite.com/film")
    check("namawebsite.co.id", NavigationPolicy.normalizeUrl("namawebsite.co.id"), "https://namawebsite.co.id")
    check("ditolak: kosong", NavigationPolicy.normalizeUrl(""), null)
    check("ditolak: tanpa titik (namawebsite)", NavigationPolicy.normalizeUrl("namawebsite"), null)
    check("ditolak: ada spasi", NavigationPolicy.normalizeUrl("nama website.com"), null)
    check("ditolak: ftp://", NavigationPolicy.normalizeUrl("ftp://namawebsite.com"), null)
    check("menu '/' -> alamat dasar", NavigationPolicy.joinUrl("https://namawebsite.com", "/"), "https://namawebsite.com")
    check("menu '/film' -> digabung", NavigationPolicy.joinUrl("https://namawebsite.com", "/film"), "https://namawebsite.com/film")
    check("menu 'serial' tanpa garis miring", NavigationPolicy.joinUrl("https://namawebsite.com/", "serial"), "https://namawebsite.com/serial")
    check("menu URL penuh tidak diubah", NavigationPolicy.joinUrl("https://namawebsite.com", "https://youtube.com/x"), "https://youtube.com/x")
    println("\nHasil: $pass lulus, $fail gagal")
    if (fail > 0) System.exit(1)
}
