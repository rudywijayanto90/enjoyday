const { JSDOM } = require('jsdom'); const fs = require('fs');
const kt = fs.readFileSync(__dirname + '/../app/src/main/java/com/example/weblauncher/AutoMenu.kt', 'utf8');
const js = kt.slice(kt.indexOf('"""') + 3, kt.lastIndexOf('"""')).replace('$MAX_ITEMS', '8');
function run(html, url) {
  const dom = new JSDOM(html, { url, runScripts: 'outside-only' });
  let sent = null; dom.window.EnjoydayApp = { onMenu: j => sent = j };
  dom.window.eval(js);
  return JSON.parse(sent).map(m => m.title + ' ' + new URL(m.url).pathname).join(' | ');
}
let pass = 0, fail = 0;
const check = (n, a, e) => { if (a === e) { pass++; console.log('  LULUS ', n); } else { fail++; console.log('  GAGAL ', n, '\n     dapat   :', a, '\n     harusnya:', e); } };

console.log('Baca menu otomatis dari website');
check('menu header biasa + submenu + login + link luar',
  run(`<header><a href="/"><img alt="logo"></a><nav><ul>
        <li><a href="/">Beranda</a></li>
        <li><a href="/film">Film</a></li>
        <li><a href="/serial">Serial</a><ul class="sub-menu"><li><a href="/serial/drama">Drama</a></li><li><a href="/serial/anime">Anime Serial</a></li></ul></li>
        <li><a href="/anime/">  Anime  </a></li>
        <li><a href="#">Lainnya</a></li>
        <li><a href="/login">Login</a></li>
        <li><a href="https://facebook.com/situsku">Facebook</a></li>
      </ul></nav></header><main><a href="/film/judul-a">Judul A</a></main>`, 'https://www.situsku.com/'),
  'Film /film | Serial /serial | Anime /anime/');

check('menu tanpa <nav>, memakai class .menu',
  run(`<div class="menu"><a href="/">Home</a><a href="/genre/aksi">Aksi</a><a href="/genre/komedi">Komedi</a><a href="javascript:void(0)">Buka</a></div>`,
      'https://situsku.co.id/'),
  'Aksi /genre/aksi | Komedi /genre/komedi');

check('subdomain situs yang sama tetap dihitung',
  run(`<nav><a href="https://m.situsku.com/terbaru">Terbaru</a><a href="/populer">Populer</a></nav>`, 'https://www.situsku.com/'),
  'Terbaru /terbaru | Populer /populer');

check('judul terlalu panjang & duplikat dibuang',
  run(`<nav><a href="/a">Film</a><a href="/a/">Film</a><a href="/b">Ini adalah judul menu yang sangat amat panjang sekali</a><a href="/c">Serial</a></nav>`, 'https://situsku.com/'),
  'Film /a | Serial /c');

const many = Array.from({ length: 12 }, (_, i) => `<a href="/m${i}">Menu ${i}</a>`).join('');
check('maksimal 8 menu', run(`<nav>${many}</nav>`, 'https://situsku.com/').split(' | ').length, 8);

check('website tanpa menu -> kosong (menu lama dipertahankan)', run(`<main><p>Halo</p></main>`, 'https://situsku.com/'), '');
console.log(`\nHasil: ${pass} lulus, ${fail} gagal`);
