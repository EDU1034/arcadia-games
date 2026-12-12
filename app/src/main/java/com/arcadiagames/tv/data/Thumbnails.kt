package com.arcadiagames.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Capas do acervo libretro-thumbnails (o mesmo do RetroArch). Não precisa de cadastro.
 * O jogo é encontrado pelo nome do arquivo no padrão No-Intro, ex.: "Super Mario World (USA)".
 */
object Thumbnails {

    private const val SERVER = "https://thumbnails.libretro.com"

    /** Nome do sistema no acervo. Arcade/MAME ficam de fora: lá as capas usam o nome completo do jogo. */
    private val SYSTEMS = mapOf(
        "nes" to "Nintendo - Nintendo Entertainment System",
        "snes" to "Nintendo - Super Nintendo Entertainment System",
        "n64" to "Nintendo - Nintendo 64",
        "gb" to "Nintendo - Game Boy",
        "gbc" to "Nintendo - Game Boy Color",
        "gba" to "Nintendo - Game Boy Advance",
        "nds" to "Nintendo - Nintendo DS",
        "3ds" to "Nintendo - Nintendo 3DS",
        "mastersystem" to "Sega - Master System - Mark III",
        "megadrive" to "Sega - Mega Drive - Genesis",
        "segacd" to "Sega - Mega-CD - Sega CD",
        "gamegear" to "Sega - Game Gear",
        "psx" to "Sony - PlayStation",
        "psp" to "Sony - PlayStation Portable",
        "atari2600" to "Atari - 2600",
        "atari7800" to "Atari - 7800",
        "lynx" to "Atari - Lynx",
        "pcengine" to "NEC - PC Engine - TurboGrafx 16",
        "ngp" to "SNK - Neo Geo Pocket Color",
        "wonderswan" to "Bandai - WonderSwan Color",
        "dos" to "DOS",
    )

    private val REGIONS = listOf("(USA)", "(USA, Europe)", "(World)", "(Europe)", "(Brazil)", "(Japan, USA)", "(Japan)")

    fun supports(system: GameSystem) = nameFor(system) != null

    private fun nameFor(system: GameSystem): String? = SYSTEMS[system.id] ?: when {
        system.core.startsWith("mame") -> "MAME"
        system.core == "flycast" -> "Sega - Dreamcast"
        system.core == "mednafen_saturn" -> "Sega - Saturn"
        system.core == "bluemsx" -> "Microsoft - MSX"
        system.core == "dolphin" -> "Nintendo - GameCube"
        else -> null
    }

    /** Baixa a capa para Arcadia/media/<sistema>/covers/<arquivo>.png. Retorna true se achou. */
    suspend fun fetchCover(game: Game): Boolean = withContext(Dispatchers.IO) {
        val systemName = nameFor(game.system) ?: return@withContext false
        if (MediaTarget.existing(game, MediaTarget.Kind.COVER) != null) return@withContext true

        val base = game.file.nameWithoutExtension
        val names = buildList {
            add(base)
            add(game.title)
            val clean = LibraryScanner.cleanTitle(base)
            if (clean == base) REGIONS.forEach { add("$clean $it") }
        }.distinct()

        // 1º capa da caixa; se não houver, tela de título.
        for (type in listOf("Named_Boxarts", "Named_Titles")) {
            for (name in names) {
                val u = url(systemName, type, name)
                if (MediaTarget.save(game, MediaTarget.Kind.COVER) { t -> download(u, t) } != null) return@withContext true
            }
        }
        false
    }

    private fun url(system: String, type: String, name: String): String {
        // O acervo troca estes caracteres por "_" no nome do arquivo.
        val safe = name.replace(Regex("[&*/:`<>?\\\\|\"]"), "_")
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        return "$SERVER/${enc(system)}/$type/${enc(safe)}.png"
    }

    private fun download(url: String, target: File): Boolean = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "ArcadiaGames")
        try {
            if (c.responseCode != 200) return@runCatching false
            target.parentFile?.mkdirs()
            if (target.parentFile?.canWrite() == false) return@runCatching false
            val tmp = File(target.parentFile, target.name + ".part")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (tmp.length() > 1024 && tmp.renameTo(target)) true else { tmp.delete(); false }
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)
}
