const { JSDOM } = require('jsdom');
const fs = require('fs');
const html = `<body>
 <!-- baris 1: 3 kartu link -->
 <a id="k1" href="/a" data-r="20,20,200,150"><img data-r="20,20,200,120"><span data-r="20,145,200,25">A</span></a>
 <a id="k2" href="/b" data-r="240,20,200,150"></a>
 <a id="k3" href="/c" data-r="460,20,200,150"></a>
 <!-- baris 2: gambar utama yang diklik lewat skrip (cursor:pointer), dan tombol -->
 <div id="img" style="cursor:pointer" data-r="20,220,400,225"><img data-r="20,220,400,225"></div>
 <button id="btn" data-r="460,300,160,50">Pilih</button>
 <!-- baris 3: daftar pilihan & pemutar iframe -->
 <ul><li id="p1" onclick="1" data-r="20,500,300,50">Pilihan 1</li><li id="p2" onclick="1" data-r="20,560,300,50">Pilihan 2</li></ul>
 <iframe id="vid" data-r="460,480,300,170"></iframe>
 <div id="dekor" data-r="0,0,1024,700"></div>
</body>`;
const dom = new JSDOM(html, { runScripts: 'outside-only', pretendToBeVisual: true });
const w = dom.window, d = w.document;
w.Element.prototype.getBoundingClientRect = function () {
  const v = (this.getAttribute('data-r') || '0,0,0,0').split(',').map(Number);
  return { left: v[0], top: v[1], width: v[2], height: v[3], right: v[0] + v[2], bottom: v[1] + v[3] };
};
w.Element.prototype.scrollIntoView = function () {};
w.scrollBy = function (o) { calls.push('scroll:' + (o.top > 0 ? 'down' : 'up')); };
const calls = [];
w.EnjoydayNav = { tap: (x, y) => calls.push('tap:' + x.toFixed(2) + ',' + y.toFixed(2)), edge: (dir) => calls.push('edge:' + dir) };
w.eval((s => s.slice(s.indexOf('"""') + 3, s.lastIndexOf('"""')))(fs.readFileSync(__dirname + '/../app/src/main/java/com/example/weblauncher/FocusNav.kt', 'utf8')));

const focused = () => (d.querySelector('.__ef') || {}).id;
const key = (k, type = 'keydown') => d.dispatchEvent(new w.KeyboardEvent(type, { key: k, bubbles: true, cancelable: true }));
let pass = 0, fail = 0;
const check = (name, a, e) => { if (a === e) { pass++; console.log('  LULUS ', name); } else { fail++; console.log('  GAGAL ', name, '-> dapat', a, 'harusnya', e); } };

console.log('Navigasi fokus (halaman tiruan)');
key('ArrowDown'); check('tekan pertama: sorot elemen kiri-atas', focused(), 'k1');
key('ArrowRight'); check('kanan -> kartu 2', focused(), 'k2');
key('ArrowRight'); check('kanan -> kartu 3', focused(), 'k3');
key('ArrowLeft'); key('ArrowLeft'); check('kiri 2x -> kartu 1', focused(), 'k1');
key('ArrowDown'); check('bawah -> gambar utama (klik via skrip)', focused(), 'img');
key('ArrowRight'); check('kanan -> tombol Pilih', focused(), 'btn');
key('ArrowLeft'); key('Enter'); key('Enter', 'keyup');
check('OK pada gambar -> sentuhan di tengah gambar', calls.pop(), 'tap:0.21,0.43');
key('ArrowDown'); check('bawah -> Pilihan 1', focused(), 'p1');
key('ArrowDown'); check('bawah -> Pilihan 2', focused(), 'p2');
key('ArrowRight'); check('kanan -> pemutar video (iframe)', focused(), 'vid');
key('ArrowLeft'); key('ArrowLeft'); check('kiri di tepi -> pindah ke sidebar', calls.pop(), 'edge:left');
key('ArrowDown'); check('bawah di elemen terakhir -> halaman digulir', calls.pop(), 'scroll:down');
check('kartu <a> dihitung satu (gambar di dalamnya tidak disorot terpisah)', d.querySelectorAll('.__ef').length, 1);
check('elemen dekorasi besar tidak pernah disorot', d.getElementById('dekor').classList.contains('__ef'), false);

