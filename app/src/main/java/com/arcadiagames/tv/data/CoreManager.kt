package com.arcadiagames.tv.data

import android.content.Context
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gerencia os emuladores (cores libretro) embutidos.
 *
 * Os cores vêm do projeto LemuroidCores (GPL), já compilados e testados com a
 * LibretroDroid. São baixados uma única vez, na primeira vez que um sistema é usado,
 * e ficam guardados dentro do app.
 */
class CoreManager(private val context: Context) {

    private val abi: String
        get() {
            val list = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
            return list.firstOrNull() ?: Build.SUPPORTED_ABIS.first()
        }

    fun coreFile(system: GameSystem): File =
        if (system.buildbot) File(context.filesDir, "cores/buildbot/$abi/${system.coreFile}")
        else File(context.filesDir, "cores/$CORES_VERSION/$abi/${system.coreFile}")

    fun isInstalled(system: GameSystem): Boolean = coreFile(system).let { it.exists() && it.length() > 0 }

    suspend fun download(system: GameSystem, onProgress: (Float) -> Unit): File = lock.withLock { downloadLocked(system, onProgress) }

    private suspend fun downloadLocked(system: GameSystem, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dest = coreFile(system)
        if (dest.exists() && dest.length() > 0) return@withContext dest
        dest.parentFile?.mkdirs()

        if (system.buildbot) {
            // Buildbot oficial do libretro: o core vem compactado em .zip.
            val folder = if (abi.startsWith("arm64")) "arm64-v8a" else if (abi.startsWith("x86_64")) "x86_64" else if (abi.startsWith("x86")) "x86" else "armeabi-v7a"
            val url = "https://buildbot.libretro.com/nightly/android/latest/$folder/${system.core}_libretro_android.so.zip"
            val zip = File(dest.parentFile, dest.name + ".zip.part")
            val tmp = File(dest.parentFile, dest.name + ".part")
            try {
                fetch(url, zip, onProgress)
                java.util.zip.ZipInputStream(zip.inputStream().buffered()).use { input ->
                    while (true) {
                        val entry = input.nextEntry ?: break
                        if (!entry.isDirectory && entry.name.endsWith(".so")) {
                            tmp.outputStream().use { input.copyTo(it) }
                            break
                        }
                    }
                }
                if (tmp.length() < 1024 || !tmp.renameTo(dest)) throw IllegalStateException("Não foi possível salvar o emulador")
            } finally {
                zip.delete(); tmp.delete()
            }
            return@withContext dest
        }

        val url = "https://github.com/Swordfish90/LemuroidCores/raw/$CORES_VERSION/" +
            "lemuroid_core_${system.core}/src/main/jniLibs/$abi/${system.coreFile}"
        val tmp = File(dest.parentFile, dest.name + ".part")
        fetch(url, tmp, onProgress)
        if (!tmp.renameTo(dest)) {
            tmp.delete()
            throw IllegalStateException("Não foi possível salvar o emulador")
        }
        dest
    }

    private fun fetch(url: String, target: File, onProgress: (Float) -> Unit) {
        var connection = URL(url).openConnection() as HttpURLConnection
        var redirects = 0
        while (true) {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("User-Agent", "ArcadiaGames")
            val code = connection.responseCode
            if (code in 300..399 && redirects < 6) {
                val next = connection.getHeaderField("Location") ?: break
                val base = connection.url
                connection.disconnect()
                connection = URL(URL(base, next).toString()).openConnection() as HttpURLConnection
                redirects++
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                throw IllegalStateException("Download falhou (HTTP $code)")
            }
            break
        }
        try {
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    var done = 0L
                    while (input.read(buffer).also { read = it } >= 0) {
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            if (target.length() < 1024) throw IllegalStateException("Arquivo baixado inválido")
            onProgress(1f)
        } catch (e: Throwable) {
            target.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    /** Pasta de arquivos extras do emulador (ex.: PSP) já existe? */
    fun hasAssets(system: GameSystem): Boolean {
        val folder = system.assetsFolder ?: return true
        val dir = File(ArcadiaPaths.bios, folder)
        return dir.isDirectory && (dir.list()?.isNotEmpty() == true)
    }

    /** Baixa e extrai os arquivos extras do emulador para Arcadia/bios/<pasta>. */
    suspend fun downloadAssets(system: GameSystem, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val url = system.assetsUrl ?: return@withContext
        val folder = system.assetsFolder ?: return@withContext
        val zip = File(context.cacheDir, "$folder-assets.zip")
        fetch(url, zip, onProgress)
        val target = File(ArcadiaPaths.bios, folder)
        target.deleteRecursively()
        target.mkdirs()
        try {
            java.util.zip.ZipInputStream(zip.inputStream().buffered()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val out = File(target, entry.name)
                    if (!out.canonicalPath.startsWith(target.canonicalPath)) continue
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { input.copyTo(it) }
                    }
                }
            }
        } catch (e: Throwable) {
            target.deleteRecursively()
            throw e
        } finally {
            zip.delete()
        }
    }

    companion object {
        /** Um download de core por vez (o app pode estar preparando os emuladores em segundo plano). */
        private val lock = kotlinx.coroutines.sync.Mutex()

        /** Versão dos cores do LemuroidCores compatível com a LibretroDroid 0.14.0. */
        const val CORES_VERSION = "1.17.0"
    }
}
