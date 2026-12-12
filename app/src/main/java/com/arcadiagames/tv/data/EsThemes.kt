package com.arcadiagames.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Temas do Batocera / EmulationStation: loja (baixa do GitHub do autor) e leitor do theme.xml. */
object EsThemeStore {
    data class Entry(val name: String, val repo: String) {
        val folder: String get() = repo.substringAfter('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        /** Foto de prévia publicada na página de temas do Batocera. */
        val preview: String get() = "https://batocera.org/upgrades/themes/" +
            (if (name == "Meringue Knulli") "Meringue_Knulli" else name.replace(' ', '-')) + ".jpg"
    }

    /** Lista da página batocera.org/themes (cada tema vem do repositório do próprio autor). */
    val ALL: List<Entry> = """
        Zmax|marcelobarpp/es-theme-zmax
        Animatics DX|Snapouille/es-theme-Animatics-DX
        DarkGames|GoldenGames320/es-theme-DarkGames
        Ckau Book|CkauNui/ckau-book
        Maximusbat|MIKCPU/Maximusbat-theme
        Pixel|Redemp/es-theme-pixel
        Playstation X|pajarorrojo/es-theme-PlayStation-X
        Ultimate Museum|Nouredine16/ultimate-museum-kollection
        AI Hypertocera|TheMiniCakeTV/AI-HYPERTOCERA-THE-MINI-CAKE-TV
        Project Nostalgia|SandFox91/PROJECT-NOSTALGIA
        Batox|monteirohat/batox-theme
        Fanartstar|BobMoraneRetro/one4all4one-fanartstar-bobmorane
        NXE360|blunpai/NXE360
        Hypermax Plus PixN|PixelNostalgia/Hypermax-Plus-PixN
        Techdweeb|anthonycaccese/techdweeb-es
        Immersive v2|DarrenCarol/ImmersiveV2
        Artflix|fagnerpc/Alekfull-ARTFLIX
        Knulli|symbuzzer/es-theme-knulli
        DynamicBox|JandersonJS/DynamicBox
        BatWiiCera|yiddifliddo/BatWiiCera-theme
        Hyperbat|BobMoraneRetro/one4all4one-hyperbat-bobmorane
        Minimal|crcerror/es-theme-minimal
        Artflix Cobalto|galisteogames/ARTFLIX-Cobalto
        Theme basic|lehcimcramtrebor/es-theme-basic
        Iconic ES|Delgan/iconic-es
        Retro Lux|EvilDindon/ES-THEME-RETRO_LUX
        Animetaverse|riofriz/es-theme-animetaverse
        Arcadeplanet|EvilDindon/ES-THEME-ARCADEPLANET
        Nomado DX|Snapouille/Nomado-DX
        Atlas es|mirko93s/atlas-es
        Tiled|GeekRhapsody/es-theme-tiled
        Meringue Knulli|kthod861/Meringue_Knulli
        Pulse|complicatiion/batocera_pulse_theme
        Art Book Next|anthonycaccese/art-book-next-es
        RetroFix Mini|20GotoTen/es-theme-retrofix-mini
        FakeXMB|JandersonJS/FakeXMB
        Es theme Reload|RobG66/es-theme-RELOAD-
        Canvas|Siddy212/canvas-es
        PiStation X|JandersonJS/es-theme-PiStation-X
        RetroFix|20GotoTen/es-theme-retrofix
        Sheezie2Clean|Sheezie/Sheezie2Clean
        NESiCAxLive|BobMoraneRetro/one4all4one-NESiCAxLive-bobmorane
        RVGM|Darknior/RVGM-BT-Theme
        Riescade|marcoriesco/riescade_platform
        Batocera Club Reloaded|lehcimcramtrebor/es-theme-batocer-club-reloaded
        ComicScrap|lehcimcramtrebor/es-theme-comicscrap
        ComicScrapV2|lehcimcramtrebor/es-theme-ComicScrapV2
        Forever|lehcimcramtrebor/es-theme-forever
        HUDGEM|lehcimcramtrebor/es-theme-HUDGEM
        Hexa|lehcimcramtrebor/es-theme-HEXA
        Hexa handheld|lehcimcramtrebor/es-theme-HEXA-HANDHELD
        Platform|lehcimcramtrebor/es-theme-platform
        RCBX|lehcimcramtrebor/es-theme-RCBX
        Neutral|Mattersons/es-theme-neutral
        P 10 menu|anthonycaccese/p-10-menu-es
        Retrorama CE|lipebello/es-theme-retrorama-ce
        CleanUI|Kikk0s/CleanUi
        Hursty ArcadeParadise|RetroHursty69/RetroBat-ArcadeParadise
        Hursty ComicPop|RetroHursty69/RetroBat-ComicPop
        Colorful Simplified|anthonycaccese/colorful-simplified-es
        AX SlideMix|soaremicheledavid/ES-Theme-AX-SlideMix
        Minima|soaremicheledavid/ES-Theme-MINIMA
        A starwars theme|soaremicheledavid/ES-A-StarWars-Theme
        CarbonX|soaremicheledavid/ES-Theme-CarbonX
        Neon Blast|Scotty-Retro/Neon-BlastV1
        A touch of glass|Scotty-Retro/ES-Theme-A-Touch-of-Glass
        Hursty Monochrome|RetroHursty69/Retrobat-Monochrome
        Es theme RBHS|Rogerio848484/es-theme-RBHS
        Hursty Crescendo|RetroHursty69/Retrobat-Crescendo
        Hursty SuperSweet|RetroHursty69/Retrobat-SuperSweetRB
        Hursty Uniflyered|RetroHursty69/Retrobat-UniflyeredRB
        Alekfull NX|fagnerpc/Alekfull-NX
        Hursty HeyChromey|RetroHursty69/Retrobat-HeyChromeyRB
        Hursty CosmicRise|RetroHursty69/Retrobat-CosmicRiseRB
        OmegaDrive|Arcanthur/OmegaDrive
        GPi Next Pixel|SamYStudiO/es-theme-next-pixel
        EpicNoir|c64-dev/es-theme-epicnoir
        Piboy BT|Kikk0s/Piboy_BT
        BrowBows Heder|hedergim/es-theme-BrowBows-Heder
        GPi Super Retroboy|KALEL1981/es-theme-Super-Retroboy
        SimpleLife|DarrenCarol/Simple_Life
        BichromaticPads|DarrenCarol/Bichromatic-Pads
        Immersive|DarrenCarol/Immersive
        Next Level Remix|ordovice/es-theme-next-level-remix
    """.trimIndent().lines().filter { it.contains('|') }.map { Entry(it.substringBefore('|').trim(), it.substringAfter('|').trim()) }

