package com.arcadiagames.tv.data

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream

/** Prepara o arquivo do jogo para o emulador (extrai de dentro do .zip quando preciso). */
object RomPreparer {

    fun prepare(context: Context, game: Game): String? {
        val file = game.file
        if (!file.exists()) return null
        val isZip = file.extension.equals("zip", ignoreCase = true)
        if (!isZip || !game.system.extractZip) return file.absolutePath

        val wanted = game.system.extensions - setOf("zip", "7z")
        val outDir = File(context.cacheDir, "roms/${game.system.id}/${file.nameWithoutExtension}")

        outDir.listFiles()?.firstOrNull { it.extension.lowercase() in wanted && it.length() > 0 }?.let {
            return it.absolutePath
        }

        outDir.deleteRecursively()
        outDir.mkdirs()
        return runCatching {
            ZipInputStream(file.inputStream().buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory && name.substringAfterLast('.', "").lowercase() in wanted) {
                        val out = File(outDir, name)
                        out.outputStream().use { zip.copyTo(it) }
                        return@runCatching out.absolutePath
                    }
                    entry = zip.nextEntry
                }
                null
            }
        }.getOrNull()
    }
}
