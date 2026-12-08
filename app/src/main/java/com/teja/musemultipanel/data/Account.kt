package com.teja.musemultipanel.data

/**
 * Satu akun muse.ai di dashboard.
 *
 * @param id pengenal stabil akun (UUID), dipakai sebagai kunci UI & DataStore.
 * @param name nama tampilan yang diisi pengguna (mis. "Akun Utama", "Akun Jualan").
 * @param profileName nama profil WebView di [androidx.webkit.ProfileStore].
 *   Satu profil = satu penyimpanan cookies/localStorage yang terisolasi penuh.
 *   Nama ini dibuat sekali saat akun ditambahkan dan tidak pernah berubah.
 * @param url URL terakhir yang dibuka panel ini (dipakai untuk memulihkan sesi).
 * @param createdAt waktu akun dibuat (epoch millis).
 *
 * Tidak ada kredensial (email/password) yang disimpan di sini — login selalu
 * dilakukan manual di dalam WebView masing-masing akun.
 */
data class Account(
    val id: String,
    val name: String,
    val profileName: String,
    val url: String,
    val createdAt: Long
) {
    companion object {
        // Halaman utama muse.ai (tombol login ada di halaman ini).
        // JANGAN pakai https://muse.ai/login sebagai URL awal: rute itu
        // mengembalikan halaman kosong di WebView (panel putih polos tanpa
        // error) pada sebagian perangkat — lihat v1.0.1.
        const val DEFAULT_LOGIN_URL = "https://muse.ai/"
        const val DEFAULT_DASHBOARD_URL = "https://muse.ai/dashboard"
    }
}