    /** Pasta do HyperSpin no HD (definida quando a biblioteca é lida). */
    @Volatile var hyperSpinRoot: File? = null
    /** Pastas do app nos HDs/pendrives (Android/data/...): o Android sempre deixa o app gravar nelas. */
    @Volatile var appUsbDirs: List<File> = emptyList()
    /** Onde ficam as imagens do tema em uso (só as que aparecem na tela). */
    @Volatile var cacheDir: File? = null

    private val internalRoot: File get() = File(ArcadiaPaths.root, "temas-batocera")

    private fun writable(d: File): Boolean = runCatching {
        d.mkdirs(); val t = File(d, ".teste"); t.writeText("ok"); t.delete(); true
    }.getOrDefault(false)

    private fun volumeOf(f: File): String = f.absolutePath.split('/').take(3).joinToString("/")

    @Volatile private var cachedRoot: File? = null
    /** Pasta onde os temas são gravados: HD externo sempre que o Android deixar. */
    val root: File get() {
        cachedRoot?.let { return it }
        val hs = hyperSpinRoot
        // A pasta do Arcadia já fica no HD (ao lado do HyperSpin): os temas vão junto.
        val r = internalRoot.takeIf { ArcadiaPaths.onExternal && writable(it) }
            ?: hs?.let { File(it, "Arcadia/temas-batocera") }?.takeIf { writable(it) }
            ?: appUsbDirs.map { File(it, "temas-batocera") }.firstOrNull { writable(it) }
            ?: internalRoot
        cachedRoot = r
        return r
    }

    val onHd: Boolean get() = !root.absolutePath.startsWith("/storage/emulated")
    val locationLabel: String get() = if (onHd) "no HD externo (${root.absolutePath})" else "na memória do Shield (o Android não deixou gravar no HD)"

    private fun bases(): List<File> = (listOf(root, internalRoot) + appUsbDirs.map { File(it, "temas-batocera") } +
        listOfNotNull(hyperSpinRoot?.let { File(it, "Arcadia/temas-batocera") })).distinct()

