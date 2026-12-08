package com.teja.musemultipanel.ui.components

import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teja.musemultipanel.data.Account
import com.teja.musemultipanel.ui.MultiPanelViewModel

/**
 * Satu panel akun: header (avatar huruf, nama, judul/URL halaman, indikator
 * loading) + WebView muse.ai + tombol Refresh, Hapus Cache Profil, Hapus Akun.
 *
 * - Refresh: reload halaman (sesi tetap).
 * - Hapus Cache Profil: hapus cookies + Web Storage milik profil akun ini
 *   saja (akun lain tidak tersentuh), lalu reload — akun ini jadi logout.
 * - Hapus Akun: memanggil [onDeleteClick] (Dashboard menampilkan dialog
 *   konfirmasi dulu).
 */
@Composable
fun AccountPanel(
    account: Account,
    viewModel: MultiPanelViewModel,
    handleBack: Boolean,
    onDeleteClick: () -> Unit,
    onFileChooserRequest: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Unit,
    modifier: Modifier = Modifier
) {
    val state = remember(account.id) { MuseWebViewState() }
    val isLoading = viewModel.loadingStates[account.id] == true
    val title = viewModel.pageTitles[account.id]
    val url = viewModel.currentUrls[account.id] ?: account.url
    val pageError = viewModel.pageErrors[account.id]

    Card(
        modifier = modifier,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = account.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = title ?: url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { state.reload() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                }
                IconButton(
                    onClick = {
                        viewModel.clearProfileData(account) {
                            state.clearCache()
                            state.reload()
                        }
                    }
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Hapus Cache Profil")
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(Icons.Filled.Delete, contentDescription = "Hapus Akun")
                }
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (pageError != null) {
                PageErrorCard(
                    message = pageError,
                    onRetry = { state.reload() }
                )
            }

            MuseWebView(
                account = account,
                profileManager = viewModel.profileManager,
                state = state,
                handleBack = handleBack,
                onLoadingChanged = {
                    viewModel.setLoading(account.id, it)
                    if (it) viewModel.clearPageError(account.id)
                },
                onTitleChanged = { viewModel.setPageTitle(account.id, it) },
                onUrlChanged = { viewModel.onUrlChanged(account.id, it) },
                onError = {
                    viewModel.showError(it)
                    viewModel.setPageError(account.id, it)
                },
                onFileChooserRequest = onFileChooserRequest,
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            )
        }
    }
}

/**
 * Kartu error di dalam panel: tampil menetap (bukan snackbar yang hilang
 * sendiri) supaya kegagalan muat halaman selalu terlihat, lengkap dengan
 * tombol Muat Ulang. Tanpa ini, halaman yang gagal dimuat hanya terlihat
 * sebagai panel putih polos.
 */
@Composable
private fun PageErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onRetry) { Text("Muat Ulang") }
        }
    }
}
