package com.arcadiagames.tv.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StrictMode
import java.io.File

/**
 * Emulador separado (app instalado na TV), do jeito que o HyperSpin para Android faz:
 * cada sistema tem um arquivo Settings_Android/<Sistema>.ini com
 *   exe=<pacote>/<atividade>      app que abre o jogo
 *   parameters=cores/<core>.so    (RetroArch) qual core usar
 *   rompath=Roms/<Sistema>/roms    onde estão os jogos
 *   romextension=zip,cue           extensões aceitas
 */
data class ExternalLauncher(
    val packageName: String,
    val activity: String?,
    val retroArchCore: String? = null,
) {
    val appName: String get() = KNOWN[packageName]?.first ?: packageName
    val isMame4droid: Boolean get() = packageName.startsWith("com.seleuco.mame4d")
    val isRetroArch: Boolean get() = packageName.startsWith("com.retroarch")

    /** Abre o jogo no app. Retorna false se o app não estiver instalado. */
    fun launch(context: Context, rom: File): Boolean {
        // Os emuladores antigos (MAME4droid 0.139, Reicast...) só entendem caminho de arquivo (file://).
        runCatching { StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build()) }
        val candidates = buildList {
            add(this@ExternalLauncher)
            // Pacotes que mudaram de nome: tenta as versões atuais também.
            ALTERNATIVES[packageName]?.forEach { add(it) }
        }
        for (l in candidates) {
            val intent = l.intentFor(context, rom) ?: continue
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    @Suppress("UNUSED_PARAMETER")
    private fun intentFor(context: Context, rom: File): Intent? {
        val uri = Uri.fromFile(rom)
        val intent = when {
            isRetroArch -> Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(packageName, "com.retroarch.browser.retroactivity.RetroActivityFuture")
                putExtra("ROM", rom.absolutePath)
                retroArchCore?.let { putExtra("LIBRETRO", "/data/data/$packageName/cores/$it") }
                putExtra("CONFIGFILE", "${Environment.getExternalStorageDirectory()}/Android/data/$packageName/files/retroarch.cfg")
                putExtra("QUITFOCUS", "")
            }
            packageName.startsWith("org.dolphinemu") -> Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(packageName, "org.dolphinemu.dolphinemu.ui.main.MainActivity")
                putExtra("AutoStartFile", rom.absolutePath)
                putExtra("AutoStartFiles", arrayOf(rom.absolutePath))
            }
            else -> Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                val act = activity
                if (act != null) component = ComponentName(packageName, act) else setPackage(packageName)
                putExtra("ROM", rom.absolutePath)
            }
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** Abre a página do app na loja, para instalar. */
    fun openStore(context: Context) {
        val pkg = STORE_PACKAGE[packageName] ?: packageName
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
        } catch (_: Exception) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    companion object {
        /** Pacote -> (nome para mostrar, observação). */
        val KNOWN = mapOf(
            "com.seleuco.mame4droid" to ("MAME4droid (0.139u1)" to "Aponte a pasta de ROMs dele para Hyperspin/Roms/MAME/roms"),
            "com.seleuco.mame4d2024" to ("MAME4droid 2024" to null),
            "com.retroarch" to ("RetroArch" to null),
            "com.retroarch.aarch64" to ("RetroArch (64 bits)" to null),
            "com.retroarch.ra32" to ("RetroArch (32 bits)" to null),
            "org.dolphinemu.dolphinemu" to ("Dolphin" to null),
            "com.flycast.emulator" to ("Flycast" to null),
            "com.reicast.emulator" to ("Flycast" to null),
            "com.explusalpha.MsxEmu" to ("MSX.emu" to null),
            "org.yabasanshiro" to ("YabaSanshiro" to null),
            "com.epsxe.ePSXe" to ("ePSXe" to null),
            "org.ppsspp.ppsspp" to ("PPSSPP" to null),
            "com.explusalpha.Snes9xPlus" to ("Snes9x EX+" to null),
            "com.explusalpha.MdEmu" to ("MD.emu" to null),
            "com.fastemulator.gba" to ("My Boy!" to null),
            "com.github.stenzek.duckstation" to ("DuckStation" to null),
            "xyz.aethersx2.android" to ("AetherSX2" to null),
            "com.aethersx2.android" to ("AetherSX2" to null),
            "com.mupen64plusae.v3.fzurita" to ("Mupen64Plus FZ" to null),
            "org.citra.citra_emu" to ("Citra" to null),
            "com.dsemu.drastic" to ("DraStic" to null),
        )

        /** Apps descontinuados ou com nome novo: tenta os substitutos. */
        private val ALTERNATIVES = mapOf(
            "com.reicast.emulator" to listOf(ExternalLauncher("com.flycast.emulator", "com.flycast.emulator.MainActivity")),
            "com.retroarch" to listOf(ExternalLauncher("com.retroarch.aarch64", null), ExternalLauncher("com.retroarch.ra32", null)),
            "xyz.aethersx2.android" to listOf(ExternalLauncher("xyz.aethersx2.android", "xyz.aethersx2.android.EmulationActivity")),
        )

        /** Na loja, instala o substituto atual. */
        private val STORE_PACKAGE = mapOf(
            "com.reicast.emulator" to "com.flycast.emulator",
        )

        /** Lê Settings_Android/<Sistema>.ini do HyperSpin. */
        fun readIni(file: File): IniSettings? = runCatching {
            if (!file.isFile) return null
            val values = HashMap<String, String>()
            file.readLines().forEach { raw ->
                val line = raw.trim()
                if (line.startsWith(";") || line.startsWith("[") || !line.contains('=')) return@forEach
                val key = line.substringBefore('=').trim().lowercase()
                val value = line.substringAfter('=').trim()
                // Só a primeira ocorrência (a seção [exe info] vem antes da de vídeo, que repete "path").
                if (!values.containsKey(key)) values[key] = value
            }
            val exe = values["exe"]?.trim().orEmpty()
            val launcher = if (exe.contains('/') && exe.contains('.') && !exe.contains('\\') && !exe.endsWith(".exe", true)) {
                val pkg = exe.substringBefore('/').trim()
                var act = exe.substringAfter('/').trim().takeIf { it.isNotEmpty() }
                if (act != null && act.startsWith(".")) act = pkg + act
                val core = values["parameters"]?.trim()?.takeIf { it.endsWith(".so") }?.substringAfterLast('/')
                ExternalLauncher(pkg, act, core)
            } else null
            IniSettings(
                launcher = launcher,
                romPath = values["rompath"]?.trim()?.takeIf { it.isNotEmpty() },
                extensions = values["romextension"].orEmpty().split(',').map { it.trim().lowercase().removePrefix(".") }
                    .filter { it.isNotEmpty() }.toSet(),
            )
        }.getOrNull()
    }
}

data class IniSettings(val launcher: ExternalLauncher?, val romPath: String?, val extensions: Set<String>)