    /** O tema baixado (um .zip, lido direto do HD), ou null. */
    fun installedDir(e: Entry): File? = bases().map { File(it, e.folder + ".zip") }.firstOrNull { it.isFile && it.length() > 1000 }

    fun delete(e: Entry) { bases().forEach { File(it, e.folder + ".zip").delete(); File(it, e.folder + ".zip.part").delete(); File(it, e.folder).deleteRecursively() } }

    /** Baixa o tema do GitHub do autor como um único .zip (não descompacta: lê direto do zip). */
    suspend fun download(e: Entry, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        try { downloadTo(root, e, onProgress) }
        catch (t: Throwable) {
            val failed = root
            if (failed == internalRoot || !onHd) throw t
            File(failed, e.folder + ".zip.part").delete()
            cachedRoot = internalRoot
            downloadTo(internalRoot, e, onProgress)   // HD recusou: guarda no aparelho
        }
    }

    private fun downloadTo(root: File, e: Entry, onProgressRaw: (Float) -> Unit): File {
        var last = -1
        val onProgress: (Float) -> Unit = { p -> val pc = (p * 100).toInt(); if (pc != last) { last = pc; onProgressRaw(p) } }
        fun open(url: String): HttpURLConnection {
            var u = url
            repeat(6) {
                val c = URL(u).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 30_000; c.readTimeout = 120_000
                c.setRequestProperty("User-Agent", "ArcadiaGames")
                val code = c.responseCode
                if (code in 300..399) { u = c.getHeaderField("Location") ?: error("redirecionamento sem destino"); c.disconnect() }
                else if (code == 200) return c
                else { c.disconnect(); error("HTTP $code") }
            }
            error("muitos redirecionamentos")
        }
        val branch = runCatching {
            val c = open("https://api.github.com/repos/${e.repo}")
            JSONObject(c.inputStream.bufferedReader().readText()).optString("default_branch").also { c.disconnect() }
        }.getOrNull()?.ifBlank { null } ?: "main"
        root.mkdirs()
        val dest = File(root, e.folder + ".zip")
        val part = File(root, e.folder + ".zip.part")
        val c = runCatching { open("https://codeload.github.com/${e.repo}/zip/refs/heads/$branch") }
            .recoverCatching { open("https://codeload.github.com/${e.repo}/zip/refs/heads/" + if (branch == "main") "master" else "main") }.getOrThrow()
        val total = c.contentLengthLong
        try {
            c.inputStream.use { input ->
                part.outputStream().buffered(1 shl 17).use { out ->
                    val buf = ByteArray(1 shl 16); var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        onProgress(if (total > 0) (done.toFloat() / total).coerceAtMost(0.99f) else ((done / 2_000_000f) % 99f) / 100f)
                    }
                }
            }
        } finally { c.disconnect() }
        // confere que é um zip com theme.xml antes de aceitar
        val ok = runCatching { java.util.zip.ZipFile(part).use { z -> z.entries().asSequence().any { it.name.endsWith("theme.xml") } } }.getOrDefault(false)
        if (!ok) { part.delete(); error("O tema baixado não tem theme.xml") }
        dest.delete()
        if (!part.renameTo(dest)) { part.copyTo(dest, overwrite = true); part.delete() }
        onProgress(1f)
        return dest
    }

    /** Extrai (uma vez) um arquivo do zip do tema para mostrar na tela. Roda fora da tela principal. */
    fun asset(zip: File, entry: String): File? = runCatching {
        val base = cacheDir ?: return null
        val out = File(base, zip.nameWithoutExtension + "/" + entry.replace(Regex("[^A-Za-z0-9._/-]"), "_"))
        if (out.isFile && out.length() > 0) return out
        val input = EsThemeParser.open(zip, entry) ?: return null
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, out.name + ".tmp")
        input.use { i -> tmp.outputStream().use { i.copyTo(it) } }
        tmp.renameTo(out)
        out
    }.getOrNull()
}

/** Um elemento do tema (image, text, textlist, carousel, video, ...). */
class EsElem(val type: String, val name: String, val extra: Boolean, val order: Int) {
    val props = LinkedHashMap<String, String>()
    /** Imagens: caminho dentro do zip do tema. */
    val paths = ArrayList<String>()
    /** Animações (storyboards do Batocera), por evento: open, activate, activateNext... */
    val storyboards = LinkedHashMap<String, EsStoryboard>()

