package com.teja.musemultipanel.ui

import android.app.Application
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teja.musemultipanel.data.Account
import com.teja.musemultipanel.data.AccountRepository
import com.teja.musemultipanel.data.ProfileManager
import com.teja.musemultipanel.data.ViewMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * State dashboard: daftar akun (dari DataStore), akun aktif, mode tampilan,
 * serta status loading/judul/URL terakhir per panel.
 *
 * WebView TIDAK disimpan di sini — tiap panel membuat dan menghancurkan
 * WebView-nya sendiri lewat AndroidView. Sesi login tetap selamat karena
 * hidup di penyimpanan profil WebView (on-disk), bukan di objek WebView.
 * Ganti mode Tab/Grid atau ganti akun hanya me-reload halaman, tidak logout.
 */
class MultiPanelViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AccountRepository(application)
    val profileManager = ProfileManager(application)

    val isMultiProfileSupported: Boolean = profileManager.isMultiProfileSupported

    val accounts: StateFlow<List<Account>> = repository.accountsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeAccountId: StateFlow<String?> = repository.activeAccountIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val viewMode: StateFlow<ViewMode> = repository.viewModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ViewMode.TAB)

    /** Status loading per akun: id akun -> sedang memuat halaman. */
    val loadingStates = mutableStateMapOf<String, Boolean>()

    /** Judul halaman terakhir per akun. */
    val pageTitles = mutableStateMapOf<String, String>()

    /** Pesan error pemuatan halaman per akun. Tampil di dalam panel (kartu
     *  error + tombol Muat Ulang), bukan cuma snackbar yang hilang sendiri —
     *  supaya panel tidak pernah diam-diam putih polos saat halaman gagal
     *  dimuat. */
    val pageErrors = mutableStateMapOf<String, String>()

    /** URL terakhir per akun (dipakai untuk memulihkan posisi & persist). */
    val currentUrls = mutableStateMapOf<String, String>()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _infoMessage = MutableStateFlow<String?>(null)
    val infoMessage: StateFlow<String?> = _infoMessage.asStateFlow()

    fun addAccount(name: String, url: String) {
        viewModelScope.launch {
            val account = repository.addAccount(name, url)
            repository.setActiveAccountId(account.id)
            _infoMessage.value =
                "Akun \"${account.name}\" ditambahkan. Silakan login di panelnya."
        }
    }

    fun deleteAccount(account: Account) {
        viewModelScope.launch {
            repository.removeAccount(account.id)
            loadingStates.remove(account.id)
            pageTitles.remove(account.id)
            currentUrls.remove(account.id)
            pageErrors.remove(account.id)
            when (val result = profileManager.deleteProfile(account.profileName)) {
                ProfileManager.DeleteResult.Deleted ->
                    _infoMessage.value = "Akun \"${account.name}\" dihapus beserta datanya."
                ProfileManager.DeleteResult.Deferred -> {
                    // Profil pernah dimuat di proses ini; data dibersihkan
                    // pada cold start berikutnya (lihat ProfileManager).
                    repository.addPendingDelete(account.profileName)
                    _infoMessage.value =
                        "Akun \"${account.name}\" dihapus. Data profil akan dibersihkan " +
                            "saat aplikasi dibuka ulang."
                }
                ProfileManager.DeleteResult.Unsupported ->
                    _infoMessage.value = "Akun \"${account.name}\" dihapus dari daftar."
                is ProfileManager.DeleteResult.Failed ->
                    _errorMessage.value =
                        "Akun dihapus dari daftar, tapi data profil gagal dibersihkan: " +
                            result.message
            }
        }
    }

    fun setActiveAccount(id: String) {
        viewModelScope.launch { repository.setActiveAccountId(id) }
    }

    fun setViewMode(mode: ViewMode) {
        viewModelScope.launch { repository.setViewMode(mode) }
    }

    fun setLoading(accountId: String, loading: Boolean) {
        loadingStates[accountId] = loading
    }

    fun setPageTitle(accountId: String, title: String) {
        pageTitles[accountId] = title
    }

    fun onUrlChanged(accountId: String, url: String) {
        currentUrls[accountId] = url
        viewModelScope.launch { repository.updateAccountUrl(accountId, url) }
    }

    /**
     * Hapus cookies + Web Storage milik profil akun (sesi login akun itu ikut
     * terhapus; akun lain tidak tersentuh). [onDone] dipanggil setelah
     * pembersihan selesai — pemanggil biasanya me-reload panel.
     */
    fun clearProfileData(account: Account, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            profileManager.clearProfileData(account.profileName)
            _infoMessage.value =
                "Cache & cookies \"${account.name}\" dibersihkan. Silakan login ulang."
            onDone()
        }
    }

    fun setPageError(accountId: String, message: String) {
        pageErrors[accountId] = message
    }

    fun clearPageError(accountId: String) {
        pageErrors.remove(accountId)
    }

    fun showError(message: String) {
        _errorMessage.value = message
    }

    fun consumeError() {
        _errorMessage.value = null
    }

    fun consumeInfo() {
        _infoMessage.value = null
    }
}
