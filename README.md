# Session Switcher

Aplikasi Android (Kotlin + Jetpack Compose) untuk mengelola banyak akun pribadi di beberapa aplikasi web (seperti **Muse** `https://muse.ai` dan **Claude** `https://claude.ai`) dalam satu tempat, dengan **isolasi profil WebView penuh** untuk setiap akun.

---

## Prinsip Utama & Privasi

- **Profil WebView Terpisah (`ProfileStore`)**: Setiap akun menggunakan profil WebView sendiri melalui `androidx.webkit` (`ProfileStore` dan `WebViewCompat.setProfile`) sebelum URL dimuat. Cookie, cache, dan penyimpanan situs tidak saling tercampur.
- **Proteksi `MULTI_PROFILE`**: Jika versi *Android System WebView* di perangkat belum mendukung `WebViewFeature.MULTI_PROFILE`, aplikasi menampilkan peringatan dan **tidak membuka sesi dengan cookie tercampur**.
- **Tanpa Password**: Aplikasi tidak pernah meminta atau menyimpan kata sandi. Proses login dilakukan langsung di halaman web masing-masing profil.
- **Tanpa Ganti Akun Otomatis**: Tidak ada perpindahan akun otomatis dalam kondisi apa pun, termasuk saat batas penggunaan (limit) tercapai.
- **Data Lokal Saja**: Daftar aplikasi, akun, dan pembacaan usage Muse disimpan lokal di perangkat tanpa mengirim data ke server luar.

---

## Ringkasan Fitur (Tahap 1–4)

### Tahap 1 — Fondasi Isolasi Profil
- Tambah, ubah, dan hapus aplikasi web (nama & URL HTTPS) beserta akun di dalamnya.
- Login manual di profil WebView terpisah untuk setiap akun.
- Pindah tab instan tanpa memuat ulang WebView (maksimal **4 tab WebView aktif** sekaligus; tab terlama diistirahatkan otomatis dengan login tetap tersimpan).
- Keluar (logout) atau hapus akun ikut menghapus cookie, cache, dan data profilnya dengan dialog konfirmasi.

### Tahap 2 — Organisasi, Keamanan & Produktivitas
- **Label & warna per akun** (mis. Kuliah, Proyek, Pribadi, Kerja) yang tampil di tab akun serta garis penanda tipis di atas halaman web.
- **Kunci aplikasi** menggunakan `BiometricPrompt` (sidik jari/wajah) dengan cadangan PIN/pola perangkat.
- **Upload file** lewat `onShowFileChooser`.
- **Download file** ke folder `Download` perangkat menggunakan cookie dari profil akun aktif (bukan cookie global bersama).
- Kolom **Tempel link login** untuk membuka tautan HTTPS login/magic link langsung di dalam profil akun yang sedang aktif.

### Tahap 3 — Multitasking, Berbagi & Backup
- **Mode ganda**: menampilkan dua akun secara atas–bawah dengan garis pembatas yang bisa digeser.
- **Foreground service & notifikasi**: membantu menjaga hingga 4 tab WebView tetap hidup saat pengguna berpindah aplikasi, lengkap dengan tombol *Buka* dan *Hentikan*.
- **Hibernasi manual per akun**: menutup WebView untuk menghemat memori sambil menjaga data login dan cookie tetap tersimpan.
- **Bagikan ke akun** (*share intent*): menerima teks atau file dari aplikasi lain lalu memilih akun tujuan, **tanpa mengirim pesan secara otomatis**.
- **Backup & Restore JSON**: mengekspor/mengimpor daftar aplikasi dan akun (hanya nama aplikasi, URL, nama akun, label, dan warna — tanpa password maupun cookie).

### Tahap 4 — Monitoring Usage Muse
- Tombol **Cek usage** pada setiap akun Muse (`muse.ai`): mencoba membuka `Settings > General > Usage` secara otomatis di profil akun tersebut, atau menampilkan panduan agar pengguna membukanya sendiri lalu menekan **Baca**.
- Membaca teks halaman `muse.ai` secara lokal via `evaluateJavascript` untuk mengambil **persen terpakai**, **tanggal reset**, dan **sisa token** (jika tersedia).
- Jika nilai tidak ditemukan, aplikasi menuliskan **"Tidak terbaca"** — tidak pernah menebak dan tidak mengirim data ke mana pun.
- **Progress bar** dan **waktu terakhir dicek** langsung di tab akun Muse.
- **Layar ringkasan Muse** yang menampilkan seluruh akun Muse terurut dari jadwal reset terdekat.
- **Pengingat notifikasi reset** menggunakan **WorkManager** saat tanggal reset yang terbaca telah tiba.

---

## Desain Antarmuka

- Tema **Dark Neumorphism** dengan latar `#262A33`, teks `#E6E9F0`, dan aksen `#7DA2FF`.
- *Floating dockbar* dengan 4 menu utama: **Sesi**, **Muse**, **Akun**, dan **Status**.
- Tab akun berada di atas; tab aktif ditandai kombinasi **warna + garis indikator** (bukan bayangan saja).
- Target sentuh minimal `48dp`, jarak antar elemen minimal `8dp`, kontras teks minimal `4.5:1`.
- Ikon vektor dengan label jelas, animasi tekan `150ms` yang menghormati pengaturan kurangi animasi (*reduced motion*).

---

## Teknologi & Struktur Proyek

- **Bahasa & UI**: Kotlin, Jetpack Compose, Material Design 3
- **WebView & Isolasi**: `androidx.webkit` (`1.18.0` — `ProfileStore`, `WebViewCompat`)
- **Penyimpanan Lokal**: Room (`2.7.0`), DataStore Preferences (`1.1.7`)
- **Keamanan & Latar Belakang**: `androidx.biometric` (`1.1.0`), WorkManager (`2.10.0`), Foreground Service (`specialUse`)
- **Konfigurasi SDK**: `minSdk 24`, `targetSdk 37`, `compileSdk 37`

```text
app/src/main/java/com/example/
├── MainActivity.kt          # Entry point, share intent, file chooser, BiometricPrompt
├── SessionSwitcherApp.kt    # Inisialisasi aplikasi & repositori
├── data/                    # Room database, DAO, entity, preferensi, validasi URL, backup JSON
├── muse/                    # Parser teks lokal & worker pengingat reset Muse
├── security/                # Helper BiometricPrompt & PIN perangkat
├── service/                 # Foreground service penjaga sesi WebView aktif
├── webview/                 # Pengelola profil WebView terisolasi, upload/download, JS reader
└── ui/
    ├── SessionViewModel.kt  # Manajemen state MVVM
    ├── components/          # Komponen neumorphism, dialog akun/aplikasi, dialog bagikan
    ├── screens/             # Layar Sesi, Muse, Kelola Akun, Status, dan Kunci
    └── theme/               # Color, Type, dan Theme
```

---

## Persyaratan Menjalankan

1. **Android Studio** terbaru dengan JDK 11+ dan Android SDK 37.
2. Perangkat atau emulator Android dengan **Android System WebView** yang mendukung `MULTI_PROFILE` agar fitur isolasi akun aktif.
3. Build dan jalankan modul `app` seperti proyek Android Gradle standar (`./gradlew :app:assembleDebug`).
