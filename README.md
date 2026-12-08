# Muse Multi-Panel

Dashboard multi-akun untuk muse.ai: buka beberapa akun muse.ai sekaligus
dalam satu layar, tanpa saling logout. Setiap akun berjalan di **profil
WebView sendiri** (Multi-Profile WebView, AndroidX WebKit) — cookies,
localStorage, dan sesi login terisolasi penuh. Login di satu akun tidak
menimpa akun lain.

Aplikasi Android native: **Kotlin + Jetpack Compose (Material 3)**.

## Fitur

- **Isolasi sesi penuh** — tiap akun = 1 profil `ProfileStore` (cookies,
  localStorage, cache terpisah). Login dilakukan manual di tiap panel;
  aplikasi **tidak pernah** meminta, menyimpan, atau meng-hardcode
  email/password.
- **Persistensi** — daftar akun, akun aktif, dan mode tampilan disimpan di
  DataStore Preferences. Sesi tetap ada saat aplikasi ditutup dan dibuka
  lagi (sesi hidup di penyimpanan profil WebView).
- **Mode Tab Penuh** — satu akun aktif layar penuh + chip switcher cepat
  antar akun. Tombol Back Android kembali ke halaman sebelumnya di panel aktif.
- **Mode Grid Multi-Panel** — semua akun tampil bersamaan dalam grid 2 kolom
  (2–4 akun terlihat sekaligus di layar umum; lebih dari itu bisa di-scroll).
- **Per panel** — tombol Refresh, Hapus Cache Profil (cookies + Web Storage
  profil itu saja, akun lain tidak tersentuh), dan Hapus Akun (dengan dialog
  konfirmasi).
- **WebView lengkap** — JavaScript + DOM Storage aktif, file upload
  (`onShowFileChooser` → pemilih file sistem / kamera), video HTML5
  (hardware acceleration, tanpa keharusan gestur pengguna), popup
  (`window.open`, mis. alur login) ditampung dalam dialog dengan profil
  yang sama, User-Agent standar (tidak diubah) agar tidak diblokir saat login.
- **Fallback yang jelas** — bila perangkat tidak mendukung Multi-Profile,
  aplikasi tetap jalan memakai profil default, dengan banner peringatan
  bahwa sesi tidak terisolasi dalam mode itu.

## Cara build APK

### Syarat

- Android Studio Ladybug (2024.2.1) atau lebih baru — AGP 8.7.3.
- JDK 17.
- Android SDK dengan `compileSdk 35` (Android 15) terinstal.
- Perangkat/emulator Android 8.0+ (minSdk 26). Multi-Profile butuh
  **Android System WebView / Chrome versi modern** — aplikasi memeriksa
  dukungan ini saat jalan (`WebViewFeature.MULTI_PROFILE`).

### Build

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

atau dari Android Studio: **Build → Build App Bundle(s) / APK(s) →
Build APK(s)**.

> Catatan: proyek ini ditulis di mesin tanpa Android SDK, jadi build
> belum dijalankan di sini. Build pertama membutuhkan unduhan Gradle +
> dependensi (± beberapa menit, perlu internet).

### Install

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Cara pakai

1. Buka aplikasi, tekan **+ Tambah Akun**, isi nama (mis. "Akun Utama").
   URL awal default `https://muse.ai/login`.
2. Login manual di dalam panel seperti di browser biasa.
3. Tambah akun lain dengan cara yang sama — tiap akun login terpisah.
4. Pindah mode lewat tombol **Tab / Grid** di atas layar; pindah akun lewat
   chip nama akun (mode Tab).
5. Per panel: **Refresh** untuk muat ulang, **Hapus Cache Profil** untuk
   logout + bersihkan cookies akun itu saja, **Hapus Akun** untuk menghapus
   akun beserta datanya.

## Batasan yang diketahui

