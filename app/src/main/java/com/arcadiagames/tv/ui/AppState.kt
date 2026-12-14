package com.arcadiagames.tv.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arcadiagames.tv.data.CoreManager
import com.arcadiagames.tv.data.DeviceProfile
import com.arcadiagames.tv.data.ArcadeDb
import com.arcadiagames.tv.data.ExternalLauncher
import com.arcadiagames.tv.data.InfoStore
import com.arcadiagames.tv.data.LaunchBoxDb
import com.arcadiagames.tv.data.LibraryCache
import com.arcadiagames.tv.data.ScrapeTried
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.Library
import com.arcadiagames.tv.data.LibraryScanner
import com.arcadiagames.tv.data.Systems
import com.arcadiagames.tv.data.RecentStore
import com.arcadiagames.tv.data.RomPreparer
import com.arcadiagames.tv.data.ScrapedMedia
import com.arcadiagames.tv.data.Scraper
import com.arcadiagames.tv.data.Thumbnails
import kotlinx.coroutines.Job
import com.arcadiagames.tv.game.GameActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data object Systems : Screen
    data class System(val id: String) : Screen
    data object Settings : Screen
    data object EsThemes : Screen
    data object Controls : Screen
    data object Catalog : Screen
}

data class ScrapeState(val done: Int, val total: Int, val current: String, val found: Int)

data class DownloadState(val systemName: String, val progress: Float)

class AppState(private val context: Context, private val scope: CoroutineScope) {

    var hasPermission by mutableStateOf(false)
    var library by mutableStateOf(Library.EMPTY)
        private set

    /** Só para os testes automáticos: biblioteca de mentira. */
    internal fun setLibraryForTest(lib: Library) { library = lib }
    var scanning by mutableStateOf(false)
    /** O que a varredura está lendo agora (mostrado na tela). */
    var scanStatus by mutableStateOf<String?>(null)
        private set
    var scannedOnce by mutableStateOf(false)
        private set
    var download by mutableStateOf<DownloadState?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    private var recentIds by mutableStateOf(listOf<String>())

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()

    var scrape by mutableStateOf<ScrapeState?>(null)
    /** Busca silenciosa em segundo plano (sem tela). */
    var backgroundStatus by mutableStateOf<String?>(null)
        private set
    private var scrapeJob: Job? = null
    val scraper = Scraper(context)

    private val uiPrefs = context.getSharedPreferences("arcadia_ui", Context.MODE_PRIVATE)
    /** Estilo da interface: roleta e temas do HyperSpin, ou streaming (estilo Netflix). */
    /** Tema escolhido em Configurações → Tema. */
    var uiTheme by mutableStateOf(
        UiTheme.from(uiPrefs.getString("ui_theme", null), if (uiPrefs.getBoolean("hub_style", true)) UiTheme.ARCADIA else UiTheme.STREAMING).let { t ->
            // O tema do Batocera fechou o app na última vez: abre no tema Arcadia para não ficar preso.
            if (t == UiTheme.ES && uiPrefs.getBoolean("es_guard", false)) {
                uiPrefs.edit().putString("ui_theme", UiTheme.ARCADIA.name).putBoolean("es_guard", false).putBoolean("es_failed", true).apply()
                UiTheme.ARCADIA
            } else t
        }
    )
        private set

    /** Marca/desmarca a proteção enquanto o tema do Batocera abre. */
    fun esGuard(on: Boolean) = uiPrefs.edit().putBoolean("es_guard", on).commit()
    fun takeEsFailed(): Boolean = uiPrefs.getBoolean("es_failed", false).also { if (it) uiPrefs.edit().remove("es_failed").apply() }

    fun changeTheme(t: UiTheme) {
        uiTheme = t
        uiPrefs.edit().putString("ui_theme", t.name).apply()
        // volta para o início do tema novo
        stack.clear(); stack.add(Screen.Home)
    }

    val hyperSpinStyle: Boolean get() = uiTheme != UiTheme.STREAMING && uiTheme != UiTheme.STREAMING_PLUS

    // ---------------- temas do Batocera
    var esThemeDir by mutableStateOf(uiPrefs.getString("es_theme_dir", null))
        private set
    var esDownload by mutableStateOf<Pair<String, Float>?>(null)
        private set
    var esVersion by mutableStateOf(0)
        private set

