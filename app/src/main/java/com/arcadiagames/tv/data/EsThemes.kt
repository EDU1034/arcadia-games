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

    /** Pasta do HyperSpin no HD (definida quando a biblioteca é lida). Os temas vão para lá, não para a memória do Shield. */
    @Volatile var hyperSpinRoot: File? = null

    /** Pastas do app nos HDs/pendrives (Android/data/...): o Android sempre deixa o app gravar nelas. */
    @Volatile var appUsbDirs: List<File> = emptyList()

    private val internalRoot: File get() = File(ArcadiaPaths.root, "esthemes")

    private fun writable(d: File): Boolean = runCatching {
        d.mkdirs(); val t = File(d, ".teste"); t.writeText("ok"); t.delete(); true
    }.getOrDefault(false)

    @Volatile private var cachedRoot: File? = null
    val root: File get() {
        cachedRoot?.let { return it }
        val hs = hyperSpinRoot
        val r = hs?.let { File(it, "Arcadia/temas-batocera") }?.takeIf { writable(it) }
            ?: hs?.let { h -> appUsbDirs.firstOrNull { it.absolutePath.startsWith(volumeOf(h) + "/") } }
                ?.let { File(it, "temas-batocera") }?.takeIf { writable(it) }
            ?: appUsbDirs.map { File(it, "temas-batocera") }.firstOrNull { writable(it) }
            ?: internalRoot
        if (hs != null) cachedRoot = r
        return r
    }

    /** "/storage/XXXX-XXXX" do caminho. */
    private fun volumeOf(f: File): String = f.absolutePath.split('/').take(3).joinToString("/")

    private fun bases(): List<File> = (listOf(root, internalRoot) + appUsbDirs.map { File(it, "temas-batocera") } +
        listOfNotNull(hyperSpinRoot?.let { File(it, "Arcadia/temas-batocera") })).distinct()

    /** Pasta do tema baixado (onde está o theme.xml), no HD ou no aparelho, ou null. */
    fun installedDir(e: Entry): File? {
        for (base in bases()) {
            val d = File(base, e.folder)
            if (!File(d, ".completo").exists()) continue      // download que ficou pela metade
            if (File(d, "theme.xml").exists()) return d
            d.listFiles()?.firstOrNull { File(it, "theme.xml").exists() }?.let { return it }
        }
        return null
    }

    fun delete(e: Entry) { bases().forEach { File(it, e.folder).deleteRecursively() } }

    /** Baixa o tema do GitHub do autor e descompacta em Arcadia/esthemes/<pasta>. */
    suspend fun download(e: Entry, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        try { downloadTo(root, e, onProgress) }
        catch (t: Throwable) {
            val failed = root
            if (failed == internalRoot) throw t
            File(failed, e.folder).deleteRecursively()
            cachedRoot = internalRoot
            downloadTo(internalRoot, e, onProgress)   // HD recusou: guarda no aparelho
        }
    }

    private val badChars = Regex("[:*?\"<>|\\\\]")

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
        val dest = File(root, e.folder)
        val tmpZip = File(root, e.folder + ".zip.part")
        root.mkdirs()
        val c = runCatching { open("https://codeload.github.com/${e.repo}/zip/refs/heads/$branch") }
            .recoverCatching { open("https://codeload.github.com/${e.repo}/zip/refs/heads/" + if (branch == "main") "master" else "main") }.getOrThrow()
        val total = c.contentLengthLong
        c.inputStream.use { input ->
            tmpZip.outputStream().use { out ->
                val buf = ByteArray(1 shl 16); var done = 0L
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    onProgress(if (total > 0) (done.toFloat() / total) * 0.85f else ((done / 1_000_000f) % 85f) / 100f)
                }
            }
        }
        c.disconnect()
        dest.deleteRecursively(); dest.mkdirs()
        ZipInputStream(tmpZip.inputStream().buffered(1 shl 16)).use { zin ->
            while (true) {
                val en = zin.nextEntry ?: break
                val rel = en.name.substringAfter('/', "").replace(badChars, "_")  // tira a pasta "repo-branch/"
                if (rel.isEmpty() || rel.contains("..")) continue
                if (rel.endsWith(".7z") || rel.endsWith(".psd")) continue
                val f = File(dest, rel)
                runCatching { if (en.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { zin.copyTo(it) } } }
            }
        }
        tmpZip.delete()
        File(dest, ".completo").writeText("ok")
        onProgress(1f)
        return installedDir(e) ?: error("O tema baixado não tem theme.xml")
    }
}

/** Um elemento do tema (image, text, textlist, carousel, video, ...). */
class EsElem(val type: String, val name: String, val extra: Boolean, val order: Int) {
    val props = LinkedHashMap<String, String>()
    val paths = ArrayList<String>()
}

