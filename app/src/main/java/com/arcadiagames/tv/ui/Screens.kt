package com.arcadiagames.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.GameSystem
import com.arcadiagames.tv.data.Systems
import com.arcadiagames.tv.game.SaveStore
import kotlinx.coroutines.delay

@Composable
fun ArcadiaApp(state: AppState, onRequestPermission: () -> Unit) {
    BackHandler(enabled = state.scrape != null) { state.cancelScrape() }
    BackHandler(enabled = state.scrape == null && state.stack.size > 1) { state.back() }

    Box(
        Modifier.fillMaxSize().background(ArcadiaColors.Background)
            .onPreviewKeyEvent { e ->
                // Share (Select) nos menus: troca o tema
                if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonSelect && state.current != Screen.Settings && state.current != Screen.Controls && !state.library.isEmpty) {
                    state.cycleTheme(); true
                } else false
            },
    ) {
        when {
            !state.hasPermission -> PermissionScreen(onRequestPermission)
            // Só mostra "carregando" na primeira vez (sem biblioteca salva); depois abre na hora.
            !state.scannedOnce && state.library.isEmpty -> CenterMessage("Carregando sua biblioteca…", state.scanStatus ?: "Procurando jogos…")
            else -> Column(Modifier.fillMaxSize()) {
                val theme = if (state.library.isEmpty) UiTheme.STREAMING else state.uiTheme
                val hs = theme != UiTheme.STREAMING
                Box(Modifier.weight(1f)) {
                    when (val screen = state.current) {
                        Screen.Home, Screen.Systems -> when (theme) {
                            UiTheme.ARCADIA -> HubMenuScreen(state)
                            UiTheme.ROLETA -> HsMainMenu(state)
                            UiTheme.ROLETA_CURVA -> CurvedMenuScreen(state)
                            UiTheme.LISTA, UiTheme.GRADE, UiTheme.CARROSSEL, UiTheme.FANART -> SystemCarouselScreen(state)
                            UiTheme.STREAMING -> if (screen == Screen.Home) HomeScreen(state) else SystemsScreen(state)
                            UiTheme.ES -> EsSystemScreen(state)
                            UiTheme.STREAMING_PLUS -> if (screen == Screen.Home) HomeScreen(state) else SystemsScreen(state)
                            UiTheme.FLIPERAMA, UiTheme.NEON84, UiTheme.GALERIA3D, UiTheme.CINEMA -> HsMainMenu(state)
                        }
                        is Screen.System -> when (theme) {
                            UiTheme.ARCADIA -> HubGamesScreen(state, screen.id)
                            UiTheme.ROLETA -> HsSystemScreen(state, screen.id)
                            UiTheme.LISTA -> ListGamesScreen(state, screen.id)
                            UiTheme.GRADE -> GridGamesScreen(state, screen.id)
                            UiTheme.CARROSSEL -> CoverFlowScreen(state, screen.id)
                            UiTheme.ROLETA_CURVA -> CurvedWheelScreen(state, screen.id)
                            UiTheme.FANART -> FanartScreen(state, screen.id)
                            UiTheme.STREAMING -> SystemScreen(state, screen.id)
                            UiTheme.ES -> EsGamesScreen(state, screen.id)
                            UiTheme.STREAMING_PLUS -> StreamingDetalhadoScreen(state, screen.id)
                            UiTheme.FLIPERAMA -> FliperamaScreen(state, screen.id)
                            UiTheme.NEON84 -> Neon84Screen(state, screen.id)
                            UiTheme.GALERIA3D -> Galeria3DScreen(state, screen.id)
                            UiTheme.CINEMA -> CinemaScreen(state, screen.id)
                        }
                        Screen.Settings -> SettingsScreen(state)
                        Screen.EsThemes -> EsThemeStoreScreen(state)
                        Screen.Controls -> ControlsScreen(state)
                        Screen.Catalog -> CatalogScreen(state)
                    }
                }
                if ((hs && state.current != Screen.Settings) || state.current == Screen.EsThemes || state.current == Screen.Controls || state.current == Screen.Catalog) Unit else when (state.current) {
                    is Screen.System -> HintBar("A / ✕" to "jogar", "B / ○" to "voltar", "L1 R1" to "trocar sistema")
                    else -> HintBar("A / ✕" to "abrir", "B / ○" to "voltar", "↑" to "menu")
                }
            }
        }

        state.download?.let { DownloadOverlay(it) }
        state.scrape?.let { ScrapeOverlay(it) { state.cancelScrape() } }
        state.message?.let { msg ->
            Box(Modifier.fillMaxSize().padding(bottom = 64.dp), contentAlignment = Alignment.BottomCenter) {
                Text(
                    msg,
                    color = Color.White,
                    fontSize = 17.sp,
                    modifier = Modifier
                        .background(Color(0xE6000000), RoundedCornerShape(10.dp))
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- cabeçalho

@Composable
private fun Header(state: AppState, selected: Screen) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 56.dp, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArcadiaLogo()
        Spacer(Modifier.width(36.dp))
        NavItem("Início", selected == Screen.Home) { state.open(Screen.Home) }
        NavItem("Sistemas", selected == Screen.Systems) { state.open(Screen.Systems) }
        NavItem("Catálogo", selected == Screen.Catalog) { state.open(Screen.Catalog) }
        NavItem("Configurações", selected == Screen.Settings) { state.open(Screen.Settings) }
        Spacer(Modifier.weight(1f))
        NavItem("Buscar capas", false) { state.scrapeAll() }
        NavItem(if (state.scanning) "Atualizando…" else "Atualizar biblioteca", false) { state.refresh() }
    }
}

@Composable
private fun NavItem(label: String, selected: Boolean, onClick: () -> Unit) {
    FocusBox(shape = RoundedCornerShape(8.dp), focusedScale = 1f, onClick = onClick) { focused ->
        Text(
            label,
            color = if (selected || focused) Color.White else ArcadiaColors.TextSecondary,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier
                .background(if (focused) ArcadiaColors.Chip else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

// ---------------------------------------------------------------- início

@Composable
fun HomeScreen(state: AppState) {
    val lib = state.library
    if (lib.isEmpty) {
        Column(Modifier.fillMaxSize()) {
            Header(state, Screen.Home)
            EmptyLibrary(state)
        }
        return
    }
    val recents = state.recentGames
    val initial = recents.firstOrNull() ?: lib.all.firstOrNull { it.video != null } ?: lib.all.first()
    var focusedGame by remember { mutableStateOf(initial) }
    val firstCard = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstCard.requestFocus() }
    }

    LaunchedEffect(focusedGame.id) { delay(400); state.requestInfo(focusedGame) }

    Column(Modifier.fillMaxSize()) {
        // altura medida para a fileira de capas caber inteira na TV (com a barra de dicas embaixo)
        Box(Modifier.fillMaxWidth().height(262.dp).background(ArcadiaColors.Surface)) {
            if (focusedGame.theme != null) {
                // Tema do HyperSpin adaptado ao destaque de streaming
                ThemeBanner(focusedGame, Modifier.fillMaxSize())
            } else {
                GamePreview(
                    focusedGame,
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 72.dp, end = 56.dp)
                        .size(width = 336.dp, height = 189.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
            Header(state, Screen.Home)
            Column(
                Modifier.padding(start = 56.dp, top = 84.dp).width(580.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(metaLine(focusedGame.system, focusedGame), color = ArcadiaColors.AccentLight, fontSize = 12.sp, letterSpacing = 1.sp)
                GameTitle(focusedGame, fontSize = 34.sp, logoHeight = 64.dp)
                Text(
                    focusedGame.description?.substringBefore("\n\n(C)")
                        ?: listOfNotNull(focusedGame.title.takeIf { focusedGame.logo != null }, focusedGame.developer).joinToString(" · ").ifEmpty { "Aperte A para jogar." },
                    color = ArcadiaColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp,
                )
                com.arcadiagames.tv.data.TechSpecs.forSystem(focusedGame.system)?.let { tech ->
                    Text("⚙ Tecnologia: $tech", color = Color(0xFFB9C3E0), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
                }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            var first = true
            if (recents.isNotEmpty()) {
                val requester = firstCard
                first = false
                item(key = "recent") {
                    GameRow("Continuar jogando", recents, requester, onFocus = { focusedGame = it }, onNeedCover = { state.requestCover(it) }, coverStatus = { state.coverStatus[it.id] }) { state.play(it) }
                }
            }
            Systems.all.forEach { system ->
                val games = lib.games(system.id)
                if (games.isNotEmpty()) {
                    val requester = if (first) firstCard else null
                    first = false
                    item(key = system.id) {
                        GameRow(system.name, games, requester, onFocus = { focusedGame = it }, onNeedCover = { state.requestCover(it) }, coverStatus = { state.coverStatus[it.id] }) { state.play(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameRow(
    title: String,
    games: List<Game>,
    firstRequester: FocusRequester?,
    onFocus: (Game) -> Unit,
    onNeedCover: (Game) -> Unit = {},
    coverStatus: (Game) -> Boolean? = { null },
    onClick: (Game) -> Unit,
) {
    Column(Modifier.padding(top = 6.dp)) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 56.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(games, key = { _, g -> g.id }) { index, game ->
                val mod = if (index == 0 && firstRequester != null) Modifier.focusRequester(firstRequester) else Modifier
                if (game.cover == null) LaunchedEffect(game.id) { onNeedCover(game) }
                GameCard(game, mod, onFocused = { onFocus(game) }, onClick = { onClick(game) }, status = if (game.cover == null) coverStatus(game) else null)
            }
        }
    }
}

@Composable
private fun GameCard(game: Game, modifier: Modifier = Modifier, onFocused: () -> Unit, onClick: () -> Unit, status: Boolean? = null) {
    Column(Modifier.width(118.dp)) {
        FocusBox(modifier.width(118.dp).height(158.dp), onFocused = onFocused, onClick = onClick) {
            GameArt(game, Modifier.fillMaxSize())
            if (status != null) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000)).padding(vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (status) "⟳ Buscando capa…" else "Capa não encontrada", color = if (status) Color(0xFFFFD36B) else Color(0xFFB0B0C0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(game.title, color = ArcadiaColors.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EmptyLibrary(state: AppState) {
    val button = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { button.requestFocus() }
    }
    CenterMessage(
        "Sua biblioteca está vazia",
        "Copie seus jogos para a pasta Arcadia/roms na memória do aparelho, uma pasta para cada sistema " +
            "(por exemplo, Arcadia/roms/snes para Super Nintendo). Depois aperte Atualizar biblioteca.",
    ) {
        ActionButton("Atualizar biblioteca", primary = true, modifier = Modifier.focusRequester(button)) { state.refresh() }
    }
}

// ---------------------------------------------------------------- sistemas

@Composable
fun SystemsScreen(state: AppState) {
    val lib = state.library
    var focused by remember { mutableStateOf(Systems.all.firstOrNull { lib.games(it.id).isNotEmpty() } ?: Systems.all.first()) }
    val firstTile = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { firstTile.requestFocus() }
    }
    val previewGame = lib.games(focused.id).let { games -> games.firstOrNull { it.video != null } ?: games.firstOrNull() }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(290.dp).background(ArcadiaColors.Surface)) {
            GamePreview(
                previewGame,
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 84.dp, end = 56.dp)
                    .size(width = 352.dp, height = 198.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Header(state, Screen.Systems)
            Column(Modifier.padding(start = 56.dp, top = 110.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(listOf(focused.manufacturer.uppercase(), focused.year.takeIf { it > 0 }?.toString(), focused.bits.ifEmpty { null }).filterNotNull().joinToString(" · "), color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 1.sp)
                Text(focused.name, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                val count = lib.games(focused.id).size
                Text(
                    if (count == 0) "Nenhum jogo ainda · copie para Arcadia/roms/${focused.id}" else "$count jogos",
                    color = ArcadiaColors.TextSecondary,
                    fontSize = 15.sp,
                )
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            var first = true
            Systems.manufacturers.forEach { maker ->
                val group = Systems.all.filter { it.manufacturer == maker }
                if (group.isEmpty()) return@forEach
                val requester = if (first) firstTile else null
                first = false
                item(key = maker) {
                    Column(Modifier.padding(top = 16.dp)) {
                        Text(maker, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 56.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(group, key = { _, s -> s.id }) { index, system ->
                                val mod = if (index == 0 && requester != null) Modifier.focusRequester(requester) else Modifier
                                SystemTile(system, lib.games(system.id).size, lib.systemLogos[system.id], mod, onFocused = { focused = system }) {
                                    if (lib.games(system.id).isEmpty()) {
                                        state.showMessage("Copie os jogos de ${system.name} para Arcadia/roms/${system.id} e atualize a biblioteca.")
                                    } else {
                                        state.open(Screen.System(system.id))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemTile(system: GameSystem, count: Int, logo: java.io.File?, modifier: Modifier, onFocused: () -> Unit, onClick: () -> Unit) {
    FocusBox(modifier.width(190.dp).height(88.dp), onFocused = onFocused, onClick = onClick) {
        if (logo != null) {
            Box(Modifier.fillMaxSize().background(Color(system.color)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                coil.compose.AsyncImage(
                    model = logo, contentDescription = system.name,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(52.dp).align(Alignment.TopCenter),
                )
                Text(if (count == 1) "1 jogo" else "$count jogos", color = Color(0xB3FFFFFF), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomStart))
            }
            return@FocusBox
        }
        Column(
            Modifier.fillMaxSize().background(Color(system.color)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(system.name, color = if (count > 0) Color.White else ArcadiaColors.TextMuted, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 19.sp)
            Text(if (count == 1) "1 jogo" else "$count jogos", color = Color(0xB3FFFFFF), fontSize = 12.sp)
        }
    }
}

// ---------------------------------------------------------------- dentro de um sistema

@Composable
fun SystemScreen(state: AppState, systemId: String) {
    val system = Systems.byId(systemId) ?: return
    val games = state.library.games(systemId)
    val withGames = Systems.all.filter { state.library.games(it.id).isNotEmpty() }
    val index = withGames.indexOfFirst { it.id == systemId }
    val prev = if (index > 0) withGames[index - 1] else null
    val next = if (index >= 0 && index < withGames.lastIndex) withGames[index + 1] else null

    var selected by remember(systemId) { mutableStateOf(games.firstOrNull()) }
    val firstCard = remember(systemId) { FocusRequester() }
    LaunchedEffect(systemId) {
        delay(120)
        runCatching { firstCard.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.ButtonL1 -> { prev?.let { state.replace(Screen.System(it.id)) }; true }
                    Key.ButtonR1 -> { next?.let { state.replace(Screen.System(it.id)) }; true }
                    else -> false
                }
            },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 56.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaLogo()
            Spacer(Modifier.weight(1f))
            Text(prev?.let { "‹ L1  ${it.name}" } ?: "", color = ArcadiaColors.TextMuted, fontSize = 14.sp)
            Spacer(Modifier.width(16.dp))
            Text(system.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(16.dp))
            Text(next?.let { "${it.name}  R1 ›" } ?: "", color = ArcadiaColors.TextMuted, fontSize = 14.sp)
        }

        if (games.isEmpty()) {
            CenterMessage("Nenhum jogo de ${system.name}", "Copie os jogos para Arcadia/roms/${system.id}." + (system.biosNote?.let { "\n$it." } ?: ""))
            return@Column
        }

        val game = selected ?: games.first()
        val hasSave = remember(game.id) { SaveStore(game.system, game.file).hasState() }
        Box(
            Modifier
                .padding(horizontal = 56.dp)
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ArcadiaColors.Surface),
        ) {
        if (game.theme != null) ThemeBanner(game, Modifier.fillMaxSize())
        Row(
            Modifier.fillMaxSize().padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            if (game.theme == null) GamePreview(game, Modifier.size(width = 380.dp, height = 214.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.width(if (game.theme != null) 560.dp else 680.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(metaLine(system, game), color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 1.sp)
                GameTitle(game, fontSize = 34.sp, logoHeight = 64.dp, maxLines = 1)
                Text(
                    game.description ?: "Sem sinopse ainda. Adicione um gamelist.xml (gerado pelo Skraper) para ver a sinopse completa aqui.",
                    color = ArcadiaColors.TextSecondary,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasSave) Chip("Progresso salvo · continua de onde parou")
                    if (game.onUsb) Chip("No pen drive")
                    game.developer?.let { Chip(it) }
                }
            }
        }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            gridItemsIndexed(games, key = { _, g -> g.id }) { i, g ->
                val mod = if (i == 0) Modifier.focusRequester(firstCard) else Modifier
                Column {
                    FocusBox(mod.fillMaxWidth().height(170.dp), onFocused = { selected = g }, onClick = { state.play(g) }) {
                        GameArt(g, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(g.title, color = ArcadiaColors.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- outras telas

@Composable
private fun PermissionScreen(onRequestPermission: () -> Unit) {
    val button = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { button.requestFocus() }
    }
    CenterMessage(
        "Bem-vindo ao Arcadia Games",
        "Para encontrar seus jogos, o app precisa de acesso aos arquivos do aparelho. " +
            "Na próxima tela, ative a permissão para o Arcadia Games e volte.",
    ) {
        ActionButton("Permitir acesso aos arquivos", primary = true, modifier = Modifier.focusRequester(button), onClick = onRequestPermission)
    }
}

@Composable
private fun DownloadOverlay(download: DownloadState) {
    Box(Modifier.fillMaxSize().background(Color(0xD90D0D12)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(460.dp).background(ArcadiaColors.Surface, RoundedCornerShape(16.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("PREPARANDO O EMULADOR", color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 2.sp)
            Text(download.systemName, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(
                progress = { download.progress },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = ArcadiaColors.Accent,
                trackColor = ArcadiaColors.Chip,
            )
            Text(
                "Baixando só desta vez (${(download.progress * 100).toInt()}%). Depois funciona sem internet.",
                color = ArcadiaColors.TextSecondary,
                fontSize = 14.sp,
            )
        }
    }
}

// ---------------------------------------------------------------- configurações

@Composable
fun SettingsScreen(state: AppState) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { first.requestFocus() }
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = ArcadiaColors.Accent,
        unfocusedBorderColor = ArcadiaColors.Chip,
        focusedLabelColor = ArcadiaColors.AccentLight,
        unfocusedLabelColor = ArcadiaColors.TextMuted,
        cursorColor = ArcadiaColors.Accent,
    )
    val total = state.library.all.size
    val withCover = state.library.all.count { it.cover != null }
    val withVideo = state.library.all.count { it.video != null }
    val withDesc = state.library.all.count { it.description != null }

    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
        Header(state, Screen.Settings)
        Box(Modifier.padding(horizontal = 56.dp).padding(bottom = 16.dp)) { ThemePicker(state) }
        Row(Modifier.padding(horizontal = 56.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Versão ${com.arcadiagames.tv.BuildConfig.VERSION_NAME}", color = Color(0xFFFFD36B), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Capas, vídeos e sinopses", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    "O Arcadia busca sozinho, em segundo plano, capas, sinopses e vídeos na internet " +
                        "(Arcade Database, LaunchBox e libretro-thumbnails), sem conta e sem senha. " +
                        "Tudo é salvo nas pastas do HyperSpin no HD externo.",
                    color = ArcadiaColors.TextSecondary, fontSize = 15.sp, lineHeight = 22.sp,
                )
                ActionButton("🎮  Configurar controles (PS4 e Shield)", primary = true) { state.open(Screen.Controls) }
                ActionButton("📚  Catálogo: todos os jogos de cada plataforma", primary = true) { state.open(Screen.Catalog) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionButton("Buscar o que falta", primary = true) { state.scrapeAll(onlyMissing = true) }
                    ActionButton("Buscar tudo de novo") { state.scrapeAll(onlyMissing = false) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sua biblioteca", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Chip("$total jogos")
                Chip("$withCover com capa")
                Chip("$withVideo com vídeo")
                Chip("$withDesc com sinopse")
                if (state.library.unsupported.isNotEmpty()) {
                    Text(
                        "No HyperSpin também há: ${state.library.unsupported.joinToString(", ")} (ainda não suportados).",
                        color = ArcadiaColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.width(360.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Pasta do Arcadia: ${com.arcadiagames.tv.data.ArcadiaPaths.root.absolutePath}" +
                        (if (com.arcadiagames.tv.data.ArcadiaPaths.onExternal) " (HD externo)" else " (memória do Shield — ligue o HD)") + "\n" +
                        "Arcadia Games ${com.arcadiagames.tv.BuildConfig.VERSION_NAME} · software livre (GPL-3.0)\n" +
                        "Emuladores: LibretroDroid e LemuroidCores · Dados: Arcade Database, LaunchBox e libretro-thumbnails",
                    color = ArcadiaColors.TextMuted, fontSize = 13.sp, lineHeight = 19.sp,
                )
            }
        }
    }
}

@Composable
private fun ScrapeOverlay(scrape: ScrapeState, onCancel: () -> Unit) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { cancel.requestFocus() }
    }
    Box(Modifier.fillMaxSize().background(Color(0xD90D0D12)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(520.dp).background(ArcadiaColors.Surface, RoundedCornerShape(16.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("BUSCANDO CAPAS, VÍDEOS E SINOPSES", color = ArcadiaColors.AccentLight, fontSize = 13.sp, letterSpacing = 2.sp)
            Text(scrape.current, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(
                progress = { if (scrape.total == 0) 0f else scrape.done.toFloat() / scrape.total },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = ArcadiaColors.Accent,
                trackColor = ArcadiaColors.Chip,
            )
            Text("${scrape.done} de ${scrape.total} · ${scrape.found} encontrados", color = ArcadiaColors.TextSecondary, fontSize = 14.sp)
            ActionButton("Parar", modifier = Modifier.focusRequester(cancel), onClick = onCancel)
        }
    }
}
