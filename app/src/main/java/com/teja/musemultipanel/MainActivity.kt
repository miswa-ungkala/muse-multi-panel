package com.teja.musemultipanel

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.teja.musemultipanel.ui.DashboardScreen
import com.teja.musemultipanel.ui.MultiPanelViewModel
import com.teja.musemultipanel.ui.theme.MuseMultiPanelTheme
import java.io.File

/**
 * Entry point. Selain menampilkan dashboard, Activity ini memiliki semua
 * launcher file chooser untuk WebView:
 *
 * - [WebChromeClient.onShowFileChooser] dipanggil WebView saat halaman
 *   meminta file (mis. unggah video ke muse.ai). Callback + parameternya
 *   diteruskan ke sini lewat [DashboardScreen]; hasil pilihan pengguna
 *   dikembalikan ke WebView lewat [ValueCallback].
 * - Bila halaman meminta capture (kamera), dipakai [ActivityResultContracts.TakePicture]
 *   dengan file sementara di cache + FileProvider (lihat AndroidManifest &
 *   res/xml/file_paths.xml).
 * - Bila pengguna membatalkan / Activity dihancurkan saat chooser terbuka,
 *   callback selalu diberi nilai (null) supaya WebView tidak menggantung.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MultiPanelViewModel by viewModels()

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var cameraImageUri: Uri? = null

    private val pickMultipleLauncher =
        registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            val callback = fileChooserCallback
            fileChooserCallback = null
            callback?.onReceiveValue(uris?.takeIf { it.isNotEmpty() }?.toTypedArray())
        }

    private val pickSingleLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val callback = fileChooserCallback
            fileChooserCallback = null
            callback?.onReceiveValue(uri?.let { arrayOf(it) })
        }

    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val callback = fileChooserCallback
            fileChooserCallback = null
            callback?.onReceiveValue(if (success) cameraImageUri?.let { arrayOf(it) } else null)
        }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchCamera()
            } else {
                deliverFileChooserResult(null)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MuseMultiPanelTheme {
                DashboardScreen(
                    viewModel = viewModel,
                    onFileChooserRequest = { callback, params ->
                        handleFileChooser(callback, params)
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        // Jangan biarkan WebView menunggu selamanya bila Activity mati.
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null
        super.onDestroy()
    }

    private fun handleFileChooser(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ) {
        // Batalkan permintaan sebelumnya bila ada (hanya satu chooser aktif).
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = callback

        if (params.isCaptureEnabled) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                launchCamera()
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
            return
        }

        val acceptTypes = params.acceptTypes.filter { it.isNotBlank() }
        val mimeType = when {
            acceptTypes.isEmpty() -> "*/*"
            acceptTypes.size == 1 -> acceptTypes.first()
            else -> "*/*" // beberapa tipe: biarkan pengguna memilih dari semua file
        }
        if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            pickMultipleLauncher.launch(mimeType)
        } else {
            pickSingleLauncher.launch(mimeType)
        }
    }

    private fun launchCamera() {
        val uploadsDir = File(cacheDir, "uploads").apply { mkdirs() }
        val file = File(uploadsDir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            this,
            "${applicationContext.packageName}.fileprovider",
            file
        )
        cameraImageUri = uri
        takePictureLauncher.launch(uri)
    }

    private fun deliverFileChooserResult(uris: Array<Uri>?) {
        val callback = fileChooserCallback
        fileChooserCallback = null
        callback?.onReceiveValue(uris)
    }
}
