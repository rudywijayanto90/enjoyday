const { JSDOM } = require('jsdom'); const fs = require('fs');
const src = (s => s.slice(s.indexOf('private val VIDEO_CTRL_JS = """') + 31, s.indexOf('""".trimIndent()', s.indexOf('private val VIDEO_CTRL_JS'))))(fs.readFileSync(__dirname + '/../app/src/main/java/com/example/weblauncher/MainActivity.kt', 'utf8'));
function mk(html) {
  const w = new JSDOM(html, { runScripts: 'outside-only' }).window;
  w.HTMLMediaElement.prototype.play = function () { this._p = false; return Promise.resolve(); };
  w.HTMLMediaElement.prototype.pause = function () { this._p = true; };
  Object.defineProperty(w.HTMLMediaElement.prototype, 'paused', { get() { return this._p !== false; } });
  let t = 30; Object.defineProperty(w.HTMLMediaElement.prototype, 'currentTime', { get() { return t; }, set(v) { t = v; } });
  return { w, run: a => w.eval(src.replace('ACTION', a)), time: () => t };
}
let pass = 0, fail = 0; const check = (n, a, e) => { if (a === e) { pass++; console.log('  LULUS ', n); } else { fail++; console.log('  GAGAL ', n, a, e); } };
console.log('Kendali video layar penuh');
let m = mk('<video src="a.mp4"></video>');
check('OK pertama -> putar', m.run('toggle'), 'play');
check('OK kedua -> jeda', m.run('toggle'), 'pause');
check('kanan -> maju 10 detik', (m.run('seek:10'), m.time()), 40);
check('kiri -> mundur 10 detik', (m.run('seek:-10'), m.time()), 30);
m = mk('<iframe src="https://player.example/embed/1"></iframe>');
check('video di dalam iframe -> "none" (aplikasi lalu menyentuh tengah layar)', m.run('toggle'), 'none');
console.log(`\nHasil: ${pass} lulus, ${fail} gagal`);
