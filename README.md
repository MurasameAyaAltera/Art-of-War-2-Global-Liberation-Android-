# Art of War 2 - Global Liberation (Android)

Port Android dari game J2ME `Art_of_War_2_-_Global_Liberation_EN.jar` (240x320).
Game aslinya **tidak ditulis ulang**: class aslinya dijalankan lewat lapisan kompatibilitas MIDP
(`app/src/main/java/javax/microedition/...`) yang menggambar ke layar Android.

## Build lewat GitHub Actions
1. Buat repo baru di GitHub, unggah seluruh isi folder ini (termasuk folder `.github`).
2. Tab **Actions** > **Build APK** > **Run workflow**. (Build juga jalan otomatis tiap push ke `main`.)
3. Setelah selesai, unduh artifact **AoW2-GL-Android** (isinya APK).

Tanda tangan tetap (opsional, supaya APK bisa di-update di atas versi lama):
isi secret `SIGNING_KEYSTORE_BASE64` dan `SIGNING_PASSWORD` (alias kunci `aow2mod`, PKCS12),
sama seperti proyek Map Editor. Tanpa secret, build memakai kunci debug acak.

## Yang sudah ada (Tahap 1-2)
- Layar game 240x320 diskalakan ke layar HP (nearest-neighbor, rasio terjaga), mode layar penuh, portrait.
- Panel kontrol sentuh di bawah layar: D-pad, OK, Soft L / Soft R, tombol 1 3 7 9 0 * #.
  Jika layar tidak punya ruang bawah (mis. tablet 4:3), panel tampil transparan di atas game.
- Tombol fisik: D-pad/Enter, angka, Menu = soft kiri, Back = soft kanan.
- Suara (wav/midi) lewat MediaPlayer, simpanan game (RMS) di penyimpanan privat aplikasi.
- Jika game error, pesan error tampil di layar (screenshot saja untuk dilaporkan).
- Sentuhan di area game diteruskan sebagai `pointerPressed/Dragged/Released`
  (game aslinya belum memakainya; ini dasar untuk Tahap 3-4).

## Mengganti versi game / mod
```
python3 tools/split_jar.py NamaGameBaru.jar
```
Skrip memecah jar menjadi `app/libs/AoW2_GL_classes.jar` (class), `app/src/main/resources/` (resource),
dan `app/src/main/assets/jad.properties`. Lalu commit dan build ulang.

## Struktur
- `javax/microedition/**` : implementasi MIDP (Canvas, Graphics, Image, Font, RecordStore, Player, ...)
- `com/aowmod/gl/android/GameView.java` : render + input sentuh, `VirtualPad.java` : panel tombol
- `MainActivity.java` : menjalankan MIDlet `aow2`, siklus pause/resume

## Batasan saat ini
- Jaringan dan SMS sengaja tidak aktif (game aslinya hanya memakainya untuk fitur online opsional).
- Belum diuji di perangkat nyata; build pertama mungkin butuh perbaikan kecil.

## Catatan: jar game dibersihkan dulu
`app/libs/AoW2_GL_classes.jar` sudah dibersihkan dari bytecode mati (sisa flow-obfuscation) memakai
`tools/CleanDeadCode.java` lalu dinaikkan ke class versi 51 + StackMapTable dengan `tools/UpgradeFrames.java` (ASM). Tanpa ini D8 crash dengan `NullPointerException` pada class `e`.
Jika Anda mengganti class game, jalankan ulang alat itu pada jar yang baru.

## Catatan: resource dibaca penuh
Semua panggilan `Class.getResourceAsStream` di jar game diganti ke `com.aowmod.gl.android.Res.open`
(`tools/RewriteResources.java`). Stream resource Android bisa mengembalikan pembacaan parsial, sedangkan game
J2ME mengira satu `read(byte[])` selalu penuh, sehingga PNG terpotong dan game macet di layar judul.

## Layar diagnostik
Build ini menampilkan overlay hijau di atas layar game: fps, layar aktif, posisi thread game, dan log terakhir
(error suara/gambar/resource). Tahan 1 detik di area game untuk menyembunyikan/menampilkannya.