    /** Cópia com outras propriedades (usada para mexer a posição durante a animação). */
    fun withProps(change: Map<String, String>): EsElem = EsElem(type, name, extra, order).also {
        it.props.putAll(props); it.props.putAll(change); it.paths.addAll(paths); it.storyboards.putAll(storyboards)
    }
}

/** Uma animação de uma propriedade (opacity, scale, rotation, x, y, pos). Tempos em ms. */
class EsAnim(val prop: String, val from: String?, val to: String, val begin: Long, val duration: Long, val mode: String, val forever: Boolean)

class EsStoryboard(val event: String, val forever: Boolean, val repeatAt: Long, val anims: List<EsAnim>) {
    /** Quanto tempo dura uma volta inteira. */
    val length: Long = anims.maxOfOrNull { it.begin + it.duration } ?: 0L
    val endless: Boolean get() = forever || anims.any { it.forever }
}

/** Calcula os valores das animações num instante. */
object EsAnimator {
    fun ease(mode: String, p: Float): Float {
        val x = p.coerceIn(0f, 1f)
        return when (mode.lowercase()) {
            "easein" -> x * x * x
            "easeout" -> 1f - (1f - x) * (1f - x) * (1f - x)
            "easeinout" -> if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
            "bump" -> kotlin.math.sin(x * Math.PI).toFloat()
            else -> x
        }
    }

    private fun nums(s: String?): List<Float>? = s?.trim()?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.isNotEmpty() }

    /**
     * Valores animados no tempo [t] (ms desde o evento), a partir dos valores parados [base].
     * Chaves: opacity, scale, rotation, x, y. Só devolve o que a animação mexe.
     */
    fun values(sb: EsStoryboard, tRaw: Long, base: Map<String, Float>): Map<String, Float> {
        var t = tRaw
        if (sb.forever && sb.length > 0 && t > sb.length) t = sb.repeatAt + (t - sb.length) % (sb.length - sb.repeatAt).coerceAtLeast(1)
        val out = HashMap<String, Float>()
        val byProp = sb.anims.groupBy { it.prop }
        for ((prop, list) in byProp) {
            val keys = if (prop == "pos") listOf("x", "y") else listOf(prop)
            for ((ki, key) in keys.withIndex()) {
                var v = base[key] ?: continue
                var touched = false
                for ((ai, a) in list.sortedBy { it.begin }.withIndex()) {
                    val from = nums(a.from)?.getOrNull(ki)
                    val to = nums(a.to)?.getOrNull(ki) ?: continue
                    var tt = t
                    if (a.forever && a.duration > 0 && tt > a.begin) tt = a.begin + (tt - a.begin) % a.duration
                    if (tt < a.begin) { if (ai == 0 && from != null) { v = from; touched = true }; break }
                    val p = if (a.duration <= 0) 1f else ((tt - a.begin).toFloat() / a.duration)
                    val start = from ?: v
                    v = start + (to - start) * ease(a.mode, p)
                    touched = true
                }
                if (touched) out[key] = v
            }
        }
        return out
    }
}

/** Tema carregado para um sistema: views -> elementos. [zip] = arquivo do tema. */
class EsThemeModel(
    val zip: File,
    val views: Map<String, LinkedHashMap<String, EsElem>>,
    /** customView -> view de onde ela herda (Batocera). */
    val inherits: Map<String, String> = emptyMap(),
    val defaultView: String? = null,
) {
    /** A primeira view pedida que existir; para a lista de jogos usa também a view própria do tema (customView). */
    fun view(vararg names: String): LinkedHashMap<String, EsElem>? {
        names.firstNotNullOfOrNull { views[it]?.takeIf { v -> v.isNotEmpty() } }?.let { return it }
        if (names.any { it == "system" }) return null
        // tema com views próprias (ex.: Fanartstar): junta a view base com a própria
        val custom = (listOfNotNull(defaultView) + inherits.keys).firstOrNull { views[it]?.isNotEmpty() == true } ?: return null
        val merged = LinkedHashMap<String, EsElem>()
        var chain = custom; val seen = HashSet<String>()
        val order = ArrayList<String>()
        while (seen.add(chain)) { order.add(0, chain); chain = inherits[chain] ?: break }
        order.forEach { v -> views[v]?.let { merged.putAll(it) } }
        return merged.takeIf { it.isNotEmpty() }
    }
}

/** Lê o theme.xml do EmulationStation (Batocera) direto do zip: includes, variáveis, subsets e condições. */
object EsThemeParser {
    private val cache = HashMap<String, EsThemeModel>()

