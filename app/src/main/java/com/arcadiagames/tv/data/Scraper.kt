package com.arcadiagames.tv.data

import android.content.Context
import com.arcadiagames.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.CRC32

/**
 * Busca automática de capa, vídeo e sinopse no ScreenScraper (screenscraper.fr).
 *
 * - A chave de desenvolvedor do app vem do build (segredos SS_DEVID / SS_DEVPASSWORD no GitHub).
 * - Cada usuário pode entrar com a própria conta gratuita do ScreenScraper (mais rápido e com cota maior).
 * - O que é baixado fica em Arcadia/media/<sistema>/ (covers, videos, info), na memória interna,
 *   e vale também para jogos que estão no pen drive.
 */
class Scraper(private val context: Context) {

    private val prefs = context.getSharedPreferences("arcadia_scraper", Context.MODE_PRIVATE)

    var userName: String
        get() = prefs.getString("user", "").orEmpty()
        set(value) = prefs.edit().putString("user", value.trim()).apply()

    var userPassword: String
        get() = prefs.getString("pass", "").orEmpty()
        set(value) = prefs.edit().putString("pass", value).apply()

    val hasDevKey: Boolean get() = BuildConfig.SS_DEVID.isNotBlank() && BuildConfig.SS_DEVPASSWORD.isNotBlank()

    sealed interface Result {
        data object Found : Result
        data object NotFound : Result
        data class Stop(val reason: String) : Result
    }

    /** Busca um jogo. Retorna Stop quando não adianta continuar (cota esgotada, login errado...). */
    suspend fun scrape(game: Game): Result = withContext(Dispatchers.IO) {
        val systemId = SYSTEM_IDS[game.system.id] ?: idByCore(game.system)
        val file = game.file
        val params = linkedMapOf(
            "devid" to BuildConfig.SS_DEVID,
            "devpassword" to BuildConfig.SS_DEVPASSWORD,
            "softname" to SOFTNAME,
            "output" to "json",
            "romtype" to "rom",
            "romnom" to file.name,
            "romtaille" to file.length().toString(),
        )
        if (userName.isNotBlank() && userPassword.isNotBlank()) {
            params["ssid"] = userName
            params["sspassword"] = userPassword
        }
        if (systemId != null) params["systemeid"] = systemId.toString()
        if (file.length() in 1..CRC_MAX_BYTES) crc32(file)?.let { params["crc"] = it }

        val url = "$API/jeuInfos.php?" + params.entries.joinToString("&") { (k, v) ->
            "$k=" + URLEncoder.encode(v, "UTF-8")
        }

        val (code, body) = get(url)
        val head = body.take(400)
        when {
            code == 404 || head.contains("non trouvée") || head.contains("not found", true) -> return@withContext Result.NotFound
            head.contains("quota") -> return@withContext Result.Stop("A cota diária do ScreenScraper acabou. Tente amanhã.")
            head.contains("Erreur de login") || head.contains("identifiants") ->
                return@withContext Result.Stop("Usuário ou senha do ScreenScraper incorretos.")
            head.contains("Problème dans le nom du logiciel") || head.contains("developpeur", true) && !head.trimStart().startsWith("{") ->
                return@withContext Result.Stop("A chave de desenvolvedor do ScreenScraper não foi aceita.")
            head.contains("API totalement fermé") || head.contains("API fermé") || head.contains("API closed") ->
                return@withContext Result.Stop("O ScreenScraper está fechado ou ocupado agora. Tente mais tarde.")
            code != 200 -> return@withContext Result.NotFound
        }

        val jeu = runCatching { JSONObject(body).getJSONObject("response").getJSONObject("jeu") }.getOrNull()
            ?: return@withContext Result.NotFound

        val media = ArcadiaPaths.media(game.system)
        val base = file.nameWithoutExtension

        // Informações (nome, sinopse, ano, gênero, jogadores, desenvolvedora)
        val info = JSONObject()
        localized(jeu.optJSONArray("noms"), "region", REGIONS)?.let { info.put("name", it) }
        localized(jeu.optJSONArray("synopsis"), "langue", LANGS)?.let { info.put("desc", it) }
        localized(jeu.optJSONArray("dates"), "region", REGIONS)?.let { info.put("year", it.take(4)) }
        jeu.optJSONObject("joueurs")?.optString("text")?.takeIf { it.isNotBlank() }?.let { info.put("players", it) }
        jeu.optJSONObject("developpeur")?.optString("text")?.takeIf { it.isNotBlank() }?.let { info.put("developer", it) }
        jeu.optJSONArray("genres")?.optJSONObject(0)?.let { g ->
            localized(g.optJSONArray("noms"), "langue", LANGS)?.let { info.put("genre", it) }
        }
        File(media, "info").mkdirs()
        File(media, "info/$base.json").writeText(info.toString())

        // Capa (caixa 2D) e vídeo
        val medias = jeu.optJSONArray("medias")
        (mediaUrl(medias, listOf("box-2D"), REGIONS) ?: mediaUrl(medias, listOf("ss"), REGIONS))?.let { url ->
            if (MediaTarget.existing(game, MediaTarget.Kind.COVER) == null)
                MediaTarget.save(game, MediaTarget.Kind.COVER) { t -> download("$url&maxwidth=480", t) }
        }
        mediaUrl(medias, listOf("video-normalized", "video"), null)?.let { url ->
            if (MediaTarget.existing(game, MediaTarget.Kind.VIDEO) == null)
                MediaTarget.save(game, MediaTarget.Kind.VIDEO) { t -> download(url, t) }
        }
        Result.Found
    }

