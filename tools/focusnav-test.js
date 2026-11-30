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
console.log(`\nHasil: ${pass} lulus, ${fail} gagal`);
