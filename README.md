# Auto App Switcher

Rotasi otomatis antar 1–10 aplikasi: Putaran 1 → Putaran 2 → Putaran 1 → ... sampai STOP
(atau sampai batas siklus yang diatur; 0 = tanpa batas). Hanya ada 2 putaran.

## Cara membuat APK
**A. GitHub Actions (tanpa install apa pun)**
1. Upload seluruh isi folder ini ke repository GitHub baru.
2. Tab Actions → "Build APK" → tunggu selesai → unduh artifact `AutoAppSwitcher-APK` (app-debug.apk).

**B. Android Studio**
1. File → Open → pilih folder ini, tunggu Gradle sync.
2. Build → Build APK(s). Hasil: app/build/outputs/apk/debug/app-debug.apk

## Cara pakai
1. Install APK, buka aplikasi, izinkan notifikasi.
2. Pilih aplikasi (+ Tambah), atur urutan dengan ↑ ↓, ganti dengan ⇄, hapus dengan ✕.
3. Atur durasi Putaran 1 & 2 (detik) dan batas siklus.
4. Aktifkan Accessibility Service "Auto App Switcher" (Pengaturan → Aksesibilitas).
5. Tekan START. Kontrol PAUSE/RESUME/STOP juga ada di notifikasi.