    private fun localized(array: JSONArray?, key: String, prefs: List<String>): String? {
        if (array == null || array.length() == 0) return null
        for (p in prefs) {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                if (o.optString(key) == p) o.optString("text").takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return array.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }
    }

    private fun mediaUrl(array: JSONArray?, types: List<String>, regions: List<String>?): String? {
        if (array == null) return null
        for (type in types) {
            val ofType = (0 until array.length()).mapNotNull { array.optJSONObject(it) }.filter { it.optString("type") == type }
            if (ofType.isEmpty()) continue
            if (regions != null) {
                for (r in regions) ofType.firstOrNull { it.optString("region") == r }?.optString("url")?.takeIf { it.isNotBlank() }?.let { return it }
            }
            ofType.first().optString("url").takeIf { it.isNotBlank() }?.let { return it }
        }
        return null
    }

    private fun get(url: String): Pair<Int, String> = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.setRequestProperty("User-Agent", SOFTNAME)
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        c.disconnect()
        code to text
    }.getOrDefault(0 to "")

    private fun download(url: String, target: File): Boolean = runCatching {
        run {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".part")
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 20_000
            c.readTimeout = 120_000
            c.setRequestProperty("User-Agent", SOFTNAME)
            if (c.responseCode == 200) {
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                // O ScreenScraper responde com texto curto (ex.: "NOMEDIA") quando não há mídia.
                val ok = tmp.length() > 2048 && tmp.renameTo(target)
                if (!ok) tmp.delete()
                c.disconnect()
                ok
            } else {
                c.disconnect()
                false
            }
        }
    }.getOrDefault(false)

    /** Sistemas vindos do HyperSpin (MAME, SNK Neo Geo, Classics, Dreamcast...): descobre pelo emulador e pelo nome. */
    private fun idByCore(system: GameSystem): Int? {
        val n = system.name.lowercase()
        return when {
            n.contains("neo geo") && !n.contains("pocket") && !n.contains(" cd") -> 142
            system.core.startsWith("mame") || system.core == "fbneo" -> 75
            system.core == "flycast" -> if (n.contains("naomi")) 56 else 23
            system.core == "mednafen_saturn" -> 22
            system.core == "bluemsx" -> if (n.contains("msx2")) 116 else 113
            system.core == "dolphin" -> 13
            else -> null
        }
    }

    private fun crc32(file: File): String? = runCatching {
        val crc = CRC32()
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                crc.update(buf, 0, n)
            }
        }
        String.format("%08X", crc.value)
    }.getOrNull()

    companion object {
        private const val API = "https://api.screenscraper.fr/api2"
        private const val SOFTNAME = "ArcadiaGames"
        private const val CRC_MAX_BYTES = 64L * 1024 * 1024
        private val REGIONS = listOf("br", "wor", "us", "ss", "eu", "jp")
        private val LANGS = listOf("pt", "en", "es")

        /** Ids de sistema do ScreenScraper. */
        val SYSTEM_IDS = mapOf(
            "nes" to 3, "snes" to 4, "n64" to 14, "gb" to 9, "gbc" to 10, "gba" to 12, "nds" to 15, "3ds" to 17,
            "mastersystem" to 2, "megadrive" to 1, "segacd" to 20, "gamegear" to 21,
            "psx" to 57, "psp" to 61,
            "arcade" to 75, "mame" to 75, "neogeo" to 142,
            "atari2600" to 26, "atari7800" to 41, "lynx" to 28,
            "pcengine" to 31, "ngp" to 25, "wonderswan" to 45, "dos" to 135,
        )
    }
}

