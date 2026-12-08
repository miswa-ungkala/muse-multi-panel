package com.teja.musemultipanel.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.accountDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "muse_multi_panel_prefs"
)

/** Mode tampilan dashboard. */
enum class ViewMode {
    /** Satu akun aktif layar penuh + switcher cepat. */
    TAB,

    /** 2–4 akun aktif bersamaan dalam grid 2 kolom. */
    GRID
}

/**
 * Menyimpan daftar akun, akun aktif, mode tampilan, dan daftar profil yang
 * penghapusannya tertunda — semuanya di DataStore Preferences (lokal, privat
 * untuk aplikasi). Sesi login sendiri TIDAK disimpan di sini; sesi hidup di
 * penyimpanan tiap profil WebView (cookies/localStorage) dan tetap ada saat
 * aplikasi ditutup lalu dibuka lagi.
 */
class AccountRepository(private val context: Context) {

    private val dataStore: DataStore<Preferences> = context.accountDataStore

    private val accountsKey = stringPreferencesKey("accounts_json")
    private val activeAccountKey = stringPreferencesKey("active_account_id")
    private val viewModeKey = stringPreferencesKey("view_mode")
    private val pendingDeleteKey = stringPreferencesKey("pending_delete_profiles_json")

    val accountsFlow: Flow<List<Account>> = dataStore.data.map { prefs ->
        parseAccounts(prefs[accountsKey])
    }

    val activeAccountIdFlow: Flow<String?> = dataStore.data.map { prefs ->
        prefs[activeAccountKey]?.takeIf { it.isNotBlank() }
    }

    val viewModeFlow: Flow<ViewMode> = dataStore.data.map { prefs ->
        runCatching { ViewMode.valueOf(prefs[viewModeKey] ?: ViewMode.TAB.name) }
            .getOrDefault(ViewMode.TAB)
    }

    val pendingDeleteFlow: Flow<List<String>> = dataStore.data.map { prefs ->
        parseStringList(prefs[pendingDeleteKey])
    }

    suspend fun addAccount(name: String, url: String): Account {
        val id = UUID.randomUUID().toString()
        val account = Account(
            id = id,
            name = name.trim(),
            // 8 karakter hex pertama UUID: aman sebagai nama profil.
            profileName = "muse_" + id.substring(0, 8),
            url = url.trim().ifBlank { Account.DEFAULT_LOGIN_URL },
            createdAt = System.currentTimeMillis()
        )
        dataStore.edit { prefs ->
            val list = parseAccounts(prefs[accountsKey]).toMutableList()
            list.add(account)
            prefs[accountsKey] = accountsToJson(list)
            if (prefs[activeAccountKey].isNullOrBlank()) {
                prefs[activeAccountKey] = account.id
            }
        }
        return account
    }

    suspend fun removeAccount(id: String) {
        dataStore.edit { prefs ->
            val list = parseAccounts(prefs[accountsKey]).filterNot { it.id == id }
            prefs[accountsKey] = accountsToJson(list)
            if (prefs[activeAccountKey] == id) {
                prefs[activeAccountKey] = list.firstOrNull()?.id.orEmpty()
            }
        }
    }

    suspend fun updateAccountUrl(id: String, url: String) {
        dataStore.edit { prefs ->
            val list = parseAccounts(prefs[accountsKey]).map { account ->
                if (account.id == id) account.copy(url = url) else account
            }
            prefs[accountsKey] = accountsToJson(list)
        }
    }

    suspend fun setActiveAccountId(id: String) {
        dataStore.edit { prefs -> prefs[activeAccountKey] = id }
    }

    suspend fun setViewMode(mode: ViewMode) {
        dataStore.edit { prefs -> prefs[viewModeKey] = mode.name }
    }

    /** Tandai profil agar dihapus pada cold start berikutnya (lihat [ProfileManager]). */
    suspend fun addPendingDelete(profileName: String) {
        dataStore.edit { prefs ->
            val list = parseStringList(prefs[pendingDeleteKey]).toMutableList()
            if (!list.contains(profileName)) list.add(profileName)
            prefs[pendingDeleteKey] = JSONArray(list).toString()
        }
    }

    suspend fun removePendingDelete(profileName: String) {
        dataStore.edit { prefs ->
            val list = parseStringList(prefs[pendingDeleteKey]).filterNot { it == profileName }
            prefs[pendingDeleteKey] = JSONArray(list).toString()
        }
    }

    suspend fun getPendingDeleteOnce(): List<String> = pendingDeleteFlow.first()

    // -- Serialisasi JSON (org.json, bawaan Android — tanpa dependensi tambahan) --

    private fun parseAccounts(json: String?): List<Account> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { index ->
                val obj = array.getJSONObject(index)
                // Migrasi v1.0.1: akun lama yang masih menyimpan URL awal
                // https://muse.ai/login dipindah ke https://muse.ai/ (rute /login
                // menampilkan halaman kosong di WebView).
                val rawUrl = obj.optString("url", Account.DEFAULT_LOGIN_URL)
                val url = if (rawUrl == "https://muse.ai/login") {
                    Account.DEFAULT_LOGIN_URL
                } else {
                    rawUrl
                }
                Account(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    profileName = obj.getString("profileName"),
                    url = url,
                    createdAt = obj.optLong("createdAt", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun accountsToJson(list: List<Account>): String {
        val array = JSONArray()
        for (account in list) {
            array.put(
                JSONObject().apply {
                    put("id", account.id)
                    put("name", account.name)
                    put("profileName", account.profileName)
                    put("url", account.url)
                    put("createdAt", account.createdAt)
                }
            )
        }
        return array.toString()
    }

    private fun parseStringList(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { index -> array.getString(index) }
        }.getOrDefault(emptyList())
    }
}
