package com.arcadiagames.tv.data

import java.io.File

/**
 * Varredura automática de pen drive / HD externo.
 *
 * Procura jogos em QUALQUER pasta do USB (até alguns níveis de profundidade), descobre o
 * sistema de cada um pela extensão do arquivo ou pelo nome das pastas ("SNES", "Mega Drive",
 * "PS1"...), e liga automaticamente capas e vídeos que estiverem no USB com o mesmo nome do jogo.
 */
object UsbScanner {

    private const val MAX_DEPTH = 6

    private val skipDirs = setOf(
        "android", "lost.dir", ".trashes", ".spotlight-v100", ".fseventsd", "system volume information",
        "\$recycle.bin", "saves", "bios", "system", "music", "dcim", "movies", "pictures",
    )

    private val imageExt = setOf("png", "jpg", "jpeg", "webp")
    private val videoExt = setOf("mp4", "m4v", "webm", "mkv")

    /** Extensões que só um sistema usa. */
    private val uniqueExt = mapOf(
        "nes" to "nes", "fds" to "nes", "unf" to "nes", "unif" to "nes",
        "sfc" to "snes", "smc" to "snes", "fig" to "snes", "swc" to "snes",
        "n64" to "n64", "z64" to "n64", "v64" to "n64",
        "gb" to "gb", "gbc" to "gbc", "gba" to "gba",
        "nds" to "nds", "3ds" to "3ds", "cci" to "3ds", "cxi" to "3ds",
        "sms" to "mastersystem", "md" to "megadrive", "gen" to "megadrive", "smd" to "megadrive",
        "gg" to "gamegear", "cso" to "psp",
        "a26" to "atari2600", "a78" to "atari7800", "lnx" to "lynx",
        "pce" to "pcengine", "ngp" to "ngp", "ngc" to "ngp", "ws" to "wonderswan", "wsc" to "wonderswan",
        "dosz" to "dos",
    )

    /** Extensões usadas por vários sistemas: precisam do nome da pasta para saber qual é. */
    private val ambiguousExt = setOf("zip", "7z", "bin", "iso", "cue", "chd", "m3u", "pbp")

    /** Palavras no nome das pastas que indicam o sistema (ordem importa: mais específico primeiro). */
    private val folderHints: List<Pair<String, List<String>>> = listOf(
        "ngp" to listOf("ngp", "ngpc", "neo geo pocket", "neogeo pocket"),
        "snes" to listOf("snes", "super nintendo", "super famicom", "sfc", "supernintendo"),
        "n64" to listOf("n64", "nintendo 64", "nintendo64"),
        "3ds" to listOf("3ds", "nintendo 3ds"),
        "nds" to listOf("nds", "nintendo ds"),
        "nes" to listOf("nes", "famicom", "nintendinho"),
        "gba" to listOf("gba", "game boy advance", "gameboy advance"),
        "gbc" to listOf("gbc", "game boy color", "gameboy color"),
        "gb" to listOf("gb", "game boy", "gameboy"),
        "segacd" to listOf("segacd", "sega cd", "mega cd", "megacd"),
        "megadrive" to listOf("megadrive", "mega drive", "genesis"),
        "mastersystem" to listOf("mastersystem", "master system", "sms"),
        "gamegear" to listOf("gamegear", "game gear"),
        "psp" to listOf("psp"),
        "psx" to listOf("psx", "ps1", "psone", "playstation 1", "playstation1", "playstation"),
        "neogeo" to listOf("neogeo", "neo geo", "neo-geo"),
        "mame" to listOf("mame"),
        "arcade" to listOf("arcade", "fbneo", "fba", "finalburn", "fliperama"),
        "atari2600" to listOf("atari2600", "atari 2600", "2600"),
        "atari7800" to listOf("atari7800", "atari 7800", "7800"),
        "lynx" to listOf("lynx"),
        "pcengine" to listOf("pcengine", "pc engine", "turbografx", "tg16", "pce"),
        "wonderswan" to listOf("wonderswan", "wonder swan"),
        "dos" to listOf("dos", "msdos", "ms-dos"),
    )

    private class Media(val images: Map<String, File>, val videos: Map<String, File>)