    /** Nome do sistema no padrão do EmulationStation a partir do sistema do Arcadia. */
    fun esSystem(system: GameSystem?, id: String): String {
        if (id == "col_fav") return "favorites"
        if (id == "col_recent") return "recent"
        if (id == "col_top") return "mostplayed"
        val sid = system?.id ?: id
        val map = mapOf("wonderswan" to "wswan", "arcade" to "fbneo", "ngp" to "ngpc", "dos" to "dos")
        map[sid]?.let { return it }
        if (!sid.startsWith("hs_")) return sid
        val n = (system?.name ?: sid).lowercase()
        return when {
            n.contains("neo geo") && !n.contains("pocket") -> "neogeo"
            n.contains("cps") || n.contains("capcom play") -> "cps2"
            n.contains("mame") || n.contains("classics") || n.contains("zinc") -> "mame"
            n.contains("dreamcast") -> "dreamcast"
            n.contains("naomi") -> "naomi"
            n.contains("saturn") -> "saturn"
            n.contains("gamecube") -> "gamecube"
            n.contains("msx2") -> "msx2"
            n.contains("msx") -> "msx1"
            n.contains("famicom") -> "famicom"
            n.contains("mega drive") || n.contains("genesis") -> "megadrive"
            n.contains("super nintendo") || n.contains("snes") -> "snes"
            else -> sid.removePrefix("hs_")
        }
    }

    /** Zip aberto uma vez só (temas grandes como o Fanartstar têm milhares de arquivos). */
    private class ZipIndex(val file: File) {
        val zip = java.util.zip.ZipFile(file)
        val names: Map<String, String> = zip.entries().asSequence().filter { !it.isDirectory }.associate { it.name.lowercase() to it.name }
        val prefix: String = names.values.filter { it.endsWith("theme.xml") }.minByOrNull { it.count { c -> c == '/' } }?.substringBeforeLast('/', "") ?: ""
    }
    private val indexes = HashMap<String, ZipIndex>()
    private fun index(zip: File): ZipIndex = synchronized(indexes) {
        indexes[zip.absolutePath]?.takeIf { it.file.length() == zip.length() } ?: ZipIndex(zip).also { indexes[zip.absolutePath] = it }
    }

    fun load(zip: File, systemTheme: String, systemName: String, systemFullName: String): EsThemeModel {
        val key = zip.absolutePath + "|" + systemTheme
        synchronized(cache) { cache[key]?.let { return it } }
        val ix = index(zip)
        val m = Loader(zip, ix.zip, ix.names, ix.prefix, systemTheme, systemName, systemFullName).load()
        synchronized(cache) { cache[key] = m }
        return m
    }

    /** Lê um arquivo de dentro do zip do tema. */
    fun open(zip: File, entry: String): java.io.InputStream? = runCatching {
        val ix = index(zip); val en = ix.zip.getEntry(entry) ?: return null
        ix.zip.getInputStream(en)
    }.getOrNull()

    fun clearCache() {
        synchronized(cache) { cache.clear() }
        synchronized(indexes) { indexes.values.forEach { runCatching { it.zip.close() } }; indexes.clear() }
    }

    /** Junta "a/b" + "./../c/d.png" = "a/c/d.png". */
    fun join(base: String, rel: String): String {
        val parts = ArrayList<String>()
        if (!rel.startsWith("/")) base.split('/').filter { it.isNotEmpty() }.forEach { parts.add(it) }
        for (p in rel.replace('\\', '/').split('/')) when (p) {
            "", "." -> Unit
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
            else -> parts.add(p)
        }
        return parts.joinToString("/")
    }

