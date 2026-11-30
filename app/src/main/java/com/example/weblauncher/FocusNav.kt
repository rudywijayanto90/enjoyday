package com.example.weblauncher

/**
 * Navigasi fokus untuk remote TV.
 * Disuntikkan ke setiap halaman web: tombol arah memindahkan sorotan ke elemen
 * terdekat yang bisa diklik, OK mengkliknya (lewat sentuhan asli dari aplikasi).
 */
object FocusNav {
    val JS = """
(function () {
  if (window.__efNav) return;
  window.__efNav = true;

  var SEL = 'a[href],button,input:not([type=hidden]),select,textarea,summary,label[for],video,iframe,' +
            '[onclick],[role=button],[role=link],[role=tab],[role=menuitem],[role=option],' +
            '[tabindex]:not([tabindex="-1"]),[contenteditable=""],[contenteditable=true]';
  var EXTRA = 'img,div,span,li,figure,article,section,i,p,h1,h2,h3,h4,td,picture';

  var st = document.createElement('style');
  st.textContent = '.__ef{outline:4px solid #ffffff !important;outline-offset:2px !important;' +
                   'box-shadow:0 0 0 9px rgba(37,99,235,0.8) !important;border-radius:6px;}';
  (document.head || document.documentElement).appendChild(st);

  var cur = null;

  function inRange(r) {
    var h = window.innerHeight, w = window.innerWidth;
    return r.bottom > -h * 1.5 && r.top < h * 2.5 && r.right > 0 && r.left < w;
  }

  function usable(el) {
    var r = el.getBoundingClientRect();
    if (r.width < 8 || r.height < 8 || !inRange(r)) return null;
    var cs = window.getComputedStyle(el);
    if (cs.visibility === 'hidden' || cs.display === 'none' || parseFloat(cs.opacity) === 0) return null;
    if (r.width * r.height > window.innerWidth * window.innerHeight * 0.6) return null;
    return r;
  }

  function candidates() {
    var out = [], seen = [];
    function add(el) {
      if (seen.indexOf(el) >= 0 || el.disabled) return;
      seen.push(el);
      var r = usable(el);
      if (r) out.push({ el: el, r: r });
    }
    var a = document.querySelectorAll(SEL);
    for (var i = 0; i < a.length; i++) add(a[i]);
    // Elemen lain yang terlihat bisa diklik (kursor tangan), misal gambar dengan klik via skrip
    var b = document.querySelectorAll(EXTRA), n = 0;
    for (var j = 0; j < b.length && n < 1500; j++) {
      var el = b[j], r = el.getBoundingClientRect();
      if (r.width < 8 || r.height < 8 || !inRange(r)) continue;
      n++;
      if (window.getComputedStyle(el).cursor !== 'pointer') continue;
      var p = el.parentElement;
      if (p && window.getComputedStyle(p).cursor === 'pointer') continue;
      add(el);
    }
    // Ambil elemen terluar saja (misal kartu <a> berisi gambar + judul = satu sorotan)
    return out.filter(function (c) {
      for (var k = 0; k < out.length; k++) {
        if (out[k] !== c && out[k].el.contains(c.el)) return false;
      }
      return true;
    });
  }

  function center(r) { return { x: (r.left + r.right) / 2, y: (r.top + r.bottom) / 2 }; }

  function gap(a1, a2, b1, b2) {        // jarak antar rentang (0 jika bertumpuk)
    if (a2 < b1) return b1 - a2;
    if (b2 < a1) return a1 - b2;
    return 0;
  }

  function firstVisible(list) {
    var v = list.filter(function (c) { return c.r.top >= 0 && c.r.bottom <= window.innerHeight + 2; });
    if (!v.length) v = list;
    v.sort(function (p, q) { return (p.r.top - q.r.top) || (p.r.left - q.r.left); });
    return v.length ? v[0].el : null;
  }

  function pick(dir) {
    var list = candidates();
    if (!list.length) return null;
    if (!cur || !document.contains(cur)) return firstVisible(list);
    var R = cur.getBoundingClientRect(), C = center(R), best = null, bestScore = Infinity;
    for (var i = 0; i < list.length; i++) {
      var c = list[i];
      if (c.el === cur || c.el.contains(cur) || cur.contains(c.el)) continue;
      var r = c.r, P = center(r), main, cross, off;
      if (dir === 'right') { if (r.left < C.x || r.right <= R.right - 1) continue; main = Math.max(0, r.left - R.right); cross = gap(r.top, r.bottom, R.top, R.bottom); off = Math.abs(P.y - C.y); }
      else if (dir === 'left') { if (r.right > C.x || r.left >= R.left + 1) continue; main = Math.max(0, R.left - r.right); cross = gap(r.top, r.bottom, R.top, R.bottom); off = Math.abs(P.y - C.y); }
      else if (dir === 'down') { if (r.top < C.y || r.bottom <= R.bottom - 1) continue; main = Math.max(0, r.top - R.bottom); cross = gap(r.left, r.right, R.left, R.right); off = Math.abs(P.x - C.x); }
      else { if (r.bottom > C.y || r.top >= R.top + 1) continue; main = Math.max(0, R.top - r.bottom); cross = gap(r.left, r.right, R.left, R.right); off = Math.abs(P.x - C.x); }
      // Hanya ke arah yang ditekan: sejajar, atau lebih condong ke arah itu daripada menyamping
      var dx = Math.abs(P.x - C.x), dy = Math.abs(P.y - C.y);
      if (dir === 'left' || dir === 'right') { if (cross > 0 && dy > dx) continue; }
      else { if (cross > 0 && dx > dy) continue; }
      var score = main + cross * 3 + off * 0.1;
      if (score < bestScore) { bestScore = score; best = c.el; }
    }
    return best;
  }

  function setCur(el) {
    if (cur) cur.classList.remove('__ef');
    cur = el;
    el.classList.add('__ef');
    try { el.dispatchEvent(new MouseEvent('mouseover', { bubbles: true })); } catch (e) {}
    var r = el.getBoundingClientRect();
    if (r.top < 60 || r.bottom > window.innerHeight - 60 || r.left < 0 || r.right > window.innerWidth) {
      el.scrollIntoView({ block: 'center', inline: 'center', behavior: 'smooth' });
    }
  }

  function bridge(name, a, b) {
    try { if (window.EnjoydayNav) { window.EnjoydayNav[name](a, b); return true; } } catch (e) {}
    return false;
  }

  function move(dir) {
    var el = pick(dir);
    if (el) { setCur(el); return 'moved'; }
    if (dir === 'left') return 'edge';
    if (dir === 'down') { window.scrollBy({ top: window.innerHeight * 0.6, behavior: 'smooth' }); return 'scroll'; }
    if (dir === 'up') {
      if (window.scrollY > 0) { window.scrollBy({ top: -window.innerHeight * 0.6, behavior: 'smooth' }); return 'scroll'; }
      return 'top';
    }
    return 'none';
  }

  // Dipanggil langsung oleh aplikasi (tombol remote ditangkap aplikasi lebih dulu,
  // jadi tetap berfungsi walau halaman/pemutar video "menelan" tombol arah).
  window.__efMove = function (dir) { return move(dir); };
  window.__efActivate = function () {
    if (cur && document.contains(cur)) { activate(cur); return 'ok'; }
    window.__efEnter();
    return 'picked';
  };

  // Beri tahu aplikasi saat sedang mengetik di kolom teks (tombol kiri/kanan untuk kursor teks)
  function isTyping(el) { return el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.isContentEditable); }
  document.addEventListener('focusin', function (e) { if (isTyping(e.target)) bridge('typing', true); }, true);
  document.addEventListener('focusout', function (e) { if (isTyping(e.target)) bridge('typing', false); }, true);

  // Lapisan tak terlihat (umumnya jebakan iklan) yang menutupi elemen disingkirkan
  // supaya sentuhan tembus ke elemen yang disorot, misalnya pemutar video.
  function clearCover(el, x, y) {
    if (!document.elementFromPoint) return;
    for (var i = 0; i < 6; i++) {
      var top = document.elementFromPoint(x, y);
      if (!top || top === el || el.contains(top) || top === document.documentElement || top === document.body) return;
      if (top.contains(el)) return;                     // pembungkus elemen itu sendiri, bukan penutup
      top.style.setProperty('pointer-events', 'none', 'important');
    }
  }

  function activate(el) {
    var r = el.getBoundingClientRect();
    var x = Math.min(Math.max((r.left + r.right) / 2, 1), window.innerWidth - 1);
    var y = Math.min(Math.max((r.top + r.bottom) / 2, 1), window.innerHeight - 1);
    clearCover(el, x, y);
    // Posisi dihitung terhadap bagian halaman yang benar-benar tampil di layar
    // (memperhitungkan zoom dan pergeseran), lalu diubah menjadi pecahan 0..1.
    var vv = window.visualViewport;
    var fx, fy;
    if (vv && vv.width > 0 && vv.height > 0) {
      fx = (x - vv.offsetLeft) / vv.width;
      fy = (y - vv.offsetTop) / vv.height;
    } else {
      fx = x / window.innerWidth;
      fy = y / window.innerHeight;
    }
    fx = Math.min(Math.max(fx, 0.001), 0.999);
    fy = Math.min(Math.max(fy, 0.001), 0.999);
    // Sentuhan asli dari aplikasi agar berfungsi seperti jari/klik sungguhan
    if (!bridge('tap', fx, fy)) el.click();
    if (el.tagName === 'IFRAME') {
      // Kembalikan kendali tombol ke halaman utama setelah menyentuh pemutar
      setTimeout(function () { try { window.focus(); } catch (e) {} }, 800);
    }
  }

  window.__efEnter = function () {
    if (cur && document.contains(cur)) { setCur(cur); return; }
    var el = firstVisible(candidates());
    if (el) setCur(el);
  };

  document.addEventListener('keydown', function (e) {
    var k = e.key, dir = null;
    if (k === 'ArrowRight') dir = 'right';
    else if (k === 'ArrowLeft') dir = 'left';
    else if (k === 'ArrowUp') dir = 'up';
    else if (k === 'ArrowDown') dir = 'down';
    var ae = document.activeElement;
    var typing = ae && (ae.tagName === 'INPUT' || ae.tagName === 'TEXTAREA' || ae.isContentEditable);
    if (typing) {
      if (dir === 'left' || dir === 'right' || k === 'Enter') return;   // biarkan mengetik
      if (dir) ae.blur();
    }
    if (dir) {
      e.preventDefault(); e.stopPropagation();
      if (move(dir) === 'edge') bridge('edge', 'left');
      return;
    }
    if (k === 'Enter' && cur && document.contains(cur)) { e.preventDefault(); e.stopPropagation(); }
  }, true);

  // Klik dijalankan saat OK DILEPAS, supaya tahan-OK (ganti ke mode kursor) tidak ikut mengklik
  document.addEventListener('keyup', function (e) {
    if (e.key !== 'Enter') return;
    var ae = document.activeElement;
    if (ae && (ae.tagName === 'INPUT' || ae.tagName === 'TEXTAREA' || ae.isContentEditable)) return;
    if (cur && document.contains(cur)) { e.preventDefault(); e.stopPropagation(); activate(cur); }
  }, true);
})();
""".trimIndent()
}