/** Tema carregado para um sistema: views -> elementos. */
class EsThemeModel(val dir: File, val views: Map<String, LinkedHashMap<String, EsElem>>) {
    fun view(vararg names: String): LinkedHashMap<String, EsElem>? = names.firstNotNullOfOrNull { views[it]?.takeIf { v -> v.isNotEmpty() } }
}

/** Lê o theme.xml do EmulationStation (Batocera): includes, variáveis, subsets e condições. */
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

    fun load(dir: File, systemTheme: String, systemName: String, systemFullName: String): EsThemeModel {
        val key = dir.absolutePath + "|" + systemTheme
        synchronized(cache) { cache[key]?.let { return it } }
        val m = Loader(dir, systemTheme, systemName, systemFullName).load()
        synchronized(cache) { cache[key] = m }
        return m
    }

    fun clearCache() = synchronized(cache) { cache.clear() }

    private class Loader(val dir: File, val sys: String, sysName: String, sysFull: String) {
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

        fun load(): EsThemeModel {
            val sysFile = File(dir, "$sys/theme.xml")
            val start = if (sysFile.exists()) sysFile else File(dir, "theme.xml")
            processFile(start)
            return EsThemeModel(dir, views)
        }

        fun resolve(s: String): String {
            var out = s
            repeat(4) {
                out = Regex("\\$\\{([A-Za-z0-9_.:-]+)}").replace(out) { m -> vars[m.groupValues[1]] ?: m.value }
            }
            return out.trim()
        }

        fun processFile(f: File) {
            if (!f.exists() || !visited.add(f.canonicalPath) || visited.size > 200) return
            val doc = runCatching {
                DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false; isValidating = false }.newDocumentBuilder().parse(f)
            }.getOrNull() ?: return
            processChildren(doc.documentElement, f.parentFile ?: dir)
        }

        fun children(e: Element): List<Element> {
            val out = ArrayList<Element>(); val nl = e.childNodes
            for (i in 0 until nl.length) { val n = nl.item(i); if (n.nodeType == Node.ELEMENT_NODE) out.add(n as Element) }
            return out
        }

        fun ok(e: Element): Boolean {
            e.getAttribute("ifSubset").takeIf { it.isNotBlank() }?.let { cond ->
                // "a:x|y, b:z"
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

        fun processChildren(root: Element, base: File) {
            for (c in children(root)) {
                if (!ok(c)) continue
                when (c.tagName) {
                    "include" -> {
                        val p = resolve(c.textContent ?: "")
                        if (p.isNotBlank()) processFile(File(base, p.removePrefix("./")))
                    }
                    "subset" -> {
                        val name = c.getAttribute("name")
                        val opts = children(c).filter { it.tagName == "include" }
                        val chosen = opts.firstOrNull { it.hasAttribute("if") && EsExpr.truth(resolve(it.getAttribute("if")), vars) }
                            ?: opts.firstOrNull { it.getAttribute("name").contains("16-9") || it.getAttribute("name").contains("16_9") }
                            ?: opts.firstOrNull()
                        if (chosen != null) {
                            subsets[name] = chosen.getAttribute("name")
                            val p = resolve(chosen.textContent ?: "")
                            if (p.isNotBlank()) processFile(File(base, p.removePrefix("./")))
                        }
                    }
                    "variables" -> for (v in children(c)) if (ok(v)) vars[v.tagName] = resolve(v.textContent ?: "")
                    "view" -> processView(c, base)
                    "feature" -> processChildren(c, base)
                    else -> Unit
                }
            }
        }

        fun processView(v: Element, base: File) {
            val names = v.getAttribute("name").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            for (el in children(v)) {
                if (!ok(el)) continue
                val elNames = el.getAttribute("name").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                val extra = el.getAttribute("extra") == "true"
                for (vn in names) {
                    val map = views.getOrPut(vn) { LinkedHashMap() }
                    for (en in elNames) {
                        val target = map.getOrPut(en) { EsElem(el.tagName, en, extra, order++) }
                        for (p in children(el)) {
                            if (!ok(p)) continue
                            if (children(p).isNotEmpty()) continue // elementos filhos (container/stackpanel) não são suportados
                            val value = resolve(p.textContent ?: "")
                            if (p.tagName == "path" || p.tagName.endsWith("Path")) {
                                val file = resolveFile(value, base)
                                if (p.tagName == "path") { if (file != null) target.paths.add(file.absolutePath) }
                                else if (file != null) target.props[p.tagName] = file.absolutePath
                            } else target.props[p.tagName] = value
                        }
                    }
                }
            }
        }

        fun resolveFile(value: String, base: File): File? {
            if (value.isBlank() || value.contains("\${")) return null
            val v = value.removePrefix("./")
            val candidates = listOf(File(base, v), File(dir, v), File(value))
            return candidates.firstOrNull { it.exists() && it.isFile }
        }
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
