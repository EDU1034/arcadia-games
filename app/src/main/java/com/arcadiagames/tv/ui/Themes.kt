package com.arcadiagames.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.arcadiagames.tv.data.Game
import kotlinx.coroutines.delay

/** Temas de tela do Arcadia (Configurações → Tema). */
enum class UiTheme(val label: String, val hint: String) {
    ARCADIA("Arcadia", "Vídeo grande, tema do HyperSpin e roleta"),
    LISTA("Lista", "Carrossel de consoles e lista de jogos com ficha (estilo Batocera)"),
    GRADE("Grade de capas", "Mural com as capas de todos os jogos"),
    CARROSSEL("Carrossel de capas", "Capas passando em fila, a escolhida maior no centro"),
    ROLETA_CURVA("Roleta curva", "Tema do HyperSpin inteiro + roleta curva de faixas"),
    FANART("Fanart", "Arte do jogo na tela toda, ficha, vídeo inclinado e caixas"),
    ROLETA("Roleta clássica", "HyperSpin puro: tema inteiro e roleta"),
    STREAMING("Streaming", "Fileiras de capas, como um app de filmes"),
    STREAMING_PLUS("Streaming detalhado", "Tema do HyperSpin + ficha completa, abas, saves com foto e parecidos"),
    FLIPERAMA("Fliperama", "Tema do HyperSpin dentro de um gabinete com marquise acesa"),
    NEON84("Neon 84", "Céu roxo, chão neon que anda e logos dos jogos no chão"),
    GALERIA3D("Galeria 3D", "Capas em 3D com reflexo e o tema numa TV"),
    CINEMA("Cinema", "Tema do HyperSpin grande, zoom lento e faixas de vidro"),
    ES("Tema do Batocera", "Usa um dos 84 temas do Batocera (baixe na loja)");

    companion object {
        fun from(name: String?, fallback: UiTheme) = entries.firstOrNull { it.name == name } ?: fallback
    }
}

private val Gold = Color(0xFFD6B46E)

