package com.arcadiagames.tv.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * Lê uma instalação do HyperSpin (no pen drive / HD externo) e usa tudo dela:
 *  - Roms/<Sistema>/...                         jogos
 *  - Databases/<Sistema>/<Sistema>.xml          nome, ano, fabricante, gênero
 *  - Media/<Sistema>/Video/<jogo>.mp4           vídeo de prévia
 *  - Media/<Sistema>/Images/Artwork3/<jogo>.png capa da caixa
 *  - Media/<Sistema>/Images/Wheel/<jogo>.png    logo do jogo
 *  - Media/Main Menu/Images/Wheel/<Sistema>.png logo do sistema
 * Aceita várias pastas HyperSpin no mesmo disco (ex.: "Hyperspin" e "Hyperspin3") e junta as mídias.
 */
object HyperSpinScanner {

    /** Nome do sistema no HyperSpin -> sistema do Arcadia. */
    private val SYSTEMS = mapOf(
        "atari 2600" to "atari2600",
        "atari 7800" to "atari7800",
        "atari lynx" to "lynx",
        "bandai wonderswan" to "wonderswan",
        "bandai wonderswan color" to "wonderswan",
        "capcom cps" to "arcade",
        "capcom play system" to "arcade",
        "capcom play system 2" to "arcade",
        "capcom play system 3" to "arcade",
        "final burn alpha" to "arcade",
        "fba" to "arcade",
        "mame" to "mame",
        "nec turbografx-16" to "pcengine",
        "nec pc engine" to "pcengine",
        "pc engine" to "pcengine",
        "turbografx 16" to "pcengine",
        "nintendo 64" to "n64",
        "nintendo entertainment system" to "nes",
        "nintendo famicom" to "nes",
        "nintendo famicom disk system" to "nes",
        "nintendo game boy" to "gb",
        "gameboy" to "gb",
        "nintendo game boy color" to "gbc",
        "nintendo game boy advance" to "gba",
        "gameboy advance" to "gba",
        "nintendo ds" to "nds",
        "nintendo 3ds" to "3ds",
        "sega game gear" to "gamegear",
        "sega genesis" to "megadrive",
        "sega mega drive" to "megadrive",
        "sega mega drive japan" to "megadrive",
        "hacked sonic2" to "megadrive",
        "sega master system" to "mastersystem",
        "sega cd" to "segacd",
        "sony playstation" to "psx",
        "sony psp" to "psp",
        "super nintendo entertainment system" to "snes",
        "nintendo super famicom" to "snes",
        "hacked snes" to "snes",
        "snk neo geo" to "neogeo",
        "neo geo" to "neogeo",
        "snk neo geo pocket" to "ngp",
        "snk neo geo pocket color" to "ngp",
        "neo geo pocket" to "ngp",
        "neo geo pocket color" to "ngp",
    )

    data class Result(
        val games: Map<String, List<Game>>,
        val systemLogos: Map<String, File>,
        val systemThemes: Map<String, File>,
        /** Sistemas do HyperSpin com jogos que o Arcadia ainda não roda (ex.: GameCube, Saturn). */
        val unsupported: Set<String>,
        val roots: List<File>,
    )

    private data class DbEntry(val title: String?, val year: String?, val maker: String?, val genre: String?)

    /** Procura pastas HyperSpin até 2 níveis abaixo da raiz do disco. */
    fun findRoots(volume: File): List<File> {
        val found = mutableListOf<File>()
        fun check(dir: File, depth: Int) {
            if (depth > 2) return
            val children = dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: return
            val names = children.map { it.name.lowercase() }.toSet()
            if (dir.name.contains("hyperspin", ignoreCase = true) && "media" in names) {
                found.add(dir)
                return
            }
            children.forEach { check(it, depth + 1) }
        }
        check(volume, 0)
        return found
    }