    private class Loader(
        val zipFile: File, val zip: java.util.zip.ZipFile, val names: Map<String, String>, val prefix: String,
        val sys: String, sysName: String, sysFull: String,
    ) {
        val vars = HashMap<String, String>().apply {
            put("system.theme", sys); put("system.name", sysName); put("system.fullName", sysFull)
            put("lang", "pt"); put("screen.width", "1920"); put("screen.height", "1080"); put("screen.ratio", "16/9")
            put("global.help", "true"); put("global.clock", "false"); put("global.architecture", "arm64")
            put("system.sortedBy", "A-Z"); put("system.cheevos", "false")
        }
        val subsets = HashMap<String, String>()
        val views = LinkedHashMap<String, LinkedHashMap<String, EsElem>>()
        var order = 0
        val visited = HashSet<String>()

        fun find(path: String): String? = names[path.lowercase()]

        val inherits = HashMap<String, String>()
        var defaultView: String? = null

        fun load(): EsThemeModel {
            vars["themePath"] = "/" + prefix
            vars["region"] = "us"
            val start = find(join(prefix, "$sys/theme.xml")) ?: find(join(prefix, "theme.xml"))
            if (start != null) processFile(start)
            return EsThemeModel(zipFile, views, inherits, defaultView)
        }

        fun resolve(s: String): String {
            var out = s
            repeat(4) {
                out = Regex("\\$\\{([A-Za-z0-9_.:-]+)}").replace(out) { m -> vars[m.groupValues[1]] ?: m.value }
            }
            return out.trim()
        }

        fun processFile(entry: String) {
            if (!visited.add(entry) || visited.size > 400) return
            val en = zip.getEntry(entry) ?: return
            val doc = runCatching {
                // temas às vezes têm "&" solto (ex.: "a && b"): conserta antes de ler
                val text = zip.getInputStream(en).use { it.readBytes().toString(Charsets.UTF_8) }
                    .replace(Regex("&(?!(amp|lt|gt|quot|apos|#[0-9]+|#x[0-9a-fA-F]+);)"), "&amp;")
                DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false; isValidating = false }.newDocumentBuilder()
                    .apply { setErrorHandler(null) }
                    .parse(org.xml.sax.InputSource(java.io.StringReader(text)))
            }.getOrNull() ?: return
            doc.documentElement.getAttribute("defaultView").takeIf { it.isNotBlank() && defaultView == null }?.let { defaultView = it }
            processChildren(doc.documentElement, entry.substringBeforeLast('/', ""))
        }

        fun children(e: Element): List<Element> {
            val out = ArrayList<Element>(); val nl = e.childNodes
            for (i in 0 until nl.length) { val n = nl.item(i); if (n.nodeType == Node.ELEMENT_NODE) out.add(n as Element) }
            return out
        }

        fun ok(e: Element): Boolean {
            e.getAttribute("ifSubset").takeIf { it.isNotBlank() }?.let { cond ->
                val all = cond.split(',').all { part ->
                    val name = part.substringBefore(':').trim(); val vals = part.substringAfter(':', "").split('|').map { it.trim() }
                    val cur = subsets[name] ?: return@all true
                    cur in vals
                }
                if (!all) return false
            }
            e.getAttribute("lang").takeIf { it.isNotBlank() }?.let { l -> if (l.split(',').none { it.trim().startsWith("pt") }) return false }
            e.getAttribute("tinyScreen").takeIf { it.isNotBlank() }?.let { if (it == "true") return false }
            e.getAttribute("verticalScreen").takeIf { it.isNotBlank() }?.let { if (it == "true") return false }
            e.getAttribute("ifHelpPrompts").takeIf { it.isNotBlank() }?.let { if (it == "false") return false }
            e.getAttribute("ifCheevos").takeIf { it.isNotBlank() }?.let { if (it == "true") return false }
            e.getAttribute("ifNotArch").takeIf { it.isNotBlank() }?.let { a -> if (a.split(',').any { it.trim() == "arm64" || it.trim() == "android" }) return false }
            e.getAttribute("ifArch").takeIf { it.isNotBlank() }?.let { a -> if (a.split(',').none { it.trim() == "arm64" || it.trim() == "android" }) return false }
            e.getAttribute("if").takeIf { it.isNotBlank() }?.let { if (!EsExpr.truth(resolve(it), vars)) return false }
            return true
        }