/** Botões do rodapé, sempre à vista. */
@Composable
fun ButtonBar(vararg keysAndLabels: String, modifier: Modifier = Modifier) {
    val items = keysAndLabels.toList().chunked(2).filter { it.size == 2 }.map { it[0] to it[1] }
    Row(
        modifier.fillMaxWidth().background(Color(0xF0080810)).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { (key, label) ->
            Box(Modifier.background(Color(0xFF3C3C48), RoundedCornerShape(12.dp)).padding(horizontal = 9.dp, vertical = 2.dp)) {
                Text(key, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            Text(label, color = Color(0xFFDCDCE4), fontSize = 12.sp)
            Spacer(Modifier.width(18.dp))
        }
    }
}

// ================================================================ carrossel de consoles (Lista, Grade, Carrossel)

@Composable
fun SystemCarouselScreen(state: AppState) {
    val entries = state.menuEntries()
    if (entries.isEmpty()) { HomeScreen(state); return }
    var index by remember { mutableIntStateOf(state.hsMenuIndex.coerceIn(0, entries.lastIndex)) }
    val entry = entries[index]
    val games = remember(entry.id, state.library, state.favorites, state.statsVersion) { state.gamesFor(entry.id) }
    val bgGame = remember(entry.id, games.size) { games.firstOrNull { it.cover != null } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); runCatching { focus.requestFocus() } }
    fun move(d: Int) { index = ((index + d) % entries.size + entries.size) % entries.size; state.hsMenuIndex = index }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0xFF0A0814))
            .focusRequester(focus).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionRight, Key.ButtonR1 -> { move(1); true }
                    Key.DirectionLeft, Key.ButtonL1 -> { move(-1); true }
                    Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { state.open(Screen.System(entry.id)); true }
                    Key.Menu, Key.ButtonStart -> { state.open(Screen.Settings); true }
                    else -> false
                }
            },
    ) {
        // fundo: capa de um jogo do console, escurecida
        if (bgGame?.cover != null) {
            AsyncImage(bgGame.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f })
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xCC0A0814), Color(0x660A0814), Color(0xCC0A0814)))))
        Box(Modifier.padding(start = 28.dp, top = 20.dp)) { ArcadiaLogo(height = 30.dp) }

        // faixa do carrossel
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(150.dp).background(Color(0x99000000)))
        val slot = maxWidth / 5
        Row(Modifier.align(Alignment.Center).fillMaxWidth().height(150.dp), verticalAlignment = Alignment.CenterVertically) {
            for (off in -2..2) {
                val e = entries[((index + off) % entries.size + entries.size) % entries.size]
                val sel = off == 0
                val scale by animateFloatAsState(if (sel) 1.25f else 0.85f, label = "s")
                Box(Modifier.width(slot).fillMaxHeight().graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (sel) 1f else 0.55f }, contentAlignment = Alignment.Center) {
                    if (e.logo != null) {
                        AsyncImage(e.logo, e.name, contentScale = ContentScale.Fit, modifier = Modifier.width(slot * 0.85f).height(90.dp))
                    } else {
                        Text(e.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.Center).padding(top = 230.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(entry.name.uppercase(), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            val fav = games.count { it.id in state.favorites }
            Text("${games.size} jogos disponíveis" + if (fav > 0 && !entry.id.startsWith("col_")) "  ·  $fav favoritos" else "", color = Color(0xFFD2D2DC), fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val dots = minOf(entries.size, 9)
                val start = (index - dots / 2).coerceIn(0, (entries.size - dots).coerceAtLeast(0))
                for (i in start until start + dots) Box(Modifier.size(7.dp).background(if (i == index) Color.White else Color(0xFF6E6E78), RoundedCornerShape(4.dp)))
            }
        }
        ButtonBar("A", "Abrir", "←→", "Console", "Options", "Configurações", modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/** Teclas comuns das telas de jogos dos temas novos. Retorna true se tratou. */
private fun gameKeys(
    key: Key, state: AppState, systemId: String, games: List<Game>, index: Int, setIndex: (Int) -> Unit,
): Boolean {
    val entries = state.menuEntries()
    val pos = entries.indexOfFirst { it.id == systemId }
    fun letterJump(dir: Int): Int {
        val letter = games.getOrNull(index)?.title?.firstOrNull()?.uppercaseChar() ?: return index
        return if (dir > 0) games.indexOfFirst { g -> (g.title.firstOrNull()?.uppercaseChar() ?: ' ') > letter }.takeIf { it >= 0 } ?: 0
        else {
            val prev = games.take(index).lastOrNull { it.title.firstOrNull()?.uppercaseChar() != letter }?.title?.firstOrNull()?.uppercaseChar()
            if (prev == null) games.lastIndex else games.indexOfFirst { it.title.firstOrNull()?.uppercaseChar() == prev }
        }
    }
    return when (key) {
        Key.ButtonL1 -> { entries.getOrNull(pos - 1)?.let { state.hsMenuIndex = pos - 1; state.replace(Screen.System(it.id)) }; true }
        Key.ButtonR1 -> { entries.getOrNull(pos + 1)?.let { state.hsMenuIndex = pos + 1; state.replace(Screen.System(it.id)) }; true }
        Key.ButtonL2 -> { setIndex(letterJump(-1)); true }
        Key.ButtonR2 -> { setIndex(letterJump(1)); true }
        Key.ButtonY -> { games.getOrNull(index)?.let { state.toggleFavorite(it) }; true }
        Key.Menu, Key.ButtonStart -> { state.open(Screen.Settings); true }
        else -> false
    }
}

@Composable
private fun SystemHeader(state: AppState, systemId: String, count: Int, extra: String = "ordem A–Z") {
    val entry = state.menuEntries().firstOrNull { it.id == systemId }
    Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (entry?.logo != null) AsyncImage(entry.logo, entry.name, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, modifier = Modifier.height(36.dp).width(170.dp))
        else Text(entry?.name ?: "", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Text("$count jogos  ·  $extra", color = Color(0xFFC8C8D4), fontSize = 13.sp)
    }
}

@Composable
private fun InfoGrid(state: AppState, g: Game) {
    val rows = listOfNotNull(
        g.year?.let { "Lançamento" to it }, g.developer?.let { "Desenvolvedora" to it }, g.genre?.let { "Gênero" to it },
        g.players?.let { "Jogadores" to it }, "Vezes jogado" to state.playCount(g.id).toString(),
        state.lastPlayedLabel(g.id)?.let { "Último jogo" to it }, "Sistema" to g.system.name,
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.chunked(2).forEach { pair ->
            Row {
                pair.forEach { (k, v) ->
                    Row(Modifier.weight(1f)) {
                        Text(k, color = Color(0xFF9696A8), fontSize = 12.sp, modifier = Modifier.width(104.dp))
                        Text(v, color = Color(0xFFF0F0F5), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ================================================================ tema LISTA (estilo Batocera)

@Composable
fun ListGamesScreen(state: AppState, systemId: String) {
    val games = remember(systemId, state.library, state.favorites, state.statsVersion) { state.gamesFor(systemId) }
    if (games.isEmpty()) { CenterMessage("Nenhum jogo aqui ainda", "Volte e escolha outro console."); return }
    var index by remember(systemId) { mutableIntStateOf((state.hsGameIndex[systemId] ?: 0).coerceIn(0, games.lastIndex)) }
    val g = games[index.coerceIn(0, games.lastIndex)]
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 5).coerceAtLeast(0))
    val first = remember { FocusRequester() }
    LaunchedEffect(systemId) { delay(80); runCatching { first.requestFocus() } }
    fun set(i: Int) { index = i; state.hsGameIndex[systemId] = i }
    var jump by remember { mutableIntStateOf(-1) }
    LaunchedEffect(jump) { if (jump >= 0) { listState.scrollToItem((jump - 5).coerceAtLeast(0)); delay(30); runCatching { first.requestFocus() }; jump = -1 } }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E0E16), Color(0xFF1A122E))))
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false
                else gameKeys(e.key, state, systemId, games, index) { set(it); jump = it }
            },
    ) {
        SystemHeader(state, systemId, games.size)
        Box(Modifier.padding(horizontal = 26.dp).fillMaxWidth().height(1.dp).background(Color(0xFF3C3C50)))
        Row(Modifier.weight(1f).padding(top = 8.dp)) {
            LazyColumn(state = listState, modifier = Modifier.weight(0.46f).fillMaxHeight(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
                itemsIndexed(games, key = { _, it -> it.id }) { i, item ->
                    val sel = i == index
                    FocusBox(
                        Modifier.fillMaxWidth().height(32.dp).then(if (sel) Modifier.focusRequester(first) else Modifier),
                        focusedScale = 1f, onFocused = { set(i) }, onClick = { state.play(item) },
                    ) { focused ->
                        Row(
                            Modifier.fillMaxSize().background(if (focused) ArcadiaColors.Accent else Color.Transparent, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text((if (item.id in state.favorites) "★ " else "") + item.title, color = if (focused) Color.White else Color(0xFFCDCDD7),
                                fontSize = 15.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Column(Modifier.weight(0.54f).fillMaxHeight().padding(end = 22.dp, start = 8.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
                    val v = g.video
                    if (v != null) VideoPreview(v, Modifier.fillMaxSize(), fill = false, sound = true)
                    else if (g.cover != null) AsyncImage(g.cover, g.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    else GameArt(g, Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.height(124.dp)) {
                    Box(Modifier.width(100.dp).fillMaxHeight()) {
                        if (g.cover != null) AsyncImage(g.cover, g.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        InfoGrid(state, g)
                        Spacer(Modifier.height(6.dp))
                        Text(g.description?.replace(Regex("\\s+"), " ") ?: "Sinopse ainda não baixada.", color = Color(0xFFD7D7E1), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        ButtonBar("A", "Jogar", "B", "Voltar", "Y", if (g.id in state.favorites) "Tirar favorito" else "Favorito", "L1/R1", "Console", "L2/R2", "Letra", "Options", "Menu")
    }
}

// ================================================================ tema GRADE DE CAPAS

@Composable
fun GridGamesScreen(state: AppState, systemId: String) {
    val games = remember(systemId, state.library, state.favorites, state.statsVersion) { state.gamesFor(systemId) }
    if (games.isEmpty()) { CenterMessage("Nenhum jogo aqui ainda", "Volte e escolha outro console."); return }
    var index by remember(systemId) { mutableIntStateOf((state.hsGameIndex[systemId] ?: 0).coerceIn(0, games.lastIndex)) }
    val g = games[index.coerceIn(0, games.lastIndex)]
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = index)
    val first = remember { FocusRequester() }
    LaunchedEffect(systemId) { delay(80); runCatching { first.requestFocus() } }
    fun set(i: Int) { index = i; state.hsGameIndex[systemId] = i }
    var jump by remember { mutableIntStateOf(-1) }
    LaunchedEffect(jump) { if (jump >= 0) { gridState.scrollToItem(jump); delay(30); runCatching { first.requestFocus() }; jump = -1 } }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF0C0B14))
            .onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else gameKeys(e.key, state, systemId, games, index) { set(it); jump = it } },
    ) {
        if (g.cover != null) AsyncImage(g.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.16f })
        Column(Modifier.fillMaxSize()) {
            SystemHeader(state, systemId, games.size)
            Row(Modifier.padding(horizontal = 26.dp), verticalAlignment = Alignment.Bottom) {
                Text((if (g.id in state.favorites) "★ " else "") + g.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                Spacer(Modifier.width(14.dp))
                Text(listOfNotNull(g.year, g.genre, g.developer).joinToString(" · "), color = Color(0xFFC8C8D4), fontSize = 13.sp, maxLines = 1)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(7), state = gridState, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(games, key = { _, it -> it.id }) { i, item ->
                    LaunchedEffect(item.id, item.cover) { if (item.cover == null) state.requestCover(item) }
                    FocusBox(
                        Modifier.fillMaxWidth().height(150.dp).then(if (i == index) Modifier.focusRequester(first) else Modifier),
                        focusedScale = 1.1f, onFocused = { set(i) }, onClick = { state.play(item) },
                    ) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF181824))) {
                            if (item.cover != null) AsyncImage(item.cover, item.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            else GameArt(item, Modifier.fillMaxSize())
                            if (item.id in state.favorites) Text("★", color = Gold, fontSize = 18.sp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
                        }
                    }
                }
            }
        }
        ButtonBar("A", "Jogar", "B", "Voltar", "Y", "Favorito", "L1/R1", "Console", "L2/R2", "Letra", modifier = Modifier.align(Alignment.BottomCenter))
    }
}

// ================================================================ tema CARROSSEL DE CAPAS

@Composable
fun CoverFlowScreen(state: AppState, systemId: String) {
    val games = remember(systemId, state.library, state.favorites, state.statsVersion) { state.gamesFor(systemId) }
    if (games.isEmpty()) { CenterMessage("Nenhum jogo aqui ainda", "Volte e escolha outro console."); return }
    var index by remember(systemId) { mutableIntStateOf((state.hsGameIndex[systemId] ?: 0).coerceIn(0, games.lastIndex)) }
    val g = games[index.coerceIn(0, games.lastIndex)]
    val focus = remember { FocusRequester() }
    LaunchedEffect(systemId) { delay(60); runCatching { focus.requestFocus() } }
    fun set(i: Int) { index = i.coerceIn(0, games.lastIndex); state.hsGameIndex[systemId] = index }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionRight -> { set(index + 1); true }
                    Key.DirectionLeft -> { set(index - 1); true }
                    Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { state.play(g); true }
                    else -> gameKeys(e.key, state, systemId, games, index) { set(it) }
                }
            },
    ) {
        // fundo: vídeo do jogo
        val v = g.video
        if (v != null) VideoPreview(v, Modifier.fillMaxSize(), fill = false, sound = true)
        else if (g.cover != null) AsyncImage(g.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.4f })
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99000000), 0.45f to Color(0x22000000), 1f to Color(0xF2000000))))
        Box(Modifier.padding(start = 26.dp, top = 18.dp)) { ArcadiaLogo(height = 28.dp) }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(bottom = 44.dp)) {
            Column(Modifier.padding(start = 30.dp, end = 30.dp)) {
                Text((if (g.id in state.favorites) "★ " else "") + g.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(g.year, g.genre, g.developer, g.system.name).joinToString(" · "), color = Color(0xFFD2D2DC), fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text(g.description?.replace(Regex("\\s+"), " ") ?: "", color = Color(0xFFE1E1E8), fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.62f))
            }
            Spacer(Modifier.height(14.dp))
            // fila de capas, a escolhida maior no centro
            val cw = 118.dp
            Row(Modifier.fillMaxWidth().height(190.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                for (off in -4..4) {
                    val i = index + off
                    val item = games.getOrNull(i)
                    val sel = off == 0
                    Box(Modifier.width(if (sel) cw * 1.3f else cw).height(if (sel) 184.dp else 140.dp).padding(horizontal = 6.dp)
                        .graphicsLayer { alpha = if (item == null) 0f else 1f - kotlin.math.abs(off) * 0.13f }) {
                        if (item != null) {
                            LaunchedEffect(item.id, item.cover) { if (item.cover == null) state.requestCover(item) }
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color(0xFF15151E))
                                .then(if (sel) Modifier.border(3.dp, Gold, RoundedCornerShape(10.dp)) else Modifier)) {
                                if (item.cover != null) AsyncImage(item.cover, item.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                                else GameArt(item, Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        ButtonBar("A", "Jogar", "←→", "Escolher", "B", "Voltar", "Y", "Favorito", "L1/R1", "Console", modifier = Modifier.align(Alignment.BottomCenter))
    }
}

// ================================================================ escolha do tema (Configurações)

@Composable
fun ThemePicker(state: AppState) {
    val selFocus = remember { FocusRequester() }
    // Configurações abre já com o foco no tema atual
    LaunchedEffect(Unit) { delay(250); runCatching { selFocus.requestFocus() } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tema  (${UiTheme.entries.size} opções — ←→ para escolher, A para usar; no menu, o botão Share também troca)", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            itemsIndexed(UiTheme.entries.toList()) { _, t ->
                val sel = state.uiTheme == t
                FocusBox(
                    Modifier.width(190.dp).height(118.dp).then(if (sel) Modifier.focusRequester(selFocus) else Modifier),
                    onClick = { if (t == UiTheme.ES) state.open(Screen.EsThemes) else state.changeTheme(t) },
                ) { focused ->
                    Column(
                        Modifier.fillMaxSize().background(if (sel) ArcadiaColors.Accent.copy(alpha = 0.45f) else Color(0x22FFFFFF))
                            .border(if (sel) 2.dp else 0.dp, if (sel) Gold else Color.Transparent, RoundedCornerShape(10.dp)).padding(12.dp),
                    ) {
                        ThemeThumb(t, Modifier.fillMaxWidth().height(44.dp))
                        Spacer(Modifier.height(6.dp))
                        Text((if (sel) "✓ " else "") + t.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(t.hint, color = Color(0xFFC8C8D4), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Miniatura simples de cada tema. */
@Composable
private fun ThemeThumb(t: UiTheme, modifier: Modifier) {
    val bar = Color(0xFF6E6E80); val acc = ArcadiaColors.Accent
    Box(modifier.background(Color(0xFF0C0C14), RoundedCornerShape(6.dp)).padding(4.dp)) {
        when (t) {
            UiTheme.ARCADIA -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.6f).fillMaxHeight().background(Color(0xFF3A5DA8)))
                Box(Modifier.weight(0.4f).fillMaxHeight().background(Color(0xFF5A2A6A)), contentAlignment = Alignment.Center) { Box(Modifier.size(30.dp, 12.dp).border(1.dp, Gold, RoundedCornerShape(4.dp))) }
            }
            UiTheme.LISTA -> Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(0.45f), verticalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { i -> Box(Modifier.fillMaxWidth(0.85f).height(4.dp).background(if (i == 2) acc else bar)) } }
                Box(Modifier.weight(0.55f).fillMaxHeight().background(Color(0xFF3A5DA8)))
            }
            UiTheme.GRADE -> Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(6) { Box(Modifier.size(16.dp, 16.dp).background(bar)) } } } }
            UiTheme.CARROSSEL -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                repeat(5) { i -> Box(Modifier.size(if (i == 2) 18.dp else 13.dp, if (i == 2) 30.dp else 22.dp).background(if (i == 2) Gold else bar)) }
            }
            UiTheme.ROLETA_CURVA -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.25f).fillMaxHeight().background(Color(0xFF7A3A2A)))
                Box(Modifier.weight(0.45f).fillMaxHeight().padding(3.dp).background(Color(0xFF3A5DA8), RoundedCornerShape(5.dp)))
                Column(Modifier.weight(0.3f), verticalArrangement = Arrangement.spacedBy(2.dp)) { repeat(5) { i -> Box(Modifier.padding(start = (kotlin.math.abs(i - 2) * 4).dp).fillMaxWidth().height(6.dp).background(if (i == 2) Color.White else bar, RoundedCornerShape(3.dp))) } }
            }
            UiTheme.FANART -> Box(Modifier.fillMaxSize().background(Color(0xFF2A4A3A))) {
                Column(Modifier.padding(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { Box(Modifier.size(30.dp, 5.dp).background(Gold)); Box(Modifier.size(40.dp, 3.dp).background(bar)); Box(Modifier.size(40.dp, 3.dp).background(bar)) }
                Box(Modifier.align(Alignment.TopEnd).size(32.dp, 22.dp).graphicsLayer { rotationZ = 4f }.background(Color(0xFF3A5DA8)))
                Row(Modifier.align(Alignment.BottomStart), horizontalArrangement = Arrangement.spacedBy(2.dp)) { repeat(7) { i -> Box(Modifier.size(9.dp, if (i == 1) 14.dp else 11.dp).background(if (i == 1) Gold else bar)) } }
            }
            UiTheme.ROLETA -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.65f).fillMaxHeight().background(Color(0xFF5A2A6A)))
                Column(Modifier.weight(0.35f), verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally) { repeat(5) { i -> Box(Modifier.fillMaxWidth(if (i == 2) 0.9f else 0.6f).height(5.dp).background(if (i == 2) Gold else bar)) } }
            }
            UiTheme.ES -> Box(Modifier.fillMaxSize().background(Color(0xFF1E3A5A)), contentAlignment = Alignment.Center) {
                Text("84 temas", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            UiTheme.STREAMING_PLUS -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().background(Color(0x33FFFFFF)))
                Box(Modifier.weight(1.4f).fillMaxHeight().background(Color(0xFF4A3A8A)))
            }
            UiTheme.FLIPERAMA -> Box(Modifier.fillMaxSize().background(Color(0xFF1C1430)).border(2.dp, Color(0xFFFF4FC8)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(44.dp, 33.dp).background(Color(0xFF3A6AD8)))
            }
            UiTheme.NEON84 -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1E0B3C), Color(0xFFB2346E), Color(0xFF0E0420)))), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 30.dp).border(2.dp, Color(0xFF00F0FF)))
            }
            UiTheme.GALERIA3D -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                repeat(5) { Box(Modifier.size(if (it == 2) 22.dp else 14.dp, if (it == 2) 30.dp else 20.dp).background(bar)) }
            }
            UiTheme.CINEMA -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(10.dp).background(Color(0xCC000000)))
                Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF3A6AD8)))
                Box(Modifier.fillMaxWidth().height(14.dp).background(Color(0xCC000000)))
            }
            UiTheme.STREAMING -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { Box(Modifier.size(22.dp, 14.dp).background(bar)) } } } }
        }
    }
}