- **Penghapusan profil adalah aturan platform**: profil WebView yang sudah
  pernah dimuat di proses yang sedang berjalan tidak bisa dihapus sampai
  proses di-restart (`ProfileStore.deleteProfile` melempar
  `IllegalStateException`). Karena itu, saat akun dihapus, aplikasi mencoba
  hapus profilnya; bila gagal karena alasan ini, profil ditandai
  "pending delete" dan dihapus otomatis pada cold start berikutnya
  (sebelum WebView pertama dibuat). Akun sudah hilang dari daftar seketika.
- **Mode Grid berat**: 4 WebView aktif bersamaan memakan RAM cukup besar.
  Di perangkat RAM kecil, batasi 2–3 akun di grid.
- **Sesi login** mengikuti aturan situs muse.ai sendiri (bila situs
  mengakhiri sesi dari server, login ulang tetap diperlukan).
- **WebView lama**: perangkat dengan System WebView sangat lama tidak
  mendukung `MULTI_PROFILE` → aplikasi jalan dalam mode fallback
  single-profile (banner peringatan tampil). Perbarui System WebView /
  Chrome di Play Store untuk mengaktifkan isolasi.
- Aplikasi ini **bukan** aplikasi resmi muse.ai dan tidak berafiliasi
  dengannya; muse.ai adalah merek pemiliknya masing-masing.

## Struktur file

```
muse-multi-panel/
├── settings.gradle.kts
├── build.gradle.kts                 # plugin AGP 8.7.3 + Kotlin 2.0.21
├── gradle.properties
├── gradle/wrapper/gradle-wrapper.properties   # Gradle 8.11.1
├── .gitignore
├── README.md
└── app/
    ├── build.gradle.kts             # namespace com.teja.musemultipanel,
    │                                # compileSdk 35, minSdk 26,
    │                                # androidx.webkit:webkit:1.18.0
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml      # INTERNET, media, CAMERA, FileProvider
        ├── java/com/teja/musemultipanel/
        │   ├── MainActivity.kt          # entry point + launcher file chooser
        │   ├── MuseMultiPanelApp.kt     # hapus profil tertunda saat start
        │   ├── data/
        │   │   ├── Account.kt           # model akun
        │   │   ├── AccountRepository.kt # DataStore CRUD + Flow
        │   │   └── ProfileManager.kt    # wrapper ProfileStore/WebViewCompat
        │   └── ui/
        │       ├── MultiPanelViewModel.kt
        │       ├── DashboardScreen.kt   # layar utama (Tab/Grid, dialog)
        │       ├── components/
        │       │   ├── MuseWebView.kt   # AndroidView + WebView + popup
        │       │   └── AccountPanel.kt  # header + WebView per akun
        │       └── theme/
        │           ├── Theme.kt
        │           ├── Color.kt
        │           └── Type.kt
        └── res/
            ├── values/strings.xml
            ├── values/themes.xml
            ├── values/ic_launcher_background.xml
            ├── drawable/ic_launcher_foreground.xml
            ├── mipmap-anydpi-v26/ic_launcher.xml
            ├── mipmap-anydpi-v26/ic_launcher_round.xml
            └── xml/file_paths.xml       # FileProvider untuk foto kamera
```

## Referensi API (terverifikasi)

- Multi-Profile WebView diperkenalkan di `androidx.webkit:webkit:1.9.0`
  (Nov 2023); proyek ini memakai stabil terbaru **1.18.0** (Okt 2026).
- `ProfileStore.getInstance()`, `getOrCreateProfile(name)`,
  `getProfile(name)`, `getAllProfileNames()`, `deleteProfile(name)` —
  semua `@RequiresFeature(MULTI_PROFILE)`, `@UiThread`.
- `WebViewCompat.setProfile(webView, profileName: String)` — dipanggil
  sebelum WebView dipakai apa pun (sebelum `loadUrl`); profil dibuat
  otomatis bila belum ada.
- Sumber: referensi resmi Android Developers
  (`developer.android.com/reference/androidx/webkit/ProfileStore`,
  `.../WebViewCompat`) dan catatan rilis Jetpack WebKit 1.9.0.