    fun scan(volume: File): Result {
        val roots = findRoots(volume)
        if (roots.isEmpty()) return Result(emptyMap(), emptyMap(), emptyMap(), emptySet(), emptyList())

        val games = HashMap<String, MutableList<Game>>()
        val unsupported = linkedSetOf<String>()
        val mediaCache = HashMap<String, Map<String, File>>()

        // Índice (nome do arquivo em minúsculas, sem extensão) de uma pasta de mídia, juntando todas as raízes.
        fun mediaIndex(system: String, sub: String, exts: Set<String>): Map<String, File> =
            mediaCache.getOrPut("$system|$sub") {
                val map = HashMap<String, File>()
                for (root in roots) {
                    val dir = childIgnoreCase(childIgnoreCase(root, "Media") ?: continue, system)?.let { s ->
                        sub.split('/').fold(s as File?) { acc, part -> acc?.let { childIgnoreCase(it, part) } }
                    } ?: continue
                    dir.listFiles()?.forEach { f ->
                        if (f.isFile && !f.name.startsWith(".") && f.extension.lowercase() in exts) {
                            map.putIfAbsentCompat(f.nameWithoutExtension.lowercase(), f)
                        }
                    }
                }
                map
            }

        for (root in roots) {
            val romsDir = childIgnoreCase(root, "Roms") ?: continue
            for (sysDir in romsDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }.orEmpty()) {
                val hsName = sysDir.name
                val system = SYSTEMS[hsName.lowercase()]?.let { Systems.byId(it) }
                val files = collectRoms(sysDir, system)
                if (system == null) {
                    if (hasAnyFile(sysDir)) unsupported.add(hsName)
                    continue
                }
                if (files.isEmpty()) continue

                val db = roots.firstNotNullOfOrNull { r ->
                    childIgnoreCase(r, "Databases")?.let { childIgnoreCase(it, hsName) }
                        ?.let { File(it, "$hsName.xml") }?.takeIf { it.exists() }
                }?.let { parseDatabase(it) }.orEmpty()

                val videos = mediaIndex(hsName, "Video", setOf("mp4", "m4v"))
                val boxes = mediaIndex(hsName, "Images/Artwork3", setOf("png", "jpg"))
                val wheels = mediaIndex(hsName, "Images/Wheel", setOf("png"))
                val art1 = mediaIndex(hsName, "Images/Artwork1", setOf("png", "jpg"))
                val themes = mediaIndex(hsName, "Themes", setOf("zip"))
                val defaultTheme = themes["default"]

                for (file in files) {
                    val key = file.nameWithoutExtension.lowercase()
                    val entry = db[key]
                    val title = entry?.title?.let { LibraryScanner.cleanTitle(it) }
                        ?: LibraryScanner.cleanTitle(file.nameWithoutExtension)
                    games.getOrPut(system.id) { mutableListOf() }.add(
                        Game(
                            system = system,
                            file = file,
                            title = title,
                            description = null,
                            year = entry?.year?.takeIf { it.length == 4 && it.all(Char::isDigit) },
                            genre = entry?.genre?.substringBefore('/')?.takeIf { it.isNotBlank() },
                            players = null,
                            developer = entry?.maker?.takeIf { it.isNotBlank() },
                            cover = boxes[key] ?: art1[key],
                            video = videos[key],
                            logo = wheels[key],
                            theme = themes[key] ?: defaultTheme,
                        )
                    )
                }
            }
        }

        // Logos dos sistemas (Main Menu do HyperSpin)
        val systemLogos = HashMap<String, File>()
        val systemThemes = HashMap<String, File>()
        val menuWheels = mediaIndex("Main Menu", "Images/Wheel", setOf("png"))
        val menuThemes = mediaIndex("Main Menu", "Themes", setOf("zip"))
        for ((hsLower, id) in SYSTEMS) {
            if (hsLower.startsWith("hacked")) continue
            menuWheels[hsLower]?.let { systemLogos.putIfAbsentCompat(id, it) }
            menuThemes[hsLower]?.let { systemThemes.putIfAbsentCompat(id, it) }
        }

        return Result(games, systemLogos, systemThemes, unsupported, roots)
    }

    private fun collectRoms(dir: File, system: GameSystem?): List<File> {
        val out = mutableListOf<File>()
        fun walk(d: File, depth: Int) {
            if (depth > 3) return
            d.listFiles()?.forEach { f ->
                if (f.name.startsWith(".")) return@forEach
                if (f.isDirectory) walk(f, depth + 1)
                else if (system != null && f.extension.lowercase() in system.extensions) out.add(f)
            }
        }
        walk(dir, 0)
        if (system == null) return out
        // Jogos de vários discos: esconde os discos listados num .m3u; esconde a BIOS do Neo Geo.
        val m3u = out.filter { it.extension.equals("m3u", true) }
            .flatMap { runCatching { it.readLines() }.getOrDefault(emptyList()) }
            .map { it.trim().substringAfterLast('/').lowercase() }.toSet()
        return out.filter { it.name.lowercase() !in m3u && it.nameWithoutExtension.lowercase() != "neogeo" }
    }

    private fun hasAnyFile(dir: File): Boolean {
        fun walk(d: File, depth: Int): Boolean {
            if (depth > 3) return false
            return d.listFiles()?.any { f -> !f.name.startsWith(".") && (f.isFile || walk(f, depth + 1)) } == true
        }
        return walk(dir, 0)
    }

    private fun childIgnoreCase(dir: File, name: String): File? {
        val direct = File(dir, name)
        if (direct.exists()) return direct
        return dir.listFiles()?.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

    private fun parseDatabase(file: File): Map<String, DbEntry> = runCatching {
        file.inputStream().use { input ->
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(input, null)
            val result = HashMap<String, DbEntry>()
            var name: String? = null
            val fields = HashMap<String, String>()
            var tag: String? = null
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> if (p.name == "game") {
                        name = p.getAttributeValue(null, "name")
                        fields.clear()
                    } else if (name != null) tag = p.name
                    XmlPullParser.TEXT -> tag?.let { t -> fields[t] = fields[t].orEmpty() + p.text }
                    XmlPullParser.END_TAG -> {
                        if (p.name == "game") {
                            name?.let {
                                result[it.lowercase()] = DbEntry(
                                    fields["description"]?.trim(),
                                    fields["year"]?.trim(),
                                    fields["manufacturer"]?.trim(),
                                    fields["genre"]?.trim(),
                                )
                            }
                            name = null
                        }
                        tag = null
                    }
                }
                ev = p.next()
            }
            result
        }
    }.getOrDefault(emptyMap())

    private fun <K, V> HashMap<K, V>.putIfAbsentCompat(key: K, value: V) {
        if (!containsKey(key)) put(key, value)
    }
}
