Pengujian Enjoyday (opsional, untuk programmer)

1) Logika blokir iklan & alamat (Kotlin):
   kotlinc ../app/src/main/java/com/example/weblauncher/NavigationPolicy.kt PolicyTest.kt -include-runtime -d test.jar
   java -jar test.jar          (jalankan dari folder proyek, bukan tools)

2) Navigasi fokus & menu otomatis (JavaScript, perlu Node.js):
   npm install jsdom@24
   node focusnav-test.js
   node automenu-test.js
   node videoctrl-test.js
