package com.arcadiagames.tv

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.arcadiagames.tv.ui.AppState
import com.arcadiagames.tv.ui.ArcadiaApp
import com.arcadiagames.tv.ui.ArcadiaTheme

class MainActivity : ComponentActivity() {

    private lateinit var state: AppState

    /** Atualiza a biblioteca sozinho quando um pen drive / HD é conectado ou removido. */
    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!state.hasPermission) return
            val connected = intent.action == Intent.ACTION_MEDIA_MOUNTED
            window.decorView.postDelayed({
                state.refresh(if (connected) "Pen drive conectado" else "Pen drive removido")
            }, 1500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.arcadiagames.tv.data.CrashLog.install(this)
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(this).components { add(coil.decode.SvgDecoder.Factory()) }.crossfade(true)
                // cache de imagens pequeno na memória interna (as imagens de verdade ficam no HD)
                .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("image_cache")).maxSizeBytes(40L * 1024 * 1024).build() }
                .build(),
        )
        com.arcadiagames.tv.data.EsThemeStore.cacheDir = java.io.File(cacheDir, "esassets")
        com.arcadiagames.tv.data.EsThemeStore.appUsbDirs = runCatching {
            getExternalFilesDirs(null).filterNotNull().filter { !it.absolutePath.startsWith("/storage/emulated") }
        }.getOrDefault(emptyList())
        state = AppState(this, lifecycleScope)
        // Tudo do Arcadia fica no HD: leva o que estava na memória interna (uma vez, em segundo plano).
        Thread { runCatching { com.arcadiagames.tv.data.ArcadiaPaths.moveInternalToExternal() } }.start()
        checkCrash()
        state.hasPermission = hasStorageAccess()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(this, usbReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        val showIntro = savedInstanceState == null
        setContent {
            ArcadiaTheme {
                var intro by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(showIntro) }
                if (intro) {
                    com.arcadiagames.tv.ui.IntroScreen(onFinished = { intro = false })
                } else {
                    ArcadiaApp(state, onRequestPermission = ::requestStorageAccess)
                }
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbReceiver) }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        window.decorView.postDelayed({ if (!isFinishing) checkCrash() }, 800)
        state.hasPermission = hasStorageAccess()
        state.onResumed()
        state.onBackFromGame()
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        state.hasPermission = hasStorageAccess()
        state.onResumed()
    }

    private fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val attempts = listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
            )
            for (intent in attempts) {
                if (runCatching { startActivity(intent) }.isSuccess) return
            }
            state.showMessage("Abra Configurações › Apps › Arcadia Games e permita o acesso a todos os arquivos.")
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
                REQUEST_STORAGE,
            )
        }
    }

    companion object {
        private const val REQUEST_STORAGE = 10
    }

    /** Se o jogo (ou o app) fechou sem querer, mostra o motivo para corrigir. */
    private fun checkCrash() {
        val crash = com.arcadiagames.tv.data.CrashLog.take(this)
        val crashedGame = com.arcadiagames.tv.data.CrashLog.takeGame(this)
        if (crash != null || crashedGame != null) {
            val log = com.arcadiagames.tv.data.CrashLog.logcatTail()
            runCatching { java.io.File(com.arcadiagames.tv.data.ArcadiaPaths.root, "erro.txt").writeText((crash ?: "") + "\n--- registro ---\n" + log) }
            android.app.AlertDialog.Builder(this)
                .setTitle(if (crashedGame != null) "O jogo \"$crashedGame\" fechou" else "O Arcadia fechou")
                .setMessage(
                    (crash?.lines()?.take(10)?.joinToString("\n")
                        ?: ("O emulador fechou durante o jogo.\n" + log.lines().takeLast(8).joinToString("\n"))) +
                        "\n\nTire uma foto desta tela e mande para o suporte. Também foi salvo em Arcadia/erro.txt."
                )
                .setPositiveButton("OK", null)
                .show()
        }
    }
}
