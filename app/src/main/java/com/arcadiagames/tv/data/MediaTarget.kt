package com.arcadiagames.tv.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Onde salvar capa e vídeo baixados.
 * Jogos do HyperSpin: na pasta do próprio HyperSpin no HD (Media/<Sistema>/Images/Artwork3 e Media/<Sistema>/Video),
 * assim não ocupa a memória do Android e o HyperSpin do computador também enxerga.
 * Se o HD não aceitar gravação (ou o jogo não for do HyperSpin), usa Arcadia/media no aparelho.
 */
object MediaTarget {
    enum class Kind { COVER, VIDEO }

    fun candidates(game: Game, kind: Kind): List<File> {
        val base = game.file.nameWithoutExtension
        val internal = when (kind) {
            Kind.COVER -> File(ArcadiaPaths.media(game.system), "covers/$base.png")
            Kind.VIDEO -> File(ArcadiaPaths.media(game.system), "videos/$base.mp4")
        }
        val hd = game.hsMedia?.let { dir ->
            when (kind) {
                Kind.COVER -> File(dir, "Images/Artwork3/$base.png")
                Kind.VIDEO -> File(dir, "Video/$base.mp4")
            }
        }
        return listOfNotNull(hd, internal)
    }

    fun existing(game: Game, kind: Kind): File? = candidates(game, kind).firstOrNull { it.exists() && it.length() > 0 }

    /** Tenta salvar em cada destino (HD primeiro). [write] baixa para o arquivo e diz se deu certo. */
    fun save(game: Game, kind: Kind, write: (File) -> Boolean): File? {
        for (target in candidates(game, kind)) {
            val ok = runCatching {
                target.parentFile?.mkdirs()
                write(target) && target.exists()
            }.getOrDefault(false)
            if (ok) {
                if (kind == Kind.COVER && target != candidates(game, kind).last()) ensurePng(target)
                return target
            }
        }
        return null
    }

    /** O HyperSpin só lê PNG: converte capas JPG/WebP (e reduz para no máximo 800 px). */
    private fun ensurePng(file: File) = runCatching {
        val head = ByteArray(8)
        file.inputStream().use { it.read(head) }
        val isPng = head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() && head[2] == 'N'.code.toByte()
        if (isPng) return@runCatching
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching
        val scale = minOf(1f, 800f / maxOf(bmp.width, bmp.height))
        val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val tmp = File(file.parentFile, file.name + ".png.part")
        tmp.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (tmp.length() > 0) { file.delete(); tmp.renameTo(file) } else tmp.delete()
    }
}
