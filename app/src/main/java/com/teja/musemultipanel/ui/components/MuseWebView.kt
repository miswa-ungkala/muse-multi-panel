package com.teja.musemultipanel.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.teja.musemultipanel.data.Account
import com.teja.musemultipanel.data.ProfileManager

/**
 * Pegangan ke WebView milik satu panel. Dibuat per panel dengan
 * `remember(account.id)` dan diisi oleh [MuseWebView] saat WebView dibuat.
 * Dipakai tombol header panel (Refresh / Hapus Cache) tanpa menyimpan
 * WebView di ViewModel.
 */
class MuseWebViewState {
    var webView: WebView? = null
        internal set

    val canGoBack: Boolean get() = webView?.canGoBack() == true

    fun reload() {
        webView?.reload()
    }

    fun clearCache() {
        webView?.clearCache(true)
    }

    fun goBack(): Boolean {
        val wv = webView ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }
}

/**
 * Satu WebView muse.ai yang terikat ke profil akun ([Account.profileName]).
 *
 * Konfigurasi:
 * - JavaScript + DOM Storage aktif, file upload lewat [WebChromeClient.onShowFileChooser]
 *   (diteruskan ke Activity lewat [onFileChooserRequest]).
 * - Video HTML5: hardware acceleration + mediaPlaybackRequiresUserGesture = false.
 * - User-Agent dibiarkan default (standar) agar tidak diblokir saat login.
 * - Link http/https dibuka di WebView yang sama; skema lain (tel:, mailto:,
 *   intent:) dilempar ke aplikasi luar.
 * - `window.open` (popup, mis. alur login) ditampung di WebView popup dalam
 *   dialog, dengan profil yang sama.
 *
 * Siklus hidup: WebView dibuat di factory AndroidView dan DIHANCURKAN di
 * onRelease (saat panel hilang dari komposisi — ganti mode, ganti akun,
 * hapus akun). Sesi tidak hilang karena cookies/storage hidup di profil
 * WebView (on-disk); panel berikutnya yang dibuat dengan profil yang sama
 * langsung kembali dalam keadaan login.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MuseWebView(
    account: Account,
    profileManager: ProfileManager,
    state: MuseWebViewState,
    handleBack: Boolean,
    onLoadingChanged: (Boolean) -> Unit,
    onTitleChanged: (String) -> Unit,
    onUrlChanged: (String) -> Unit,
    onError: (String) -> Unit,
    onFileChooserRequest: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Unit,
    modifier: Modifier = Modifier
) {
    var popupWebView by remember { mutableStateOf<WebView?>(null) }

    if (handleBack) {
        BackHandler(enabled = state.canGoBack) { state.goBack() }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val webView = profileManager.createWebView(account.profileName)
                webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    allowFileAccess = true
                    allowContentAccess = true
                    mediaPlaybackRequiresUserGesture = false
                    setSupportMultipleWindows(true)
                    javaScriptCanOpenWindowsAutomatically = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    // User-Agent sengaja TIDAK diubah: UA standar paling aman
                    // untuk login muse.ai.
                }
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        onLoadingChanged(true)
                        onUrlChanged(url)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        onLoadingChanged(false)
                        onUrlChanged(url)
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        if (request.isForMainFrame) {
                            onLoadingChanged(false)
                            onError("Gagal memuat halaman: ${error.description}")
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView,
                        request: WebResourceRequest,
                        errorResponse: WebResourceResponse
                    ) {
                        // PENTING: error HTTP (404/500/dll) TIDAK memanggil
                        // onReceivedError — tanpa override ini halaman error
                        // tampil sebagai panel putih polos tanpa pesan apa pun.
                        if (request.isForMainFrame) {
                            onLoadingChanged(false)
                            onError(
                                "Halaman gagal dimuat (HTTP ${errorResponse.statusCode}). " +
                                    "Periksa koneksi lalu tekan Muat Ulang."
                            )
                        }
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        val url = request.url.toString()
                        return if (url.startsWith("http://") || url.startsWith("https://")) {
                            false // tetap di dalam WebView
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                            true
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail
                    ): Boolean {
                        onLoadingChanged(false)
                        onError("Renderer WebView crash. Tekan Refresh untuk memuat ulang.")
                        return true // renderer sudah ditangani; jangan crash aplikasi
                    }
                }
                webView.webChromeClient = object : WebChromeClient() {
                    override fun onReceivedTitle(view: WebView, title: String?) {
                        if (!title.isNullOrBlank()) onTitleChanged(title)
                    }

                    override fun onShowFileChooser(
                        webView: WebView,
                        filePathCallback: ValueCallback<Array<Uri>>,
                        fileChooserParams: FileChooserParams
                    ): Boolean {
                        onFileChooserRequest(filePathCallback, fileChooserParams)
                        return true
                    }

                    override fun onCreateWindow(
                        view: WebView,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: android.os.Message
                    ): Boolean {
                        // Popup (mis. jendela login) memakai profil yang sama
                        // supaya sesi di popup sama dengan sesi panel.
                        val popup = profileManager.createWebView(account.profileName)
                        popup.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            setSupportMultipleWindows(true)
                        }
                        popup.webViewClient = WebViewClient()
                        val transport = resultMsg.obj as WebView.WebViewTransport
                        transport.webView = popup
                        resultMsg.sendToTarget()
                        popupWebView = popup
                        return true
                    }
                }
                state.webView = webView
                webView.loadUrl(account.url)
                webView
            },
            onRelease = { webView ->
                runCatching {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                }
                webView.destroy()
                state.webView = null
            }
        )
    }

    // Dialog popup (window.open). Ditutup -> popup dilepas dari parent lalu dihancurkan.
    popupWebView?.let { popup ->
        AlertDialog(
            onDismissRequest = { closePopup(popup) { popupWebView = null } },
            confirmButton = {
                TextButton(onClick = { closePopup(popup) { popupWebView = null } }) {
                    Text("Tutup")
                }
            },
            text = {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { popup },
                    onRelease = { /* dihancurkan eksplisit di closePopup */ }
                )
            }
        )
    }
}

private fun closePopup(popup: WebView, onClosed: () -> Unit) {
    (popup.parent as? ViewGroup)?.removeView(popup)
    popup.destroy()
    onClosed()
}
