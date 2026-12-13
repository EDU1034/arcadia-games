package com.arcadiagames.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Um jogo da lista completa de uma plataforma (nome no padrão No-Intro, ex.: "Super Mario Bros. (World)"). */
data class CatalogGame(val name: String, val title: String, val key: String)

/**
 * Lista completa dos jogos de cada plataforma, da base aberta do libretro (a mesma do RetroArch).
 * Só nomes e capas: o jogo em si continua vindo dos arquivos do HD.
 */
object Catalog {

    data class Platform(val id: String, val libretro: String, val label: String)

    /** Plataformas com lista (nome que aparece na tela e nome do arquivo na base). */
    val platforms: List<Platform> by lazy {
        val labels = mapOf(
            "nes" to "Nintendo (NES)", "snes" to "Super Nintendo", "n64" to "Nintendo 64", "gb" to "Game Boy",
            "gbc" to "Game Boy Color", "gba" to "Game Boy Advance", "nds" to "Nintendo DS", "3ds" to "Nintendo 3DS",
            "mastersystem" to "Master System", "megadrive" to "Mega Drive", "segacd" to "Sega CD", "gamegear" to "Game Gear",
            "psx" to "PlayStation", "psp" to "PSP", "atari2600" to "Atari 2600", "atari7800" to "Atari 7800",
            "lynx" to "Atari Lynx", "pcengine" to "PC Engine / TurboGrafx", "ngp" to "Neo Geo Pocket",
            "wonderswan" to "WonderSwan", "dos" to "DOS",
        )
        Thumbnails.SYSTEMS.map { (id, lib) -> Platform(id, lib, labels[id] ?: lib) }
    }

    private val SKIP = Regex("\\((Beta|Proto|Demo|Sample|Pirate|Program|Kiosk|Debug|Test)[^)]*\\)", RegexOption.IGNORE_CASE)

    fun key(name: String) = LibraryScanner.cleanTitle(name).lowercase().filter { it.isLetterOrDigit() }

    private val memory = HashMap<String, List<CatalogGame>>()

    /** Baixa (uma vez, fica guardado no HD) e lê a lista da plataforma. */
    suspend fun load(p: Platform): List<CatalogGame> = withContext(Dispatchers.IO) {
        synchronized(memory) { memory[p.libretro] }?.let { return@withContext it }
        val file = File(folder, "${p.libretro}/lista.dat")
        if (offline) return@withContext emptyList()
        if (!file.exists() || file.length() < 200) download(p.libretro, file)
        val list = if (file.exists()) parse(file.readText()) else emptyList()
        if (list.isNotEmpty()) synchronized(memory) { memory[p.libretro] = list }
        list
    }

    /** Para testes: não usa a internet. */
    @Volatile var offline = false

    /** Para testes: lista já pronta, sem internet. */
    fun preloadForTest(libretro: String, list: List<CatalogGame>) = synchronized(memory) { memory[libretro] = list }

    fun parse(text: String): List<CatalogGame> {
        val seen = HashSet<String>()
        val out = ArrayList<CatalogGame>()
        var inGame = false
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("game (")) { inGame = true; continue }
            if (inGame && line.startsWith("name \"")) {
                inGame = false
                val name = line.removePrefix("name \"").substringBeforeLast('"')
                if (SKIP.containsMatchIn(name) || !seen.add(name)) continue
                out.add(CatalogGame(name, LibraryScanner.cleanTitle(name), key(name)))
            }
        }
        // um título por jogo: prefere a versão Brasil/EUA/Mundo
        fun rank(n: String) = when {
            "(Brazil" in n -> 0; "(USA" in n -> 1; "(World" in n -> 2; "(Europe" in n -> 3; "(Japan" in n -> 5; else -> 4
        }
        return out.groupBy { it.key }.values.map { v -> v.minBy { rank(it.name) } }.sortedBy { it.title.lowercase() }
    }

    fun coverUrl(p: Platform, g: CatalogGame) = Thumbnails.url(p.libretro, "Named_Boxarts", g.name)

    /** Tudo do catálogo fica no HD, dentro da pasta do HyperSpin (nada na memória do Shield). */
    val folder: File get() = File(ArcadiaPaths.hyperspin ?: ArcadiaPaths.root, "Arcadia Catalogo")

    private fun safe(n: String) = n.replace(Regex("[&*/:`<>?\\\\|\"]"), "_")
    fun coverFile(p: Platform, g: CatalogGame) = File(folder, "${p.libretro}/capas/${safe(g.name)}.png")

    private val missing = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Capa guardada no HD; baixa uma vez se ainda não tiver. */
    suspend fun cover(p: Platform, g: CatalogGame): File? = withContext(Dispatchers.IO) {
        val f = coverFile(p, g)
        if (f.exists()) return@withContext f
        if (g.name in missing || offline) return@withContext null
        val ok = runCatching {
            val c = URL(coverUrl(p, g)).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", "ArcadiaGames")
            try {
                if (c.responseCode != 200) false else {
                    f.parentFile?.mkdirs()
                    val tmp = File(f.parentFile, f.name + ".part")
                    c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                    tmp.length() > 512 && tmp.renameTo(f)
                }
            } finally { c.disconnect() }
        }.getOrDefault(false)
        if (!ok) missing.add(g.name)
        if (ok) f else null
    }

    private fun download(libretro: String, target: File) = runCatching {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        val c = URL("https://raw.githubusercontent.com/libretro/libretro-database/master/metadat/no-intro/${enc(libretro)}.dat")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 60_000
        try {
            if (c.responseCode != 200) return@runCatching
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".part")
            c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            if (tmp.length() > 200) tmp.renameTo(target) else tmp.delete()
        } finally { c.disconnect() }
    }
}