        fun processChildren(root: Element, base: String) {
            for (c in children(root)) {
                if (!ok(c)) continue
                when (c.tagName) {
                    "include" -> {
                        val p = resolve(c.textContent ?: "")
                        if (p.isNotBlank() && !p.contains("\${")) find(join(base, p))?.let { processFile(it) }
                    }
                    "subset" -> {
                        val name = c.getAttribute("name")
                        val opts = children(c).filter { it.tagName == "include" }
                        val off = setOf("desactive", "disabled", "disable", "off", "none", "aucun", "no")
                        val isWelcome = name.lowercase().let { n -> n.contains("lismoi") || n.contains("welcome") || n.contains("readme") || n.contains("splash") }
                        val chosen = (if (isWelcome) opts.firstOrNull { it.getAttribute("name").lowercase() in off } else null)
                            ?: opts.firstOrNull { it.hasAttribute("if") && EsExpr.truth(resolve(it.getAttribute("if")), vars) }
                            ?: opts.firstOrNull { it.getAttribute("name").contains("16-9") || it.getAttribute("name").contains("16_9") }
                            ?: opts.firstOrNull { it.getAttribute("name").lowercase().let { n -> n == "intheme" || n == "default" || n == "defaut" } }
                            ?: opts.firstOrNull()
                        if (chosen != null) {
                            subsets[name] = chosen.getAttribute("name")
                            val p = resolve(chosen.textContent ?: "")
                            if (p.isNotBlank() && !p.contains("\${")) find(join(base, p))?.let { processFile(it) }
                        }
                    }
                    "variables" -> for (v in children(c)) if (ok(v)) vars[v.tagName] = resolve(v.textContent ?: "")
                    "view" -> processView(c, base)
                    "customView" -> {
                        c.getAttribute("inherits").takeIf { it.isNotBlank() }?.let { inh -> c.getAttribute("name").split(',').forEach { inherits[it.trim()] = inh.trim() } }
                        processView(c, base)
                    }
                    "feature" -> processChildren(c, base)
                    else -> Unit
                }
            }
        }

        /** Valores do sistema usados nos caminhos: {system:theme}, {system:name}... */
        fun placeholders(s: String): String = s
            .replace("{system:theme}", "\"$sys\"").replace("{system:name}", "\"${vars["system.name"]}\"")
            .replace("{system:fullName}", "\"${vars["system.fullName"]}\"")

        /** Caminho de imagem dentro do zip: aceita firstfile(...), "a" + {system:theme} + "b" e caminhos simples. */
        fun pathEntry(raw: String, base: String): String? {
            val value = raw.trim()
            if (value.isBlank() || value.contains("\${")) return null
            if (value.contains("{game:")) return null            // depende do jogo: não dá para resolver aqui
            fun exists(path: String): String? = find(join(base, path)) ?: find(join(prefix, path))
            val isExpr = value.contains("firstfile(", true) || value.contains('"') || value.startsWith("(")
            if (!isExpr) return exists(placeholders(value).replace("\"", ""))
            val result = EsPathExpr(placeholders(value)) { p -> exists(p) != null }.eval() ?: return null
            return exists(result)
        }

        fun readStoryboard(sb: Element): EsStoryboard? {
            val anims = children(sb).filter { it.tagName == "animation" && ok(it) }.mapNotNull { a ->
                val prop = a.getAttribute("property").trim().takeIf { it in setOf("opacity", "scale", "rotation", "x", "y", "pos") } ?: return@mapNotNull null
                val to = resolve(a.getAttribute("to")).takeIf { it.isNotBlank() && !it.contains("\${") } ?: return@mapNotNull null
                EsAnim(
                    prop, resolve(a.getAttribute("from")).takeIf { it.isNotBlank() && !it.contains("\${") }, to,
                    a.getAttribute("begin").toLongOrNull() ?: 0L, a.getAttribute("duration").toLongOrNull() ?: 0L,
                    a.getAttribute("mode").ifBlank { "linear" }, a.getAttribute("repeat") == "forever",
                )
            }
            if (anims.isEmpty()) return null
            return EsStoryboard(sb.getAttribute("event").ifBlank { "open" }, sb.getAttribute("repeat") == "forever",
                sb.getAttribute("repeatAt").toLongOrNull() ?: 0L, anims)
        }

        fun processView(v: Element, base: String) {
            val vnames = v.getAttribute("name").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            for (el in children(v)) {
                if (!ok(el)) continue
                val elNames = el.getAttribute("name").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val extra = el.getAttribute("extra") == "true"
                for (vn in vnames) {
                    val map = views.getOrPut(vn) { LinkedHashMap() }
                    for (en in elNames) {
                        val target = map.getOrPut(en) { EsElem(el.tagName, en, extra, order++) }
                        for (p in children(el)) {
                            if (!ok(p)) continue
                            if (p.tagName == "storyboard") { readStoryboard(p)?.let { target.storyboards[it.event] = it }; continue }
                            if (children(p).isNotEmpty()) continue // elementos filhos (container/stackpanel) ainda não
                            val value = resolve(p.textContent ?: "")
                            if (p.tagName == "path" || p.tagName.endsWith("Path")) {
                                val entry = pathEntry(value, base)
                                if (p.tagName == "path") { if (entry != null) target.paths.add(0, entry) }
                                else if (entry != null) {
                                    // fontes: extrai já (são poucas) para o Android abrir pelo arquivo
                                    EsThemeStore.asset(zipFile, entry)?.let { target.props[p.tagName] = it.absolutePath }
                                }
                            } else target.props[p.tagName] = value
                        }
                    }
                }
            }
        }
    }
}

