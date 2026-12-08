package com.teja.musemultipanel

import android.app.Application
import com.teja.musemultipanel.data.AccountRepository
import com.teja.musemultipanel.data.ProfileManager
import kotlinx.coroutines.runBlocking

/**
 * Membersihkan profil WebView yang penghapusannya tertunda dari sesi
 * sebelumnya. HARUS selesai sebelum WebView pertama dibuat: profil yang
 * sudah dimuat ke memori tidak bisa dihapus sampai proses di-restart
 * (aturan platform, lihat ProfileManager). Karena itu dibaca & dihapus di
 * sini secara blocking — datanya kecil (daftar nama profil) dan hanya
 * terjadi saat aplikasi mulai.
 */
class MuseMultiPanelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        runBlocking {
            ProfileManager(this@MuseMultiPanelApp)
                .deletePendingProfiles(AccountRepository(this@MuseMultiPanelApp))
        }
    }
}
