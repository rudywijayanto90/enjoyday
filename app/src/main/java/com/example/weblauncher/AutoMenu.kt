package com.example.weblauncher

/**
 * Membaca menu navigasi utama dari halaman Beranda website.
 * Hasil dikirim ke aplikasi lewat EnjoydayApp.onMenu(json) berisi [{title, url}].
 */
object AutoMenu {
    const val MAX_ITEMS = 8

    val JS = """
(function () {
  function root(h) {
    var p = (h || '').toLowerCase().split('.').filter(Boolean);
    if (p.length <= 2) return p.join('.');
    var sl = ['co','com','net','org','ac','go','or','my','web','sch','biz','gov','edu'];
    var take = (p[p.length - 1].length === 2 && sl.indexOf(p[p.length - 2]) >= 0) ? 3 : 2;
    return p.slice(-take).join('.');
  }
  var SKIP = /^(login|log in|masuk|sign in|daftar|register|sign up|logout|keluar|cari|search|home|beranda|halaman utama)$/i;
  var here = root(location.hostname);
  var homePath = location.pathname.replace(/\/+$/, '');

  function collect(container) {
    var links = Array.prototype.slice.call(container.querySelectorAll('a[href]'));
    var top = links.filter(function (a) { return !a.closest('ul ul, ol ol, .sub-menu, .submenu, .dropdown-menu'); });
    if (top.length >= 2) links = top;
    var out = [], seen = {};
    links.forEach(function (a) {
      var href = a.getAttribute('href') || '';
      if (!href || href.charAt(0) === '#' || /^(javascript|mailto|tel):/i.test(href)) return;
      var u;
      try { u = new URL(href, location.href); } catch (e) { return; }
      if (u.protocol !== 'http:' && u.protocol !== 'https:') return;
      if (root(u.hostname) !== here) return;                       // hanya menu di website yang sama
      var path = u.pathname.replace(/\/+$/, '');
      if (path === '' || path === homePath) return;                // sudah ada sebagai Beranda
      var title = (a.innerText || a.textContent || a.getAttribute('title') || a.getAttribute('aria-label') || '')
                    .replace(/\s+/g, ' ').trim();
      if (!title || title.length > 28 || SKIP.test(title)) return;
      var key = u.origin + path + u.search;
      if (seen[key]) return;
      seen[key] = true;
      out.push({ title: title, url: u.origin + u.pathname + u.search });
    });
    return out;
  }

  var selectors = ['header nav', 'nav[role=navigation]', 'nav', '[role=navigation]', '#menu', '.menu', '.navbar', '.nav', 'header'];
  var result = [];
  for (var i = 0; i < selectors.length && result.length < 2; i++) {
    var nodes = document.querySelectorAll(selectors[i]);
    for (var j = 0; j < nodes.length; j++) {
      var r = collect(nodes[j]);
      if (r.length >= 2) { result = r; break; }
    }
  }
  result = result.slice(0, $MAX_ITEMS);
  try { if (window.EnjoydayApp) window.EnjoydayApp.onMenu(JSON.stringify(result)); } catch (e) {}
  return JSON.stringify(result);
})();
""".trimIndent()
}