/** Expressões de caminho do Batocera: "a" + "b", firstfile("x","y"), stem("..."), parênteses. */
class EsPathExpr(private val src: String, private val exists: (String) -> Boolean) {
    private var i = 0
    fun eval(): String? = runCatching { val v = expr(); v?.trim()?.takeIf { it.isNotEmpty() } }.getOrNull()

    private fun ws() { while (i < src.length && src[i].isWhitespace()) i++ }
    private fun expr(): String? {
        var acc = term() ?: return null
        while (true) {
            ws()
            if (i < src.length && src[i] == '+') { i++; acc += term() ?: return null } else break
        }
        return acc
    }
    private fun term(): String? {
        ws()
        if (i >= src.length) return null
        val c = src[i]
        if (c == '"' || c == '\'') {
            val end = src.indexOf(c, i + 1).takeIf { it > 0 } ?: return null
            val s = src.substring(i + 1, end); i = end + 1; return s
        }
        if (c == '(') { i++; val v = expr(); ws(); if (i < src.length && src[i] == ')') i++; return v }
        val start = i
        while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) i++
        val name = src.substring(start, i).lowercase()
        ws()
        if (name.isNotEmpty() && i < src.length && src[i] == '(') {
            i++
            val args = ArrayList<String>()
            while (true) {
                ws(); if (i < src.length && src[i] == ')') { i++; break }
                args.add(expr() ?: "")
                ws(); if (i < src.length && src[i] == ',') { i++; continue }
                if (i < src.length && src[i] == ')') { i++; break }
                if (i >= src.length) break
            }
            return when (name) {
                "firstfile" -> args.firstOrNull { it.isNotBlank() && exists(it) } ?: ""
                "stem" -> args.firstOrNull()?.substringAfterLast('/')?.substringBeforeLast('.') ?: ""
                "lower" -> args.firstOrNull()?.lowercase() ?: ""
                "upper" -> args.firstOrNull()?.uppercase() ?: ""
                "exists" -> if (args.firstOrNull()?.let(exists) == true) "true" else "false"
                else -> args.firstOrNull() ?: ""
            }
        }
        // texto solto até o próximo + , )
        while (i < src.length && src[i] != '+' && src[i] != ',' && src[i] != ')') i++
        return src.substring(start, i).trim()
    }
}

/** Avalia as expressões simples dos temas ("{screen.ratio} == '16/9'", "a > 1 ? 1 : 0", "true"). */
object EsExpr {
    fun truth(expr: String, vars: Map<String, String> = emptyMap()): Boolean = runCatching {
        var e = Regex("\\{([A-Za-z0-9_.:-]+)}").replace(expr) { m -> "'" + (vars[m.groupValues[1]] ?: "") + "'" }.trim()
        if (e.contains('?')) {
            val cond = e.substringBefore('?'); val rest = e.substringAfter('?')
            return@runCatching truth(if (truth(cond, vars)) rest.substringBefore(':') else rest.substringAfter(':'), vars)
        }
        if (e.contains("||")) return@runCatching e.split("||").any { truth(it, vars) }
        if (e.contains("&&")) return@runCatching e.split("&&").all { truth(it, vars) }
        e = e.trim().removePrefix("(").removeSuffix(")").trim()
        val ops = listOf("==", "!=", ">=", "<=", ">", "<")
        for (op in ops) {
            val i = e.indexOf(op)
            if (i > 0) {
                val a = e.substring(0, i).trim().trim('\'', '"'); val b = e.substring(i + op.length).trim().trim('\'', '"')
                val na = a.toDoubleOrNull(); val nb = b.toDoubleOrNull()
                return@runCatching when (op) {
                    "==" -> a.equals(b, true); "!=" -> !a.equals(b, true)
                    ">" -> na != null && nb != null && na > nb; "<" -> na != null && nb != null && na < nb
                    ">=" -> na != null && nb != null && na >= nb; else -> na != null && nb != null && na <= nb
                }
            }
        }
        val v = e.trim('\'', '"').lowercase()
        !(v == "false" || v == "0" || v.isEmpty())
    }.getOrDefault(true)
}