    /** A: se já baixado, usa; senão baixa (para a pasta do HyperSpin no HD) e usa. */
    fun esUse(t: com.arcadiagames.tv.data.EsThemeStore.Entry) {
        if (esDownload != null) return
        scope.launch {
            val dir = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.arcadiagames.tv.data.EsThemeStore.installedDir(t) }.getOrNull() }
            if (dir != null) { applyEs(dir, t.name); return@launch }
            esDownload = t.name to 0f
            val r = runCatching { com.arcadiagames.tv.data.EsThemeStore.download(t) { p -> esDownload = t.name to p } }
            esDownload = null; esVersion++
            r.onSuccess { applyEs(it, t.name) }
                .onFailure { showMessage("Não foi possível baixar ${t.name}: ${it.message}") }
        }
    }

    private fun applyEs(dir: java.io.File, name: String) {
        com.arcadiagames.tv.data.EsThemeParser.clearCache()
        esThemeDir = dir.absolutePath
        uiPrefs.edit().putString("es_theme_dir", dir.absolutePath).apply()
        changeTheme(UiTheme.ES)
        showMessage("Tema do Batocera: $name")
    }

    fun esDelete(t: com.arcadiagames.tv.data.EsThemeStore.Entry) {
        scope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.arcadiagames.tv.data.EsThemeStore.delete(t) } }
            esVersion++
            showMessage("${t.name} apagado")
        }
    }

    /** Botão Share nos menus: passa para o próximo tema. */
    fun cycleTheme() {
        val all = UiTheme.entries
        changeTheme(all[(all.indexOf(uiTheme) + 1) % all.size])
        showMessage("Tema: ${uiTheme.label}")
    }

    // ---------------- favoritos e estatísticas de jogo
    private val statsPrefs = context.getSharedPreferences("arcadia_stats", android.content.Context.MODE_PRIVATE)
    var favorites by mutableStateOf(statsPrefs.getStringSet("favorites", emptySet())!!.toSet())
        private set
    /** Muda quando as estatísticas mudam (para as telas se atualizarem). */
    var statsVersion by mutableStateOf(0)
        private set

    fun toggleFavorite(g: Game) {
        favorites = if (g.id in favorites) favorites - g.id else favorites + g.id
        statsPrefs.edit().putStringSet("favorites", favorites).apply()
        showMessage(if (g.id in favorites) "★ ${g.title} nos favoritos" else "${g.title} saiu dos favoritos")
    }

    fun playCount(id: String): Int = statsPrefs.getInt("n:$id", 0)

    // ---------------- tempo jogado (conta de quando abre o jogo até voltar para o Arcadia)
    private var playingId: String? = null
    private var playingSince = 0L
    fun playMinutes(id: String): Int = statsPrefs.getInt("t:$id", 0)
    fun playTimeLabel(id: String): String? {
        val m = playMinutes(id); if (m <= 0) return null
        return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
    }
    fun onBackFromGame() {
        val id = playingId ?: return
        val mins = ((System.currentTimeMillis() - playingSince) / 60_000L).toInt().coerceIn(0, 12 * 60)
        playingId = null
        if (mins > 0) { statsPrefs.edit().putInt("t:$id", playMinutes(id) + mins).apply(); statsVersion++ }
    }
    private fun lastPlayed(id: String): Long = statsPrefs.getLong("t:$id", 0L)

    fun lastPlayedLabel(id: String): String? {
        val t = lastPlayed(id).takeIf { it > 0 } ?: return null
        val days = ((System.currentTimeMillis() - t) / 86_400_000L).toInt()
        return when (days) { 0 -> "Hoje"; 1 -> "Ontem"; else -> "Há $days dias" }
    }

    private fun recordPlay(g: Game) {
        statsPrefs.edit().putInt("n:${g.id}", playCount(g.id) + 1).putLong("t:${g.id}", System.currentTimeMillis()).apply()
        statsVersion++
    }

    data class MenuEntry(val id: String, val name: String, val logo: java.io.File?)

    /** Raiz do HyperSpin no HD (para salvar temas lá). */
    private fun updateHsRoot() {
        com.arcadiagames.tv.data.EsThemeStore.hyperSpinRoot = library.all.firstNotNullOfOrNull { it.hsMedia }?.parentFile?.parentFile
    }

    /** Consoles com jogos + coleções automáticas (Favoritos, Mais jogados, Recentes). */
    fun menuEntries(): List<MenuEntry> {
        val lib = library
        if (com.arcadiagames.tv.data.EsThemeStore.hyperSpinRoot == null) updateHsRoot()
        val cols = listOf(
            MenuEntry("col_fav", "★ Favoritos", null),
            MenuEntry("col_recent", "Jogados recentemente", null),
            MenuEntry("col_top", "Mais jogados", null),
        ).filter { gamesFor(it.id).isNotEmpty() }
        val systems = Systems.all.filter { lib.games(it.id).isNotEmpty() }.map { MenuEntry(it.id, it.name, lib.systemLogos[it.id]) }
        return cols + systems
    }

    /** Jogos de um console ou de uma coleção. */
    fun gamesFor(id: String): List<Game> = when (id) {
        "col_fav" -> library.all.filter { it.id in favorites }.sortedBy { it.title.lowercase() }
        "col_recent" -> recentGames
        "col_top" -> library.all.filter { playCount(it.id) > 0 }.sortedByDescending { playCount(it.id) }.take(50)
        else -> library.games(id)
    }

    fun changeStyle(on: Boolean) = changeTheme(if (on) UiTheme.ARCADIA else UiTheme.STREAMING)
    var hsMenuIndex = 0
    val hsGameIndex = HashMap<String, Int>()

    private val recent = RecentStore(context)
    private val cores = CoreManager(context)

    val recentGames: List<Game> get() = recentIds.mapNotNull { library.find(it) }

    /** Recomendações: mesmo gênero e fabricante dos jogos que a pessoa joga (ou do jogo em foco). */
    fun recommendations(focus: Game?, limit: Int = 14): Pair<String, List<Game>> {
        val recents = recentGames
        val seeds = (listOfNotNull(focus) + recents.take(5)).distinctBy { it.id }
        val genre = seeds.firstNotNullOfOrNull { it.genre }
        val makers = seeds.mapNotNull { it.developer }.toSet()
        val systems = seeds.map { it.system.id }.toSet()
        val exclude = seeds.map { it.id }.toSet() + recents.map { it.id }
        val scored = library.all.asSequence()
            .filter { it.id !in exclude }
            .map { g ->
                var score = 0.0
                if (genre != null && g.genre.equals(genre, true)) score += 3
                if (g.developer != null && g.developer in makers) score += 2
                if (g.system.id in systems) score += 1
                if (g.theme != null) score += 0.6
                if (g.video != null) score += 0.4
                if (g.cover != null) score += 0.3
                g to score + (g.id.hashCode() and 0xFF) / 2550.0
            }
            .filter { it.second >= 1.0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
            .toList()
        val title = if (genre != null) "Porque você gosta de $genre" else "Recomendados para você"
        return title to scored
    }

    fun open(screen: Screen) {
        if (current == screen) return
        if (screen == Screen.Home) {
            stack.clear()
            stack.add(Screen.Home)
        } else {
            stack.add(screen)
        }
    }

    /** Troca a tela atual sem empilhar (usado no L1/R1 entre sistemas). */
    fun replace(screen: Screen) {
        stack[stack.lastIndex] = screen
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun onResumed() {
        if (!hasPermission) return
        if (!scannedOnce) refresh() else recentIds = recent.ids()
    }

    private var cacheTried = false

    fun refresh(reason: String? = null) {
        if (scanning) return
        scanning = true
        scope.launch {
            // Abre na hora com a biblioteca salva; o HD é conferido em segundo plano.
            if (!cacheTried && library.isEmpty) {
                cacheTried = true
                withContext(Dispatchers.IO) { LibraryCache.load(context) }?.takeIf { !it.isEmpty }?.let {
                    library = it
                    recentIds = recent.ids()
                    prepareEmulators(it)
                }
            }
            val fromCache = !library.isEmpty
            val oldSig = if (fromCache) LibraryCache.signature(library) else 0
            val lib = withContext(Dispatchers.IO) {
                val ok = LibraryScanner.ensureFolders()
                if (!ok) null else LibraryScanner.scan(context) { status -> scanStatus = status }
            }
            scanStatus = null
            if (lib == null) {
                showMessage("Não foi possível criar a pasta Arcadia. Verifique a permissão de arquivos.")
            } else if (fromCache && !lib.isEmpty && LibraryCache.signature(lib) == oldSig) {
                // Nada mudou no HD: mantém a tela como está (e termina de traduzir as sinopses).
                translateAll()
            } else {
                library = lib
                withContext(Dispatchers.IO) { LibraryCache.save(context, lib) }
                prepareEmulators(lib)
                if (!autoScraped) {
                    autoScraped = true
                    scope.launch {
                        // Busca sozinha a sinopse e a capa dos jogos que ainda não têm (fontes grátis).
                        while (preparing) delay(2000)
                        scrapeAll(silent = true)
                    }
                }
                val usb = lib.all.count { it.onUsb }
                val detail = if (usb > 0) " ($usb no pen drive)" else ""
                if (scannedOnce) showMessage((reason?.let { "$it · " } ?: "") + "Biblioteca atualizada: ${lib.all.size} jogos$detail")
            }
            recentIds = recent.ids()
            scanning = false
            scannedOnce = true
        }
    }

    private var preparing = false
    private var autoScraped = false

    /** Baixa sozinho, em segundo plano, os emuladores de todos os sistemas que têm jogos. */
    private fun prepareEmulators(lib: Library) {
        if (preparing) return
        val missing = lib.bySystem.filter { it.value.isNotEmpty() }.keys
            .mapNotNull { Systems.byId(it) }
            .filter { !it.externalOnly && it.core.isNotEmpty() && !cores.isInstalled(it) }
            .distinctBy { it.core to it.buildbot }
        if (missing.isEmpty()) return
        preparing = true
        scope.launch {
            var done = 0
            for (system in missing) {
                showMessage("Preparando os emuladores (${done + 1} de ${missing.size}): ${system.name}…")
                runCatching { cores.download(system) {} }
                runCatching { if (!cores.hasAssets(system)) cores.downloadAssets(system) {} }
                done++
            }
            showMessage("Emuladores prontos: ${missing.size} sistemas configurados.")
            preparing = false
        }
    }

    fun play(game: Game, fresh: Boolean = false, slot: Int = 0) {
        if (download != null) return
        recordPlay(game)
        playingId = game.id; playingSince = System.currentTimeMillis()
        // Emulador separado (como no HyperSpin para Android): MAME4droid, Flycast, Dolphin, RetroArch...
        game.launcher?.let { launcher ->
            recent.add(game.id)
            recentIds = recent.ids()
            if (launcher.launch(context, game.file)) {
                showMessage("Abrindo ${game.title} no ${launcher.appName}…")
            } else {
                val tip = ExternalLauncher.KNOWN[launcher.packageName]?.second?.let { " $it." } ?: ""
                showMessage("Para jogar ${game.system.name}, instale o ${launcher.appName} na TV.$tip Abrindo a loja…")
                launcher.openStore(context)
            }
            return
        }
        if (game.system.externalOnly) {
            showMessage("${game.system.name} precisa de um emulador separado configurado no HyperSpin (Settings_Android).")
            return
        }
        scope.launch {
            val system = game.system
            if (!cores.isInstalled(system)) {
                download = DownloadState(system.name, 0f)
                val ok = runCatching {
                    cores.download(system) { p -> download = DownloadState(system.name, p) }
                }.isSuccess
                download = null
                if (!ok) {
                    showMessage("Não foi possível baixar o emulador de ${system.name}. Verifique a internet e tente de novo.")
                    return@launch
                }
            }
            if (!cores.hasAssets(system)) {
                download = DownloadState(system.name, 0f)
                val ok = runCatching {
                    cores.downloadAssets(system) { p -> download = DownloadState(system.name, p) }
                }.isSuccess
                download = null
                if (!ok) {
                    showMessage("Não foi possível baixar os arquivos do emulador de ${system.name}. Verifique a internet.")
                    return@launch
                }
            }
            if (DeviceProfile.stillHeavy(system)) showMessage("${system.name} é pesado: funciona melhor em aparelhos mais fortes.")
            val path = withContext(Dispatchers.IO) { RomPreparer.prepare(context, game) }
            if (path == null) {
                showMessage("Não foi possível abrir o arquivo do jogo.")
                return@launch
            }
            recent.add(game.id)
            recentIds = recent.ids()
            GameActivity.start(
                context, system.id, path, game.file.absolutePath, game.title, fresh, slot,
                com.arcadiagames.tv.game.SideArtInfo(game.title, game.cover, game.logo, game.year, game.developer, game.theme),
            )
        }
    }

    /**
     * Busca capa, vídeo e sinopse para os jogos que ainda não têm, em cascata:
     * 1) ScreenScraper (capa, sinopse e vídeo) quando o APK tem a chave de desenvolvedor;
     * 2) libretro-thumbnails (só capa, sem cadastro) quando ainda faltar a capa.
     */
    fun scrapeAll(onlyMissing: Boolean = true, silent: Boolean = false) {
        if (scrapeJob != null) return
        val tried = if (silent) ScrapeTried.load(context) else emptySet()
        val games = library.all.filter { g ->
            (!onlyMissing || g.cover == null || !InfoStore.hasDescription(g) || (ArcadeDb.supports(g) && g.video == null) ||
                (scraper.hasDevKey && !ScrapedMedia.hasScraped(g) && g.video == null)) &&
                g.id !in tried // em segundo plano não repete o que já procurou (fica salvo no aparelho)
        }
        if (games.isEmpty()) {
            if (!silent) showMessage("Todos os jogos já têm capa e sinopse.")
            return
        }
        val attempted = mutableListOf<String>()
        var saved = 0
        fun flushTried() {
            if (attempted.size > saved) { ScrapeTried.add(context, attempted.subList(saved, attempted.size).toList()); saved = attempted.size }
        }
        // Em segundo plano não mostra tela nenhuma; na busca manual mostra o progresso.
        fun progress(st: ScrapeState) { if (silent) backgroundStatus = st.current else scrape = st }
        scrapeJob = scope.launch {
            var found = 0
            var note: String? = null
            val arcade = games.filter { ArcadeDb.supports(it) }
            val consoles = games.filter { !ArcadeDb.supports(it) }

            // 1) Arcade (MAME, Neo Geo, CPS, Classics): Arcade Database, pelo nome da ROM. Grátis, sem chave.
            for ((i, game) in arcade.withIndex()) {
                if (InfoStore.hasDescription(game) && game.cover != null && game.video != null) continue
                progress(ScrapeState(i, arcade.size, "Fliperama: " + game.title, found))
                if (runCatching { ArcadeDb.fetch(game) }.getOrDefault(false)) found++
                attempted.add(game.id)
                if (attempted.size - saved >= 50) withContext(Dispatchers.IO) { flushTried() }
                delay(250)
            }

            // 2) Consoles: base do LaunchBox (um arquivo só, com sinopse de todos os consoles). Grátis, sem chave.
            val noDesc = consoles.filter { !InfoStore.hasDescription(it) }
            if (noDesc.isNotEmpty()) {
                found += runCatching {
                    LaunchBoxDb.fill(context, noDesc) { phase, p ->
                        progress(ScrapeState((p * 100).toInt(), 100, phase, found))
                    }
                }.getOrElse { note = "Não foi possível baixar a base de sinopses."; 0 }
                if (note == null) attempted.addAll(noDesc.map { it.id })
            }

            // 3) ScreenScraper (se o APK tiver a chave): vídeo e o que ainda faltar. 4) Capas do libretro.
            var useScreenScraper = scraper.hasDevKey
            val rest = consoles.filter { g ->
                g.cover == null || (useScreenScraper && (!InfoStore.hasDescription(g) || (g.video == null && !ScrapedMedia.hasScraped(g))))
            }
            for ((i, game) in rest.withIndex()) {
                progress(ScrapeState(i, rest.size, game.title, found))
                var ok = false
                if (useScreenScraper) {
                    when (val r = runCatching { scraper.scrape(game) }.getOrDefault(Scraper.Result.NotFound)) {
                        Scraper.Result.Found -> ok = true
                        Scraper.Result.NotFound -> Unit
                        is Scraper.Result.Stop -> {
                            note = r.reason
                            useScreenScraper = false
                        }
                    }
                    delay(1200) // respeita o limite de pedidos do ScreenScraper
                }
                val hasCover = withContext(Dispatchers.IO) { ScrapedMedia.fill(game).cover != null }
                if (!hasCover && Thumbnails.supports(game.system)) {
                    if (runCatching { Thumbnails.fetchCover(game) }.getOrDefault(false)) ok = true
                }
                if (ok) found++
                attempted.add(game.id)
            }
            withContext(Dispatchers.IO) { flushTried() }
            scrape = null
            backgroundStatus = null
            scrapeJob = null
            if (!silent) {
                val summary = "Sinopses e capas: $found jogos atualizados"
                showMessage(note?.let { "$it $summary." } ?: summary)
            }
            if (found > 0) refreshMedia()
            translateAll()
        }
    }

    private var translateJob: kotlinx.coroutines.Job? = null

    /** Sinopses em português: traduz no aparelho, em segundo plano, as que estão em inglês. */
    fun translateAll() {
        if (translateJob?.isActive == true) return
        translateJob = scope.launch {
            val games = library.all
            val todo = withContext(Dispatchers.IO) { games.filter { runCatching { com.arcadiagames.tv.data.PtTranslator.needs(it) }.getOrDefault(false) } }
            if (todo.isEmpty()) return@launch
            if (!withContext(Dispatchers.IO) { com.arcadiagames.tv.data.PtTranslator.ready() }) return@launch
            var done = 0
            for ((i, g) in todo.withIndex()) {
                if (scrapeJob?.isActive == true) delay(500)
                backgroundStatus = "Traduzindo sinopses para português: ${i + 1} de ${todo.size}"
                if (withContext(Dispatchers.IO) { runCatching { com.arcadiagames.tv.data.PtTranslator.translateGame(g) }.getOrDefault(false) }) done++
                if (done > 0 && done % 40 == 0) refreshMedia()
            }
            backgroundStatus = null
            if (done > 0) refreshMedia()
        }
    }

    fun cancelScrape() {
        scrapeJob?.cancel()
        scrapeJob = null
        scrape = null
        showMessage("Busca de capas interrompida")
        refreshNow()
    }

    private val coverQueue = kotlinx.coroutines.channels.Channel<Game>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private val coverRequested = java.util.Collections.synchronizedSet(HashSet<String>())
    private var coverWorker: Job? = null

    private val infoRequested = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Jogo em destaque sem sinopse: busca na hora (fliperama: história completa do arcade-history). */
    fun requestInfo(game: Game) {
        if (!game.description.isNullOrBlank() || !ArcadeDb.supports(game) || !infoRequested.add(game.id)) return
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ArcadeDb.fetch(game) }.getOrDefault(false) }
            if (ok) { refreshMedia(); translateAll() }
        }
    }

    /** Busca na hora a capa de um jogo que aparece nas fileiras (fliperama: flyer; consoles: libretro). */
    /** Situação da busca de capa de cada jogo: true = buscando agora, false = não achou. */
    val coverStatus = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    fun requestCover(game: Game) {
        if (game.cover != null || !coverRequested.add(game.id)) return
        if (!ArcadeDb.supports(game) && !Thumbnails.supports(game.system)) { coverStatus[game.id] = false; return }
        coverStatus[game.id] = true
        coverQueue.trySend(game)
        if (coverWorker == null) coverWorker = scope.launch {
            var got = 0
            while (true) {
                val g = kotlinx.coroutines.withTimeoutOrNull(700) { coverQueue.receive() }
                if (g == null) {
                    if (got > 0) { refreshMedia(); got = 0 }
                    val next = coverQueue.receive()
                    coverQueue.trySend(next)
                    continue
                }
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        if (ArcadeDb.supports(g)) ArcadeDb.fetch(g) else if (Thumbnails.supports(g.system)) Thumbnails.fetchCover(g) else false
                    }.getOrDefault(false)
                }
                if (ok) { got++; if (got >= 6) { refreshMedia(); got = 0 } } else coverStatus[g.id] = false
            }
        }
    }

    /** Aplica as capas, vídeos e sinopses baixados sem varrer o HD de novo. */
    private fun refreshMedia() {
        scope.launch {
            val current = library
            val lib = withContext(Dispatchers.IO) {
                val hs = ScrapedMedia.HsIndex()
                val by = current.bySystem.mapValues { (sid, list) ->
                    val sys = Systems.byId(sid) ?: return@mapValues list
                    val idx = ScrapedMedia.index(sys)
                    list.map { ScrapedMedia.fill(it, idx, hs) }
                }
                current.copy(bySystem = by).also { LibraryCache.save(context, it) }
            }
            library = lib
        }
    }

    private fun refreshNow() {
        scope.launch {
            val lib = withContext(Dispatchers.IO) { LibraryScanner.scan(context).also { LibraryCache.save(context, it) } }
            library = lib
        }
    }

    fun showMessage(text: String) {
        message = text
        scope.launch {
            delay(5000)
            if (message == text) message = null
        }
    }
}