    /**
     * @param skip pastas que já foram lidas pela estrutura padrão (Arcadia/roms, roms).
     * @return jogos encontrados, agrupados pelo id do sistema.
     */
    fun scan(volume: File, skip: List<File>): Map<String, List<Game>> {
        val skipPaths = (skip.map { canonical(it) } + skip.map { it.absolutePath }).distinct()
        val romsByDir = linkedMapOf<File, MutableList<Pair<File, GameSystem>>>()
        val images = HashMap<String, File>()
        val videos = HashMap<String, File>()

        fun walk(dir: File, depth: Int, hint: GameSystem?) {
            if (depth > MAX_DEPTH) return
            val path = dir.absolutePath
            if (skipPaths.any { path.startsWith(it) }) return
            val entries = dir.list() ?: return
            val myHint = systemFromFolder(dir.name) ?: hint
            for (name in entries) {
                if (name.startsWith(".")) continue
                val dot = name.lastIndexOf('.')
                val ext = if (dot > 0) name.substring(dot + 1).lowercase() else ""
                val f = File(dir, name)
                // Só consulta "é pasta?" quando o nome não tem extensão conhecida (muito mais rápido no USB).
                if (ext.isEmpty() || (ext !in imageExt && ext !in videoExt && classify(ext, myHint) == null)) {
                    if (name.lowercase() !in skipDirs && f.isDirectory) walk(f, depth + 1, myHint)
                    continue
                }
                val key = name.substring(0, dot).lowercase()
                when {
                    ext in imageExt -> {
                        val old = images[key]
                        // Prefere capas de pastas de capa (covers, boxart...) a screenshots.
                        if (old == null || (isCoverFolder(f.parentFile) && !isCoverFolder(old.parentFile))) images[key] = f
                    }
                    ext in videoExt -> if (videos[key] == null) videos[key] = f
                    else -> {
                        val system = classify(ext, myHint) ?: continue
                        romsByDir.getOrPut(dir) { mutableListOf() }.add(f to system)
                    }
                }
            }
        }

        walk(volume, 0, null)

        val media = Media(images, videos)
        val result = HashMap<String, MutableList<Game>>()
        for ((dir, roms) in romsByDir) {
            val gamelist = GamelistParser.parse(File(dir, "gamelist.xml"))
            val m3uChildren = roms.map { it.first }.filter { it.extension.equals("m3u", true) }
                .flatMap { runCatching { it.readLines() }.getOrDefault(emptyList()) }
                .map { it.trim().substringAfterLast('/').lowercase() }
                .filter { it.isNotEmpty() }
                .toSet()
            for ((file, system) in roms) {
                if (file.name.lowercase() in m3uChildren) continue
                if (file.nameWithoutExtension.lowercase() == "neogeo") continue
                result.getOrPut(system.id) { mutableListOf() }
                    .add(buildGame(system, file, gamelist[file.name.lowercase()], media))
            }
        }
        return result
    }

    private fun classify(ext: String, hint: GameSystem?): GameSystem? {
        if (hint != null && ext in hint.extensions) return hint
        if (ext in ambiguousExt) return null
        return uniqueExt[ext]?.let { Systems.byId(it) }
    }

    private fun systemFromFolder(folderName: String): GameSystem? {
        val lower = folderName.lowercase()
        val words = lower.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        for ((id, keys) in folderHints) {
            for (k in keys) {
                val match = if (k.contains(' ') || k.contains('-')) lower.contains(k) else k in words || lower == k
                if (match) return Systems.byId(id)
            }
        }
        return null
    }

    private fun isCoverFolder(dir: File?): Boolean {
        val n = dir?.name?.lowercase() ?: return false
        return n.contains("cover") || n.contains("box") || n.contains("capa") || n == "images" || n.contains("thumb")
    }

    private fun buildGame(system: GameSystem, file: File, entry: GamelistEntry?, media: Media): Game {
        val dir = file.parentFile ?: file
        val key = file.nameWithoutExtension.lowercase()
        fun rel(p: String?): File? = p?.trim()?.takeIf { it.isNotEmpty() }?.let {
            val f = File(it)
            if (f.isAbsolute) f else File(dir, it.removePrefix("./"))
        }?.takeIf { it.exists() }

        val cleanKey = LibraryScanner.cleanTitle(file.nameWithoutExtension).lowercase()
        return Game(
            system = system,
            file = file,
            title = entry?.name?.takeIf { it.isNotBlank() } ?: LibraryScanner.cleanTitle(file.nameWithoutExtension),
            description = entry?.desc?.trim()?.takeIf { it.isNotEmpty() },
            year = entry?.releaseDate?.take(4)?.takeIf { it.length == 4 },
            genre = entry?.genre,
            players = entry?.players,
            developer = entry?.developer,
            cover = rel(entry?.image) ?: rel(entry?.thumbnail) ?: media.images[key] ?: media.images[cleanKey],
            video = rel(entry?.video) ?: media.videos[key] ?: media.videos[cleanKey],
        )
    }

    private fun canonical(f: File): String = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
}
