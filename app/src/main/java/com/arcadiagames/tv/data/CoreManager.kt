package com.arcadiagames.tv.data

import android.content.Context
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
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
        File(context.filesDir, "cores/$CORES_VERSION/$abi/${system.coreFile}")

    fun isInstalled(system: GameSystem): Boolean = coreFile(system).let { it.exists() && it.length() > 0 }

    suspend fun download(system: GameSystem, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dest = coreFile(system)
        if (dest.exists() && dest.length() > 0) return@withContext dest
        dest.parentFile?.mkdirs()

        val url = "https://github.com/Swordfish90/LemuroidCores/raw/$CORES_VERSION/" +
            "lemuroid_core_${system.core}/src/main/jniLibs/$abi/${system.coreFile}"
        val tmp = File(dest.parentFile, dest.name + ".part")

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
                connection.disconnect()
                connection = URL(URL(connection.url, next).toString()).openConnection() as HttpURLConnection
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
                tmp.outputStream().use { output ->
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
            if (tmp.length() < 1024) throw IllegalStateException("Arquivo do emulador inválido")
            if (!tmp.renameTo(dest)) throw IllegalStateException("Não foi possível salvar o emulador")
            onProgress(1f)
            dest
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Versão dos cores do LemuroidCores compatível com a LibretroDroid 0.14.0. */
        const val CORES_VERSION = "1.17.0"
    }
}
