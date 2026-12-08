package com.teja.musemultipanel.data

import android.content.Context
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Pembungkus API Multi-Profile WebView (androidx.webkit).
 *
 * API yang dipakai (terverifikasi dari referensi resmi Android Developers,
 * androidx.webkit 1.18.0 — API multi-profile diperkenalkan di 1.9.0):
 * - [WebViewFeature.isFeatureSupported] + [WebViewFeature.MULTI_PROFILE]
 * - [ProfileStore.getInstance]
 * - [ProfileStore.getOrCreateProfile] / [ProfileStore.getProfile] /
 *   [ProfileStore.getAllProfileNames] / [ProfileStore.deleteProfile]
 * - [WebViewCompat.setProfile] (menerima NAMA profil berupa String, wajib
 *   dipanggil sebelum WebView dipakai apa pun — sebelum loadUrl, sebelum
 *   evaluateJavascript, sebelum getProfile; profil dibuat otomatis bila
 *   belum ada)
 * - [Profile.getCookieManager] / [Profile.getWebStorage] untuk membersihkan
 *   data milik satu profil saja.
 *
 * Aturan platform yang WAJIB dihormati (dari dokumentasi ProfileStore):
 * deleteProfile melempar IllegalStateException bila masih ada WebView yang
 * hidup untuk profil itu, ATAU bila profil pernah dimuat di proses ini lewat
 * getOrCreateProfile/getProfile. Karena itu penghapusan profil yang sudah
 * dipakai tidak bisa dilakukan dalam proses yang sama — aplikasi menandai
 * profil tersebut sebagai "pending delete" dan menghapusnya pada cold start
 * berikutnya, sebelum WebView pertama dibuat (lihat [deletePendingProfiles]).
 */
class ProfileManager(private val context: Context) {

    /**
     * True bila perangkat + versi System WebView mendukung multi-profile.
     * Dicek di runtime; bila false, aplikasi jalan dalam mode fallback
     * (semua akun memakai profil default yang sama — sesi TIDAK terisolasi).
     */
    val isMultiProfileSupported: Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    /** Ambil profil yang sudah ada, atau buat bila belum ada. Null bila tidak didukung. */
    fun getOrCreateProfile(name: String): Profile? {
        if (!isMultiProfileSupported) return null
        return runCatching { ProfileStore.getInstance().getOrCreateProfile(name) }.getOrNull()
    }

    fun getAllProfileNames(): List<String> {
        if (!isMultiProfileSupported) return emptyList()
        return runCatching { ProfileStore.getInstance().getAllProfileNames() }
            .getOrDefault(emptyList())
    }

    sealed interface DeleteResult {
        /** Data profil berhasil dihapus dari perangkat. */
        data object Deleted : DeleteResult

        /** Profil masih termuat di memori proses ini; hapus di cold start berikutnya. */
        data object Deferred : DeleteResult

        /** Perangkat tidak mendukung multi-profile. */
        data object Unsupported : DeleteResult

        data class Failed(val message: String) : DeleteResult
    }

    fun deleteProfile(name: String): DeleteResult {
        if (!isMultiProfileSupported) return DeleteResult.Unsupported
        return try {
            if (ProfileStore.getInstance().deleteProfile(name)) {
                DeleteResult.Deleted
            } else {
                DeleteResult.Failed("deleteProfile mengembalikan false untuk \"$name\"")
            }
        } catch (e: IllegalStateException) {
            // Masih ada WebView hidup untuk profil ini, atau profil pernah
            // dimuat di proses ini. Penghapusan ditunda ke cold start.
            DeleteResult.Deferred
        } catch (e: UnsupportedOperationException) {
            DeleteResult.Unsupported
        } catch (e: Exception) {
            DeleteResult.Failed(e.message ?: e.toString())
        }
    }

    /**
     * Hapus semua profil yang penghapusannya tertunda. WAJIB dipanggil sebelum
     * WebView pertama dibuat (dipanggil dari [com.teja.musemultipanel.MuseMultiPanelApp]
     * saat aplikasi mulai). Profil yang masih Deferred dibiarkan tertunda
     * untuk percobaan berikutnya.
     */
    suspend fun deletePendingProfiles(repository: AccountRepository) {
        if (!isMultiProfileSupported) return
        for (name in repository.getPendingDeleteOnce()) {
            if (deleteProfile(name) != DeleteResult.Deferred) {
                repository.removePendingDelete(name)
            }
        }
    }

    /**
     * Hapus cookies + seluruh data Web Storage milik SATU profil saja
     * (sesi login akun itu ikut terhapus; akun lain tidak tersentuh).
     * Memanggil ini memuat profil ke memori — itu wajar untuk akun yang
     * tetap dipakai; untuk akun yang akan dihapus, pakai [deleteProfile].
     */
    fun clearProfileData(profileName: String) {
        val profile = getOrCreateProfile(profileName) ?: return
        runCatching { profile.cookieManager.removeAllCookies(null) }
        runCatching { profile.webStorage.deleteAllData() }
    }

    /**
     * Buat WebView yang terikat ke profil [profileName]. Bila multi-profile
     * tidak didukung (atau profileName null), WebView memakai profil default.
     *
     * PENTING: [WebViewCompat.setProfile] dipanggil di sini sebagai hal
     * pertama setelah konstruktor WebView, sebelum settings/loadUrl apa pun —
     * sesuai syarat API ("should be called before doing anything else with
     * WebView other than attaching it to the view hierarchy").
     */
    fun createWebView(profileName: String?): WebView {
        val webView = WebView(context.applicationContext)
        if (isMultiProfileSupported && profileName != null) {
            WebViewCompat.setProfile(webView, profileName)
        }
        return webView
    }
}