/** Completa um jogo com o que o scraper já baixou (capa, vídeo e sinopse em Arcadia/media). */
object ScrapedMedia {
    private val imageExt = listOf("png", "jpg", "jpeg", "webp")

    /** Nomes das mídias já baixadas de um sistema (lidos de uma vez, sem consultar arquivo por arquivo). */
    class MediaIndex(val covers: Map<String, File>, val videos: Map<String, File>, val info: Set<String>)

    fun index(system: GameSystem): MediaIndex {
        val media = ArcadiaPaths.media(system)
        fun byBase(sub: String, exts: Set<String>): Map<String, File> {
            val dir = File(media, sub)
            val out = HashMap<String, File>()
            dir.list()?.forEach { n ->
                val dot = n.lastIndexOf('.')
                if (dot > 0 && n.substring(dot + 1).lowercase() in exts && !n.endsWith(".part")) out[n.substring(0, dot)] = File(dir, n)
            }
            return out
        }
        return MediaIndex(
            covers = byBase("covers", imageExt.toSet()),
            videos = byBase("videos", setOf("mp4")),
            info = byBase("info", setOf("json")).keys,
        )
    }

    /** Capas/vídeos já salvos na pasta do HyperSpin (lidos uma vez por pasta). */
    class HsIndex {
        private val cache = HashMap<String, Pair<Set<String>, Set<String>>>()
        fun lookup(dir: File, base: String): Pair<File?, File?> {
            val (covers, videos) = cache.getOrPut(dir.absolutePath) {
                val c = File(dir, "Images/Artwork3").list()?.toSet().orEmpty()
                val v = File(dir, "Video").list()?.toSet().orEmpty()
                c to v
            }
            return (if ("$base.png" in covers) File(dir, "Images/Artwork3/$base.png") else null) to
                (if ("$base.mp4" in videos) File(dir, "Video/$base.mp4") else null)
        }
    }

    fun fill(game: Game, index: MediaIndex, hs: HsIndex?): Game {
        var g = game
        val dir = g.hsMedia
        if (hs != null && dir != null && (g.cover == null || g.video == null)) {
            val (c, v) = hs.lookup(dir, g.file.nameWithoutExtension)
            g = g.copy(cover = g.cover ?: c, video = g.video ?: v)
        }
        return fill(g, index)
    }

    fun fill(game: Game, index: MediaIndex): Game {
        val base = game.file.nameWithoutExtension
        if (base !in index.info && (game.cover != null || base !in index.covers) && (game.video != null || base !in index.videos)) return game
        return fill(game)
    }

    fun fill(game: Game): Game {
        if (game.cover != null && game.video != null && game.description != null) return game
        val media = ArcadiaPaths.media(game.system)
        val base = game.file.nameWithoutExtension
        val info = File(media, "info/$base.json").takeIf { it.exists() }?.let {
            runCatching { JSONObject(it.readText()) }.getOrNull()
        }
        fun s(key: String) = info?.optString(key)?.takeIf { it.isNotBlank() }
        return game.copy(
            title = if (game.title == LibraryScanner.cleanTitle(base)) s("name") ?: game.title else game.title,
            description = game.description ?: s("desc"),
            year = game.year ?: s("year"),
            genre = game.genre ?: s("genre"),
            players = game.players ?: s("players"),
            developer = game.developer ?: s("developer"),
            cover = game.cover ?: imageExt.map { File(media, "covers/$base.$it") }.firstOrNull { it.exists() },
            video = game.video ?: File(media, "videos/$base.mp4").takeIf { it.exists() },
        )
    }

    fun hasScraped(game: Game): Boolean =
        File(ArcadiaPaths.media(game.system), "info/${game.file.nameWithoutExtension}.json").exists()
}
