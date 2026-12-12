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
        /** Sistemas do HyperSpin com jogos que o Arcadia não consegue abrir (sem emulador embutido nem configurado). */
        val unsupported: Set<String>,
        val roots: List<File>,
        /** Sistemas que só existem no HyperSpin (Classics, Dreamcast, GameCube...): abrem num emulador separado. */
        val extraSystems: List<GameSystem> = emptyList(),
    )

    private data class DbEntry(val title: String?, val year: String?, val maker: String?, val genre: String?)

    /**
     * Procura só pastas com "hyperspin" no nome, na raiz do disco (ex.: D:\\Hyperspin, D:\\Hyperspin3)
     * ou um nível abaixo (ex.: Jogos/Hyperspin). Não entra em nenhuma outra pasta.
     */
    fun findRoots(volume: File): List<File> {
        fun isHs(d: File) = d.name.contains("hyperspin", ignoreCase = true) &&
            names(d).any { it.equals("Media", true) }
        val top = names(volume).filter { !it.startsWith(".") && !it.contains('.') }
        val found = top.filter { it.contains("hyperspin", ignoreCase = true) }.map { File(volume, it) }.filter { isHs(it) }
        if (found.isNotEmpty()) return found
        // Um nível abaixo, só dentro de pastas de jogos comuns
        return top.filter { n -> listOf("jogos", "games", "emuladores", "emulators", "retro", "frontend").any { n.contains(it, true) } }
            .flatMap { p -> names(File(volume, p)).filter { it.contains("hyperspin", true) }.map { File(File(volume, p), it) } }
            .filter { isHs(it) }
    }

    fun scan(volume: File, onProgress: (String) -> Unit = {}): Result {
        resetCache()
        val roots = findRoots(volume)
        if (roots.isEmpty()) return Result(emptyMap(), emptyMap(), emptyMap(), emptySet(), emptyList())

        val games = HashMap<String, MutableList<Game>>()
        val unsupported = linkedSetOf<String>()
        val extraSystems = linkedMapOf<String, GameSystem>()
        val mediaCache = java.util.concurrent.ConcurrentHashMap<String, Map<String, File>>()
        val folderCache = java.util.concurrent.ConcurrentHashMap<String, List<File>>()
        val hsToId = HashMap<String, String>()
        val lock = Any()

        // Índice (nome do arquivo em minúsculas, sem extensão) de uma pasta de mídia, juntando todas as raízes.
        fun mediaIndex(system: String, sub: String, exts: Set<String>): Map<String, File> =
            mediaCache.getOrPut("$system|$sub") {
                val map = HashMap<String, File>()
                for (root in roots) {
                    val dir = childIgnoreCase(childIgnoreCase(root, "Media") ?: continue, system)?.let { s ->
                        sub.split('/').fold(s as File?) { acc, part -> acc?.let { childIgnoreCase(it, part) } }
                    } ?: continue
                    for (name in names(dir)) {
                        if (name.startsWith(".")) continue
                        val dot = name.lastIndexOf('.')
                        if (dot <= 0 || name.substring(dot + 1).lowercase() !in exts) continue
                        map.putIfAbsentCompat(name.substring(0, dot).lowercase(), File(dir, name))
                    }
                }
                map
            }

        // Todos os sistemas do HyperSpin: as pastas de Roms e as bases de dados (as coleções "Classics"
        // e o "SNK Neo Geo" só têm base de dados e usam os jogos da pasta do MAME).
        val names = linkedMapOf<String, String>()
        for (root in roots) {
            for (sub in listOf("Roms", "Databases")) {
                val dir = childIgnoreCase(root, sub) ?: continue
                names(dir).filter { !it.startsWith(".") && !it.equals("Main Menu", true) && !it.contains('.') }
                    .forEach { if (!names.containsKey(it.lowercase())) names[it.lowercase()] = it }
            }
        }

        val total = names.size
        val doneCount = java.util.concurrent.atomic.AtomicInteger(0)
        val dbCache = java.util.concurrent.ConcurrentHashMap<String, Map<String, DbEntry>>()
        fun dbFor(name: String): Map<String, DbEntry> = dbCache.getOrPut(name.lowercase()) {
            roots.firstNotNullOfOrNull { r ->
                childIgnoreCase(r, "Databases")?.let { childIgnoreCase(it, name) }
                    ?.let { childIgnoreCase(it, "$name.xml") }?.takeIf { it.exists() }
            }?.let { parseDatabase(it) }.orEmpty()
        }

        fun processSystemInner(hsName: String) {
            val ini = roots.firstNotNullOfOrNull { r ->
                childIgnoreCase(r, "Settings_Android")?.let { childIgnoreCase(it, "$hsName.ini") }
            }?.let { ExternalLauncher.readIni(it) }
            val mapped = SYSTEMS[hsName.lowercase()]?.let { Systems.byId(it) }
            val iniLauncher = ini?.launcher
            // Emulador embutido baixado do buildbot do libretro (MAME 0.139, Dreamcast, Saturn, MSX...).
            // Os sistemas que o Arcadia já emula (SNES, PS1...) ficam com o emulador testado;
            // arcade (MAME, CPS, Neo Geo) vai para o MAME 2010 por causa do formato das ROMs.
            val embedded = embeddedCore(hsName, ini)?.takeIf { mapped == null || it.core == "mame2010" }
            val builtIn = if (embedded != null) null else mapped
            // Só abre num app separado se não houver emulador embutido para o sistema.
            val launcher: ExternalLauncher? = if (embedded != null || builtIn != null) null else iniLauncher
            val romDir = resolveRomDir(roots, hsName, ini?.romPath)
            if (builtIn == null && embedded == null && launcher == null) {
                if (romDir != null && hasAnyFile(romDir)) synchronized(lock) { unsupported.add(hsName) }
                return
            }
            if (romDir == null) return

            val db = dbFor(hsName)

            val system = builtIn ?: synchronized(lock) { extraSystems.getOrPut(slug(hsName)) { dynamicSystem(hsName, ini, embedded) } }
            synchronized(lock) { hsToId[hsName.lowercase()] = system.id }
            val extensions = (if (builtIn == null) system.extensions else emptySet())
                .ifEmpty { builtIn?.extensions ?: DEFAULT_EXT }
            val arcade = embedded?.core == "mame2010" || iniLauncher?.isMame4droid == true

            val ownFolder = roots.any { r ->
                childIgnoreCase(r, "Roms")?.let { childIgnoreCase(it, hsName) }?.let { own ->
                    romDir.absolutePath.startsWith(own.absolutePath)
                } == true
            }
            val all = folderCache.getOrPut(romDir.absolutePath + "|" + extensions.sorted().joinToString()) {
                collectRoms(romDir, extensions, filterBios = builtIn != null)
            }
            // Pasta compartilhada (Classics, SNK Neo Geo) ou arcade: só os jogos listados na base de dados,
            // como o HyperSpin faz (esconde BIOS, clones e jogos de outras coleções).
            val files = if (db.isNotEmpty() && (!ownFolder || arcade)) {
                all.filter { it.nameWithoutExtension.lowercase() in db }
            } else all
            if (files.isEmpty()) return

            // Coleções que usam os jogos do MAME também usam as mídias dele quando não têm as próprias.
            val mediaNames = listOf(hsName) + (if (arcade && !hsName.equals("MAME", true)) listOf("MAME") else emptyList())
            fun idx(sub: String, exts: Set<String>): (String) -> File? {
                val maps = mediaNames.map { mediaIndex(it, sub, exts) }
                return { key -> maps.firstNotNullOfOrNull { it[key] } }
            }
            val videos = idx("Video", setOf("mp4", "m4v", "flv"))
            val boxes = idx("Images/Artwork3", setOf("png", "jpg"))
            val wheels = idx("Images/Wheel", setOf("png"))
            val art1 = idx("Images/Artwork1", setOf("png", "jpg"))
            val themes = mediaIndex(hsName, "Themes", setOf("zip"))
            val fallbackThemes = if (mediaNames.size > 1) mediaIndex("MAME", "Themes", setOf("zip")) else emptyMap()
            val defaultTheme = themes["default"] ?: fallbackThemes["default"]

            // Arcade sem o jogo na própria base: usa o nome da base do MAME (ex.: "sfa" -> "Street Fighter Alpha").
            val mameDb = if (arcade && !hsName.equals("MAME", true)) dbFor("MAME") else emptyMap()
            // Pasta de mídia do sistema no HD (prefere a raiz que já tem as capas Artwork3).
            val hsMedia = roots.mapNotNull { r -> childIgnoreCase(r, "Media")?.let { childIgnoreCase(it, hsName) } }
                .let { dirs -> dirs.firstOrNull { d -> names(d).any { it.equals("Images", true) } } ?: dirs.firstOrNull() }
                ?: childIgnoreCase(roots.first(), "Media")?.let { File(it, hsName) }
            val out = ArrayList<Game>(files.size)
            for (file in files) {
                val key = file.nameWithoutExtension.lowercase()
                val entry = db[key] ?: mameDb[key]
                val title = entry?.title?.let { LibraryScanner.cleanTitle(it) }
                    ?: LibraryScanner.cleanTitle(file.nameWithoutExtension)
                out.add(
                    Game(
                        system = system,
                        file = file,
                        title = title,
                        description = null,
                        year = entry?.year?.takeIf { it.length == 4 && it.all(Char::isDigit) },
                        genre = entry?.genre?.substringBefore('/')?.takeIf { it.isNotBlank() },
                        players = null,
                        developer = entry?.maker?.takeIf { it.isNotBlank() },
                        cover = boxes(key) ?: art1(key),
                        video = videos(key),
                        logo = wheels(key),
                        theme = themes[key] ?: fallbackThemes[key] ?: defaultTheme,
                        launcher = launcher,
                        hsMedia = hsMedia,
                    )
                )
            }
            synchronized(lock) { games.getOrPut(system.id) { mutableListOf() }.addAll(out) }
        }

        fun processSystem(hsName: String) {
            onProgress("Lendo o HyperSpin: $hsName (${doneCount.get() + 1} de $total)")
            try { processSystemInner(hsName) } finally { doneCount.incrementAndGet() }
        }

        // Os sistemas são lidos em paralelo: no HD/pen drive isso é bem mais rápido do que um por um.
        val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
        try {
            pool.invokeAll(names.values.map { n -> java.util.concurrent.Callable { runCatching { processSystem(n) } } })
        } finally {
            pool.shutdown()
        }

        // Logos e temas dos sistemas (Main Menu do HyperSpin)
        val systemLogos = HashMap<String, File>()
        val systemThemes = HashMap<String, File>()
        val menuWheels = mediaIndex("Main Menu", "Images/Wheel", setOf("png"))
        val menuThemes = mediaIndex("Main Menu", "Themes", setOf("zip"))
        val pairs = hsToId.entries.map { it.key to it.value } + SYSTEMS.entries.map { it.key to it.value }
        for ((hsLower, id) in pairs) {
            if (hsLower.startsWith("hacked")) continue
            menuWheels[hsLower]?.let { systemLogos.putIfAbsentCompat(id, it) }
            menuThemes[hsLower]?.let { systemThemes.putIfAbsentCompat(id, it) }
        }

        return Result(games, systemLogos, systemThemes, unsupported, roots, extraSystems.values.sortedBy { it.name.lowercase() })
    }

    private val DEFAULT_EXT = setOf("zip", "7z", "iso", "cue", "chd", "cdi", "gdi", "bin", "rom")

    private fun slug(name: String) = "hs_" + name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    /** Core embutido para um sistema do HyperSpin. */
    data class Embedded(val core: String, val extensions: Set<String>, val heavy: Boolean = false, val biosNote: String? = null)

    fun embeddedCore(hsName: String, ini: IniSettings?): Embedded? {
        val n = hsName.lowercase()
        val arcadeNames = listOf("mame", "classics", "zinc", "capcom cps", "capcom play system", "cave", "shmupmame", "pacmame")
        val neoGeoArcade = n.contains("neo geo") && !n.contains("pocket") && !n.contains(" cd")
        return when {
            // MAME 2010 = romset 0.139, o mesmo do MAME4droid que o HyperSpin para Android usa.
            // No menu de pausa dá para trocar por FinalBurn Neo ou MAME 2003-Plus jogo a jogo.
            ini?.launcher?.isMame4droid == true || arcadeNames.any { n.contains(it) } || neoGeoArcade ->
                Embedded("mame2010", setOf("zip", "7z"), biosNote = "Jogos no formato MAME 0.139. Neo Geo precisa do neogeo.zip na mesma pasta.")
            n.contains("dreamcast") || n.contains("naomi") || n.contains("atomiswave") ->
                Embedded("flycast", setOf("cdi", "gdi", "chd", "cue", "zip", "7z", "lst", "dat"), heavy = true)
            n.contains("saturn") || n.contains("st-v") ->
                Embedded("mednafen_saturn", setOf("cue", "chd", "iso", "ccd", "m3u", "mds", "zip"), heavy = true,
                    biosNote = "Coloque sega_101.bin e mpr-17933.bin na pasta Arcadia/bios")
            n.contains("msx") ->
                Embedded("bluemsx", setOf("rom", "mx1", "mx2", "dsk", "cas", "zip"),
                    biosNote = "O blueMSX precisa das pastas Machines e Databases dentro de Arcadia/bios")
            n.contains("gamecube") || n == "nintendo wii" ->
                Embedded("dolphin", setOf("iso", "gcm", "gcz", "rvz", "ciso", "wbfs"), heavy = true)
            // Qualquer outro sistema configurado com um core do RetroArch: usa o mesmo core, embutido.
            ini?.launcher?.isRetroArch == true && ini.launcher.retroArchCore != null -> {
                val core = ini.launcher.retroArchCore.removeSuffix(".so").removeSuffix("_libretro_android").removeSuffix("_libretro")
                Embedded(core, ini.extensions.ifEmpty { DEFAULT_EXT })
            }
            else -> null
        }
    }

    private fun dynamicSystem(hsName: String, ini: IniSettings?, embedded: Embedded?): GameSystem {
        val lower = hsName.lowercase()
        val maker = when {
            lower.startsWith("sega") -> "Sega"
            lower.startsWith("nintendo") -> "Nintendo"
            lower.startsWith("sony") -> "Sony"
            lower.startsWith("atari") && !lower.contains("classics") -> "Atari"
            lower.contains("classics") || lower.contains("mame") || lower.contains("zinc") || lower.contains("cave") ||
                lower.contains("neo geo") || lower.contains("capcom") || lower.contains("naomi") || lower.contains("model") -> "Arcade"
            else -> "Outros"
        }
        val color = when (maker) {
            "Sega" -> 0xFF1F3346; "Nintendo" -> 0xFF2B2A4A; "Sony" -> 0xFF332236
            "Atari" -> 0xFF2E2A22; "Arcade" -> 0xFF3A2320; else -> 0xFF22332E
        }
        return GameSystem(
            id = slug(hsName), name = hsName, manufacturer = maker, year = 0, bits = "",
            extensions = embedded?.extensions ?: ini?.extensions?.ifEmpty { null } ?: DEFAULT_EXT,
            core = embedded?.core ?: "", color = color, extractZip = false,
            externalOnly = embedded == null, buildbot = embedded != null,
            heavy = embedded?.heavy ?: false, biosNote = embedded?.biosNote,
        )
    }

    /** Pasta dos jogos: o rompath do Settings_Android (relativo à pasta do HyperSpin) ou Roms/<Sistema>. */
    private fun resolveRomDir(roots: List<File>, hsName: String, romPath: String?): File? {
        val tries = mutableListOf<(File) -> File?>()
        if (romPath != null) {
            val clean = romPath.replace('\\', '/').trim().trimEnd('/')
            if (clean.startsWith("/")) {
                tries.add { _ -> File(clean).takeIf { it.isDirectory } }
                // Caminho de outro aparelho (/storage/XXXX/Games/...): procura a partir de "Roms/".
                val idx = clean.lowercase().indexOf("/roms/")
                if (idx >= 0) tries.add { r -> pathIgnoreCase(r, clean.substring(idx + 1)) }
            } else {
                tries.add { r -> pathIgnoreCase(r, clean) }
            }
        }
        tries.add { r -> pathIgnoreCase(r, "Roms/$hsName/roms") }
        tries.add { r -> pathIgnoreCase(r, "Roms/$hsName") }
        for (t in tries) for (r in roots) t(r)?.takeIf { it.isDirectory }?.let { return it }
        return null
    }

    private fun pathIgnoreCase(root: File, rel: String): File? =
        rel.split('/').filter { it.isNotEmpty() }.fold(root as File?) { acc, part -> acc?.let { childIgnoreCase(it, part) } }

    /** Nomes dentro de uma pasta (lidos uma vez só por varredura). */
    private val listing = java.util.concurrent.ConcurrentHashMap<String, Array<String>>()

    private fun names(dir: File): Array<String> =
        listing.getOrPut(dir.absolutePath) { dir.list() ?: emptyArray() }

    /** Limpa o cache de nomes (no começo de cada varredura). */
    fun resetCache() = listing.clear()

    private fun collectRoms(dir: File, extensions: Set<String>, filterBios: Boolean): List<File> {
        val out = mutableListOf<File>()
        fun walk(d: File, depth: Int) {
            if (depth > 3) return
            for (name in names(d)) {
                if (name.startsWith(".")) continue
                val dot = name.lastIndexOf('.')
                val ext = if (dot > 0) name.substring(dot + 1).lowercase() else ""
                // Só pergunta "é pasta?" para nomes sem extensão de jogo (evita consultar milhares de arquivos).
                if (ext in extensions) out.add(File(d, name))
                else if (ext.isEmpty() || ext.length > 4) { val f = File(d, name); if (f.isDirectory) walk(f, depth + 1) }
            }
        }
        walk(dir, 0)
        if (!filterBios) return out
        // Jogos de vários discos: esconde os discos listados num .m3u; esconde a BIOS do Neo Geo.
        val m3u = out.filter { it.extension.equals("m3u", true) }
            .flatMap { runCatching { it.readLines() }.getOrDefault(emptyList()) }
            .map { it.trim().substringAfterLast('/').lowercase() }.toSet()
        return out.filter { it.name.lowercase() !in m3u && it.nameWithoutExtension.lowercase() != "neogeo" }
    }

    private fun hasAnyFile(dir: File): Boolean {
        fun walk(d: File, depth: Int): Boolean {
            if (depth > 3) return false
            return names(d).any { n -> !n.startsWith(".") && (n.contains('.') || walk(File(d, n), depth + 1)) }
        }
        return walk(dir, 0)
    }

    private fun childIgnoreCase(dir: File, name: String): File? =
        names(dir).firstOrNull { it.equals(name, ignoreCase = true) }?.let { File(dir, it) }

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
