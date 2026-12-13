package com.arcadiagames.tv.data

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipInputStream

/** Guarda as informações de um jogo em Arcadia/media/<sistema>/info/<jogo>.json, sem apagar o que já existe. */
object InfoStore {
    fun merge(game: Game, values: Map<String, String?>) {
        val dir = File(ArcadiaPaths.media(game.system), "info").apply { mkdirs() }
        val file = File(dir, "${game.file.nameWithoutExtension}.json")
        val json = file.takeIf { it.exists() }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() } ?: JSONObject()
        values.forEach { (k, v) -> if (!v.isNullOrBlank() && json.optString(k).isBlank()) json.put(k, v.trim()) }
        file.writeText(json.toString())
    }

    fun hasDescription(game: Game): Boolean {
        if (!game.description.isNullOrBlank()) return true
        val f = File(ArcadiaPaths.media(game.system), "info/${game.file.nameWithoutExtension}.json")
        return f.exists() && runCatching { JSONObject(f.readText()).optString("desc").isNotBlank() }.getOrDefault(false)
    }
}

internal fun httpGet(url: String, timeout: Int = 20_000): Pair<Int, String> {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = timeout
    c.readTimeout = timeout
    c.setRequestProperty("User-Agent", "ArcadiaGames")
    return try {
        val code = c.responseCode
        code to ((if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "")
    } finally {
        c.disconnect()
    }
}

/**
 * Arcade Database (adb.arcadeitalia.net): grátis e sem chave. Procura pelo nome da ROM do MAME
 * (ex.: mslug), então acerta direto os jogos de MAME, Neo Geo, CPS, Zinc e Classics.
 * A história vem do arcade-history.com.
 */
object ArcadeDb {
    fun supports(game: Game): Boolean {
        val s = game.system
        val n = s.name.lowercase()
        return s.core.startsWith("mame") || s.core == "fbneo" || s.id in setOf("arcade", "mame", "neogeo") ||
            (n.contains("neo geo") && !n.contains("pocket"))
    }

    suspend fun fetch(game: Game): Boolean = withContext(Dispatchers.IO) {
        val rom = game.file.nameWithoutExtension.lowercase()
        val (code, body) = runCatching {
            httpGet("https://adb.arcadeitalia.net/service_scraper.php?ajax=query_mame&lang=en&game_name=" + URLEncoder.encode(rom, "UTF-8"))
        }.getOrElse { return@withContext false }
        if (code != 200) return@withContext false
        val r = runCatching { JSONObject(body).getJSONArray("result").getJSONObject(0) }.getOrNull() ?: return@withContext false
        val desc = cleanHistory(r.optString("history"))
        InfoStore.merge(
            game,
            mapOf(
                "name" to r.optString("short_title").ifBlank { r.optString("title") },
                "desc" to desc?.let { "$it\n\n(C) arcade-history.com" },
                "year" to r.optString("year").take(4).takeIf { it.all(Char::isDigit) },
                "genre" to r.optString("genre").substringBefore('/').trim(),
                "players" to r.optInt("players", 0).takeIf { it > 0 }?.toString(),
                "developer" to r.optString("manufacturer"),
            ),
        )
        // Sem capa: usa o flyer (cartaz original do fliperama).
        if (game.cover == null) {
            r.optString("url_image_flyer").takeIf { it.isNotBlank() }?.let { url ->
                if (MediaTarget.existing(game, MediaTarget.Kind.COVER) == null) MediaTarget.save(game, MediaTarget.Kind.COVER) { t -> download(url, t) }
            }
        }
        // Sem vídeo: baixa o vídeo curto de gameplay.
        if (game.video == null) {
            r.optString("url_video_shortplay").takeIf { it.isNotBlank() }?.let { url ->
                if (MediaTarget.existing(game, MediaTarget.Kind.VIDEO) == null) MediaTarget.save(game, MediaTarget.Kind.VIDEO) { t -> download(url, t) }
            }
        }
        desc != null || game.cover == null || game.video == null
    }

    /** Só a parte da história do jogo (tira a primeira linha e as seções técnicas). */
    private fun cleanHistory(raw: String): String? {
        if (raw.isBlank()) return null
        var text = raw.replace("\r", "")
        val stop = listOf("- TECHNICAL -", "- TRIVIA -", "- UPDATES -", "- SCORING -", "- TIPS AND TRICKS -", "- SERIES -", "- STAFF -", "- PORTS -", "- CONTRIBUTE -", "- SOURCES -")
        stop.mapNotNull { text.indexOf(it).takeIf { i -> i > 0 } }.minOrNull()?.let { text = text.substring(0, it) }
        val lines = text.lines()
        val body = if (lines.firstOrNull()?.trimEnd()?.endsWith(":") == true) lines.drop(1) else lines
        return body.joinToString("\n").trim().replace(Regex("\n{3,}"), "\n\n").takeIf { it.length > 20 }
    }

    private fun download(url: String, target: File): Boolean = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "ArcadiaGames")
        try {
            if (c.responseCode != 200) return@runCatching false
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".part")
            c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            if (tmp.length() > 1024 && tmp.renameTo(target)) true else { tmp.delete(); false }
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)
}