console.log('\nSentuhan pada pemutar video (iframe)');
{
  // Halaman di-zoom 2x dan sudah digulir: yang tampil di layar hanya sebagian halaman
  const dom2 = new JSDOM(`<body><a id="x" href="/x" data-r="10,10,100,40">X</a>
      <iframe id="player" data-r="300,400,400,240"></iframe>
      <div id="overlay" data-r="300,400,400,240"></div></body>`, { runScripts: 'outside-only' });
  const w2 = dom2.window, d2 = w2.document;
  w2.Element.prototype.getBoundingClientRect = w.Element.prototype.getBoundingClientRect;
  w2.Element.prototype.scrollIntoView = function () {};
  w2.scrollBy = function () {};
  Object.defineProperty(w2, 'visualViewport', { value: { offsetLeft: 250, offsetTop: 300, width: 512, height: 384, scale: 2 } });
  const taps = [];
  w2.EnjoydayNav = { tap: (x, y) => taps.push([x, y]), edge: () => {} };
  // elementFromPoint: lapisan transparan menutupi pemutar sampai disingkirkan
  w2.document.elementFromPoint = function () {
    const ov = d2.getElementById('overlay');
    return ov.style.getPropertyValue('pointer-events') === 'none' ? d2.getElementById('player') : ov;
  };
  w2.eval(fs.readFileSync(__dirname + '/../app/src/main/java/com/example/weblauncher/FocusNav.kt', 'utf8')
          .replace(/^[\s\S]*?"""/, '').replace(/"""[\s\S]*$/, ''));
  const k2 = (key, type = 'keydown') => d2.dispatchEvent(new w2.KeyboardEvent(type, { key, bubbles: true, cancelable: true }));
  k2('ArrowDown'); k2('ArrowDown');
  check('sorotan berada di pemutar', (d2.querySelector('.__ef') || {}).id, 'player');
  k2('Enter'); k2('Enter', 'keyup');
  const t = taps.pop() || [0, 0];
  // tengah pemutar = (500, 520) -> relatif ke tampilan: ((500-250)/512, (520-300)/384)
  check('titik sentuh tepat di tengah pemutar walau halaman di-zoom/digulir', t[0].toFixed(3) + ',' + t[1].toFixed(3), (250 / 512).toFixed(3) + ',' + (220 / 384).toFixed(3));
  check('lapisan iklan transparan di atas pemutar disingkirkan', d2.getElementById('overlay').style.getPropertyValue('pointer-events'), 'none');
  check('pemutar sendiri tidak diubah', d2.getElementById('player').style.getPropertyValue('pointer-events'), '');
}

console.log('\nHalaman detail film yang "menelan" tombol arah (pemutar video menangkap keyboard)');
{
  const dom3 = new JSDOM(`<body>
      <a id="logo" href="/" data-r="20,10,120,40">Logo</a>
      <iframe id="player" data-r="40,80,900,500"></iframe>
      <a id="ep1" href="/e1" data-r="40,620,200,120">Ep 1</a>
      <a id="ep2" href="/e2" data-r="260,620,200,120">Ep 2</a></body>`, { runScripts: 'outside-only' });
  const w3 = dom3.window, d3 = w3.document;
  w3.Element.prototype.getBoundingClientRect = w.Element.prototype.getBoundingClientRect;
  w3.Element.prototype.scrollIntoView = function () {};
  w3.scrollBy = function () {}; w3.document.elementFromPoint = () => null;
  const ev = []; w3.EnjoydayNav = { tap: () => ev.push('tap'), edge: d => ev.push('edge:' + d), typing: t => ev.push('typing:' + t) };
  // Website menelan semua tombol arah sebelum sampai ke skrip mana pun
  w3.addEventListener('keydown', e => { if (e.key.indexOf('Arrow') === 0) e.stopImmediatePropagation(); }, true);
  w3.eval(fs.readFileSync(__dirname + '/../app/src/main/java/com/example/weblauncher/FocusNav.kt', 'utf8')
          .replace(/^[\s\S]*?"""/, '').replace(/"""[\s\S]*$/, ''));
  const k3 = key => d3.dispatchEvent(new w3.KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));
  k3('ArrowDown');
  check('tombol arah dari halaman memang tertelan (tidak ada sorotan)', d3.querySelector('.__ef'), null);
  const f3 = () => (d3.querySelector('.__ef') || {}).id;
  w3.__efMove('down'); check('perintah aplikasi tetap jalan: sorotan muncul', f3(), 'logo');
  w3.__efMove('down'); check('bawah -> pemutar', f3(), 'player');
  check('OK lewat aplikasi -> sentuh pemutar', (w3.__efActivate(), ev.pop()), 'tap');
  w3.__efMove('down'); check('bawah -> episode terdekat dari tengah pemutar (Ep 2)', f3(), 'ep2');
  w3.__efMove('left'); check('kiri -> episode 1', f3(), 'ep1');
  check('kiri lagi di tepi -> aplikasi diberi tahu "edge" (buka sidebar)', w3.__efMove('left'), 'edge');
  check('kanan -> kembali ke episode 2', (w3.__efMove('right'), f3()), 'ep2');
  const inp = d3.createElement('input'); inp.setAttribute('data-r', '600,10,200,40'); d3.body.appendChild(inp);
  inp.focus(); check('kolom teks aktif -> aplikasi diberi tahu sedang mengetik', ev.pop(), 'typing:true');
  inp.blur(); check('kolom teks ditinggalkan -> selesai mengetik', ev.pop(), 'typing:false');
}
console.log(`\nHasil: ${pass} lulus, ${fail} gagal`);
