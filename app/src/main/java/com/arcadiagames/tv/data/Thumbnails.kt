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
    val SYSTEMS = mapOf(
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

    fun nameFor(system: GameSystem): String? = SYSTEMS[system.id] ?: when {
        system.core.startsWith("mame") -> "MAME"
        system.core == "flycast" -> "Sega - Dreamcast"
        system.core == "mednafen_saturn" -> "Sega - Saturn"
        system.core == "bluemsx" -> "Microsoft - MSX"
        system.core == "dolphin" -> "Nintendo - GameCube"
        else -> byName(system)
    }

    /** Sistemas do HyperSpin têm outro id: reconhece pelo nome (ex.: "Super Nintendo Entertainment System"). */
    private val BY_NAME = listOf(
        "game boy advance" to "gba", "gba" to "gba", "game boy color" to "gbc", "game boy" to "gb",
        "super nintendo" to "snes", "super famicom" to "snes", "snes" to "snes", "nintendo 64" to "n64", "n64" to "n64",
        "nintendo ds" to "nds", "3ds" to "3ds", "nintendo entertainment system" to "nes", "famicom" to "nes", "nes" to "nes",
        "master system" to "mastersystem", "mark iii" to "mastersystem", "mega drive" to "megadrive", "genesis" to "megadrive",
        "sega cd" to "segacd", "mega-cd" to "segacd", "mega cd" to "segacd", "game gear" to "gamegear",
        "playstation portable" to "psp", "psp" to "psp", "playstation" to "psx", "psx" to "psx",
        "atari 2600" to "atari2600", "2600" to "atari2600", "atari 7800" to "atari7800", "7800" to "atari7800", "lynx" to "lynx",
        "pc engine" to "pcengine", "turbografx" to "pcengine", "neo geo pocket" to "ngp", "wonderswan" to "wonderswan",
        "nintendo" to "nes",
    )

    private fun byName(system: GameSystem): String? {
        val n = system.name.lowercase()
        if (n.contains("32x") || n.contains("arcade") || n.contains("mame")) return null
        return BY_NAME.firstOrNull { (k, _) -> Regex("(^|[^a-z0-9])" + Regex.escape(k) + "($|[^a-z0-9])").containsMatchIn(n) }?.let { SYSTEMS[it.second] }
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

    fun url(system: String, type: String, name: String): String {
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