/**
 * Base do LaunchBox Games Database: um arquivo único (Metadata.zip), grátis e sem chave,
 * com sinopse ("Overview"), ano, gênero e desenvolvedora de jogos de todos os consoles.
 * Baixa uma vez, lê só os jogos da biblioteca e apaga o arquivo.
 */
object LaunchBoxDb {
    private const val URL_ZIP = "https://gamesdb.launchbox-app.com/Metadata.zip"

    /** Plataformas do LaunchBox de cada sistema (comparadas pelo começo do nome). */
    private fun platformsFor(system: GameSystem): List<String> {
        val byId = mapOf(
            "nes" to listOf("nintendo entertainment system", "nintendo famicom disk"),
            "snes" to listOf("super nintendo entertainment system", "nintendo satellaview"),
            "n64" to listOf("nintendo 64"), "gb" to listOf("nintendo game boy"), "gbc" to listOf("nintendo game boy color"),
            "gba" to listOf("nintendo game boy advance"), "nds" to listOf("nintendo ds"), "3ds" to listOf("nintendo 3ds"),
            "mastersystem" to listOf("sega master system"), "megadrive" to listOf("sega genesis", "sega mega drive"),
            "segacd" to listOf("sega cd"), "gamegear" to listOf("sega game gear"),
            "psx" to listOf("sony playstation"), "psp" to listOf("sony psp"),
            "arcade" to listOf("arcade"), "mame" to listOf("arcade"), "neogeo" to listOf("snk neo geo aes", "snk neo geo mvs", "arcade"),
            "atari2600" to listOf("atari 2600"), "atari7800" to listOf("atari 7800"), "lynx" to listOf("atari lynx"),
            "pcengine" to listOf("nec turbografx-16", "nec pc engine"), "ngp" to listOf("snk neo geo pocket"),
            "wonderswan" to listOf("wonderswan"), "dos" to listOf("ms-dos"),
        )
        byId[system.id]?.let { return it }
        val n = system.name.lowercase()
        return when {
            system.core.startsWith("mame") -> listOf("arcade")
            n.contains("dreamcast") -> listOf("sega dreamcast")
            n.contains("naomi") -> listOf("sega naomi", "arcade")
            n.contains("saturn") -> listOf("sega saturn")
            n.contains("gamecube") -> listOf("nintendo gamecube")
            n.contains("msx2") -> listOf("microsoft msx2")
            n.contains("msx") -> listOf("microsoft msx")
            else -> listOf(n)
        }
    }

    fun normalize(title: String): String = title.lowercase()
        .replace(Regex("\\(.*?\\)|\\[.*?]"), " ")
        .replace("&", " and ")
        .replace(Regex("^the\\s+|,\\s*the\\b"), " ")
        .replace(Regex("[^a-z0-9]+"), "")

    /**
     * Preenche a sinopse dos jogos que ainda não têm. Retorna quantos foram preenchidos.
     * [onProgress] recebe (fase, fração 0..1).
     */
    suspend fun fill(context: Context, games: List<Game>, onProgress: (String, Float) -> Unit): Int = withContext(Dispatchers.IO) {
        if (games.isEmpty()) return@withContext 0
        // Chaves procuradas: título normalizado -> jogos
        val wanted = HashMap<String, MutableList<Game>>()
        games.forEach { g -> wanted.getOrPut(normalize(g.title)) { mutableListOf() }.add(g) }

        val zip = File(context.cacheDir, "launchbox-metadata.zip")
        try {
            onProgress("Baixando a base de sinopses (uma vez só)…", 0f)
            downloadZip(zip) { p -> onProgress("Baixando a base de sinopses (uma vez só)…", p) }
            onProgress("Lendo a base de sinopses…", 0f)
            var filled = 0
            ZipInputStream(zip.inputStream().buffered(1 shl 16)).use { zin ->
                while (true) {
                    val entry = zin.nextEntry ?: break
                    if (!entry.name.equals("Metadata.xml", true)) continue
                    val p = Xml.newPullParser()
                    p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    p.setInput(zin, "UTF-8")
                    var inGame = false
                    var tag: String? = null
                    val f = HashMap<String, StringBuilder>()
                    var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        when (ev) {
                            XmlPullParser.START_TAG -> if (p.depth == 2) {
                                inGame = p.name == "Game"; f.clear()
                            } else if (inGame && p.depth == 3) tag = p.name
                            XmlPullParser.TEXT -> if (inGame) tag?.let { t -> f.getOrPut(t) { StringBuilder() }.append(p.text) }
                            XmlPullParser.END_TAG -> {
                                if (p.depth == 3) tag = null
                                if (p.depth == 2 && inGame) {
                                    inGame = false
                                    val name = f["Name"]?.toString().orEmpty()
                                    val list = wanted[normalize(name)]
                                    if (list != null) {
                                        val platform = f["Platform"]?.toString().orEmpty().lowercase()
                                        val overview = f["Overview"]?.toString()?.trim().orEmpty()
                                        val iter = list.iterator()
                                        while (iter.hasNext()) {
                                            val g = iter.next()
                                            if (platformsFor(g.system).none { platform.startsWith(it) }) continue
                                            if (overview.isBlank()) continue
                                            InfoStore.merge(
                                                g,
                                                mapOf(
                                                    "desc" to overview,
                                                    "year" to f["ReleaseYear"]?.toString()?.take(4),
                                                    "genre" to f["Genres"]?.toString()?.substringBefore(';'),
                                                    "players" to f["MaxPlayers"]?.toString(),
                                                    "developer" to f["Developer"]?.toString()?.substringBefore(';'),
                                                    "publisher" to f["Publisher"]?.toString()?.substringBefore(';'),
                                                    "rating" to f["CommunityRating"]?.toString()?.trim(),
                                                    "release" to f["ReleaseDate"]?.toString()?.take(10),
                                                ),
                                            )
                                            filled++
                                            iter.remove()
                                        }
                                        if (list.isEmpty()) wanted.remove(normalize(name))
                                    }
                                }
                            }
                        }
                        ev = p.next()
                    }
                    break
                }
            }
            filled
        } finally {
            zip.delete()
        }
    }

    private fun downloadZip(target: File, onProgress: (Float) -> Unit) {
        val c = URL(URL_ZIP).openConnection() as HttpURLConnection
        c.connectTimeout = 30_000; c.readTimeout = 120_000
        c.setRequestProperty("User-Agent", "ArcadiaGames")
        try {
            if (c.responseCode != 200) throw IllegalStateException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }
}
