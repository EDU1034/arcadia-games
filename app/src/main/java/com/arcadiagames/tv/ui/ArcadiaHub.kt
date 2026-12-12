package com.arcadiagames.tv.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import com.arcadiagames.tv.data.HyperTheme
import com.arcadiagames.tv.data.Systems
import com.arcadiagames.tv.game.SaveStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/*
 * Arcadia Hub: HyperSpin + streaming.
 *  - O tema do HyperSpin (inteiro, animado, com vídeo) ocupa a tela à direita.
 *  - Roleta de logos à direita, com a cápsula do item escolhido (fio dourado e brilho na cor do jogo).
 *  - Painel à esquerda com nome, ficha e sinopse (estilo streaming).
 *  - Fileiras "Continuar jogando" e de recomendações embaixo.
 * Controles: ↑↓ gira a roleta · ← vai para o painel e as fileiras · → volta para a roleta ·
 *            A joga (continua do save) · Y começa do zero · L1/R1 troca o sistema · L2/R2 pula de letra.
 */

private val Gold = Color(0xFFD6B46E)
/** Largura da coluna da roleta e do painel da esquerda. */
private val WheelW = 232.dp
private val PanelW = 316.dp
private val PanelColor = Color(0xFF08080C)

data class HubItem(val key: String, val logo: File?, val label: String)

// ---------------------------------------------------------------- jogos de um sistema

@Composable
fun HubGamesScreen(state: AppState, systemId: String) {
    val system = Systems.byId(systemId) ?: return
    val games = state.library.games(systemId)
    if (games.isEmpty()) {
        SystemScreen(state, systemId)
        return
    }
    val withGames = Systems.all.filter { state.library.games(it.id).isNotEmpty() }
    val sysPos = withGames.indexOfFirst { it.id == systemId }

    var index by remember(systemId) { mutableIntStateOf(state.hsGameIndex[systemId]?.coerceIn(0, games.lastIndex) ?: 0) }
    val wheelGame = games[index]
    // Jogo mostrado no painel/tema: o da roleta, ou o da fileira em foco.
    var preview by remember(systemId) { mutableStateOf<Game?>(null) }
    val shown = preview ?: wheelGame

    val recents = state.recentGames
    val (recTitle, recs) = remember(wheelGame.id, recents.size) { state.recommendations(wheelGame) }

    fun letterJump(dir: Int): Int {
        val letter = games[index].title.firstOrNull()?.uppercaseChar()
        return if (dir > 0) {
            games.indexOfFirst { g -> g.title.firstOrNull()?.uppercaseChar()?.let { letter != null && it > letter } == true }
                .takeIf { it >= 0 } ?: 0
        } else {
            val prev = games.take(index).lastOrNull { it.title.firstOrNull()?.uppercaseChar() != letter }?.title?.firstOrNull()?.uppercaseChar()
            if (prev == null) games.lastIndex else games.indexOfFirst { it.title.firstOrNull()?.uppercaseChar() == prev }
        }
    }

    HubLayout(
        shown = shown,
        systemLogo = state.library.systemLogos[system.id],
        systemName = system.name,
        items = games.map { HubItem(it.id, it.logo, it.title) },
        index = index,
        counter = "${index + 1} / ${games.size}",
        letter = wheelGame.title.firstOrNull()?.uppercaseChar()?.toString() ?: "",
        onIndex = { index = it; state.hsGameIndex[systemId] = it; preview = null },
        onPlay = { fresh -> state.play(preview ?: wheelGame, fresh) },
        onShoulder = { dir -> withGames.getOrNull(sysPos + dir)?.let { state.replace(Screen.System(it.id)) } },
        onLetter = { dir -> index = letterJump(dir); state.hsGameIndex[systemId] = index; preview = null },
        onMenu = { state.open(Screen.Settings) },
        rows = listOfNotNull(
            if (recents.isNotEmpty()) "Continuar jogando" to recents else null,
            if (recs.isNotEmpty()) recTitle to recs else null,
        ),
        onRowFocus = { preview = it },
        onRowsLeft = { preview = null },
        onRowPlay = { state.play(it) },
        onNeedCover = { state.requestCover(it) },
    )
}

// ---------------------------------------------------------------- menu de sistemas

@Composable
fun HubMenuScreen(state: AppState) {
    val lib = state.library
    val systems = Systems.all.filter { lib.games(it.id).isNotEmpty() }
    if (systems.isEmpty()) {
        HomeScreen(state)
        return
    }
    var index by remember { mutableIntStateOf(state.hsMenuIndex.coerceIn(0, systems.lastIndex)) }
    val system = systems[index]
    val games = lib.games(system.id)
    val sample = games.firstOrNull { it.theme != null && it.video != null } ?: games.firstOrNull { it.video != null } ?: games.first()
    val recents = state.recentGames
    val (recTitle, recs) = remember(recents.size, lib.all.size) { state.recommendations(null) }
    var preview by remember { mutableStateOf<Game?>(null) }

    HubLayout(
        shown = preview ?: sample,
        themeOverride = if (preview == null) lib.systemThemes[system.id] else null,
        titleOverride = if (preview == null) system.name else null,
        metaOverride = if (preview == null) listOfNotNull(system.manufacturer, system.year.takeIf { it > 0 }?.toString(), "${games.size} jogos", games.first().launcher?.let { "abre no ${it.appName}" }).joinToString(" · ") else null,
        descOverride = if (preview == null) "Aperte A para ver os ${games.size} jogos de ${system.name}. " +
            "Use ↑↓ para escolher outro sistema." else null,
        systemLogo = null,
        systemName = null,
        items = systems.map { HubItem(it.id, lib.systemLogos[it.id], it.name) },
        index = index,
        counter = "${index + 1} / ${systems.size}",
        letter = "",
        onIndex = { index = it; state.hsMenuIndex = it; preview = null },
        onPlay = { _ -> preview?.let { state.play(it) } ?: state.open(Screen.System(system.id)) },
        onShoulder = null,
        onLetter = null,
        onMenu = { state.open(Screen.Settings) },
        rows = listOfNotNull(
            if (recents.isNotEmpty()) "Continuar jogando" to recents else null,
            if (recs.isNotEmpty()) recTitle to recs else null,
        ),
        onRowFocus = { preview = it },
        onRowsLeft = { preview = null },
        onRowPlay = { state.play(it) },
        playLabel = if (preview == null) "Abrir" else "Jogar",
        onNeedCover = { state.requestCover(it) },
    )
}

// ---------------------------------------------------------------- estrutura

@Composable
private fun HubLayout(
    shown: Game,
    systemLogo: File?,
    systemName: String?,
    items: List<HubItem>,
    index: Int,
    counter: String,
    letter: String,
    onIndex: (Int) -> Unit,
    onPlay: (fresh: Boolean) -> Unit,
    onShoulder: ((Int) -> Unit)?,
    onLetter: ((Int) -> Unit)?,
    onMenu: () -> Unit,
    rows: List<Pair<String, List<Game>>>,
    onRowFocus: (Game) -> Unit,
    onRowsLeft: () -> Unit,
    onRowPlay: (Game) -> Unit,
    themeOverride: File? = null,
    titleOverride: String? = null,
    metaOverride: String? = null,
    descOverride: String? = null,
    playLabel: String = "Jogar",
    onNeedCover: (Game) -> Unit = {},
) {
    val wheelFocus = remember { FocusRequester() }
    var wheelFocused by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { wheelFocus.requestFocus() }
    }
    val accent by animateColorAsState(rememberDominantColor(shown.cover), tween(500), label = "accent")
    val hasSave = remember(shown.id) { SaveStore(shown.system, shown.file).hasState() }

    fun move(d: Int) {
        if (items.isEmpty()) return
        onIndex(((index + d) % items.size + items.size) % items.size)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val stageW = maxHeight * (HyperTheme.WIDTH / HyperTheme.HEIGHT)

        // Luz ambiente na cor do jogo
        Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.18f)))

        // 1) Tema do HyperSpin, inteiro, encostado à direita
        Box(Modifier.align(Alignment.TopEnd).width(stageW).fillMaxHeight()) {
            ThemeStage(
                themeFile = themeOverride ?: shown.theme,
                game = shown,
                fallbackTitle = titleOverride ?: shown.title,
                animKey = (themeOverride?.path ?: "") + shown.id,
                showVideo = false,
            )
        }

        // 2) Painel da esquerda que se funde com o tema
        Row(Modifier.fillMaxHeight()) {
            Box(Modifier.width(PanelW).fillMaxHeight().background(PanelColor.copy(alpha = 0.97f)))
            Box(
                Modifier.width(60.dp).fillMaxHeight().background(
                    Brush.horizontalGradient(listOf(PanelColor.copy(alpha = 0.97f), Color.Transparent)),
                ),
            )
        }
        // 3) Degradê embaixo para as fileiras
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(190.dp).background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0xF5060609))),
            ),
        )
        // 4) Coluna escura da roleta
        Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
            Box(Modifier.width(120.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xAA040408)))))
            Box(Modifier.width(WheelW).fillMaxHeight().background(Color(0xAA040408)))
        }

        // 4b) Vídeo do jogo com som, numa moldura própria entre o painel e a roleta (não fica embaixo da roleta)
        val rowsH = 150.dp
        val vx = PanelW + 6.dp
        val vTop = 18.dp
        val vMaxW = maxWidth - WheelW - vx - 8.dp
        val vMaxH = maxHeight - rowsH - vTop - 6.dp
        // Ocupa a largura toda e desce até a fileira (o vídeo dá um zoom leve para preencher sem distorcer).
        val vw = minOf(vMaxW, vMaxH * (4f / 3f))
        val vh = minOf(vMaxH, vw * 0.9f)
        if (vw > 120.dp && (shown.video != null || shown.cover != null)) {
            Box(
                Modifier.offset(x = vx + (vMaxW - vw) / 2, y = vTop).size(vw, vh)
                    .shadow(24.dp, RoundedCornerShape(16.dp), ambientColor = accent, spotColor = accent)
                    .background(Color.Black, RoundedCornerShape(16.dp))
                    .border(2.dp, Gold.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp)),
            ) {
                val video = shown.video
                // Na roleta, ou numa recomendação que tem tema próprio: o vídeo toca aqui na moldura grande.
                if (video != null && (wheelFocused || hasOwnTheme(shown))) {
                    VideoPreview(video, Modifier.fillMaxSize(), sound = true)
                } else {
                    AsyncImage(shown.cover, shown.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
        }

        // 5) Painel de informações (altura fixa acima das fileiras: nada fica por cima de nada)
        Column(Modifier.padding(start = 30.dp, top = 22.dp).width(PanelW - 44.dp).height(maxHeight - rowsH - 30.dp)) {
            ArcadiaLogo(height = 34.dp)
            Spacer(Modifier.height(10.dp))
            if (systemLogo != null) {
                AsyncImage(systemLogo, systemName, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, modifier = Modifier.height(28.dp).width(150.dp))
            } else if (systemName != null) {
                Text(systemName.uppercase(), color = Gold, fontSize = 12.sp, letterSpacing = 2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(12.dp))
            Text(if (wheelFocused) "EM DESTAQUE" else "SUGESTÃO", color = ArcadiaColors.AccentLight, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                titleOverride ?: shown.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 28.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                metaOverride ?: listOfNotNull(shown.year, shown.genre, shown.developer, shown.players?.let { "$it jog." }).joinToString(" · "),
                color = Color(0xFFCDCDD7), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                cleanSynopsis(descOverride ?: shown.description)
                    ?: "Sinopse ainda não baixada. Ela é buscada sozinha em segundo plano; em Configurações, \"Buscar o que falta\" força a busca.",
                color = Color(0xFFDCDCE4), fontSize = 13.sp, lineHeight = 19.sp, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(0.dp)),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("▶  $playLabel", primary = true) { onPlay(false) }
                if (hasSave && titleOverride == null) ActionButton("↺ Do início") { onPlay(true) }
            }
        }

        // 6) Fileiras estilo streaming
        Column(
            Modifier.align(Alignment.BottomStart).padding(bottom = 12.dp).width(maxWidth - WheelW)
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && (e.key == Key.Back || e.key == Key.ButtonB)) {
                        onRowsLeft(); runCatching { wheelFocus.requestFocus() }; true
                    } else false
                },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (rows.isNotEmpty()) {
                val title = rows.joinToString("  ·  ") { it.first }
                val games = rows.flatMap { it.second }.distinctBy { it.id }
                Column {
                    Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 36.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 36.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(games, key = { _, g -> g.id }) { _, g ->
                            RowCard(g, onFocused = { onRowFocus(g) }, onClick = { onRowPlay(g) }, onNeedCover = onNeedCover)
                        }
                    }
                }
            }
        }

        // 7) Roleta
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(WheelW)
                .fillMaxHeight()
                .focusRequester(wheelFocus)
                .onFocusChanged { wheelFocused = it.isFocused || it.hasFocus; if (it.isFocused) onRowsLeft() }
                .focusable()
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { move(1); true }
                        Key.DirectionUp -> { move(-1); true }
                        Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { onPlay(false); true }
                        Key.ButtonY -> { onPlay(true); true }
                        Key.ButtonL1 -> { onShoulder?.invoke(-1); true }
                        Key.ButtonR1 -> { onShoulder?.invoke(1); true }
                        Key.ButtonL2 -> { onLetter?.invoke(-1) ?: move(-10); true }
                        Key.ButtonR2 -> { onLetter?.invoke(1) ?: move(10); true }
                        Key.Menu, Key.ButtonStart -> { onMenu(); true }
                        else -> false
                    }
                },
        ) {
            HubWheel(items, index, accent, counter, letter, highlighted = wheelFocused)
        }

        // 8) Comandos
        Text(
            if (wheelFocused) "↑↓ girar   ← fileiras   A jogar   L1/R1 sistema   L2/R2 letra" else "←→ escolher   A jogar   B voltar à roleta",
            color = Color(0xFFC8C8D2), fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun RowCard(game: Game, onFocused: () -> Unit, onClick: () -> Unit, onNeedCover: (Game) -> Unit = {}) {
    val hasSave = remember(game.id) { SaveStore(game.system, game.file).hasState() }
    // Sem capa ainda: pede para buscar agora (a fileira sempre mostra a capa do jogo).
    LaunchedEffect(game.id, game.cover) { if (game.cover == null) onNeedCover(game) }
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.width(128.dp)) {
        FocusBox(
            Modifier.width(128.dp).height(96.dp).onFocusChanged { focused = it.isFocused || it.hasFocus },
            onFocused = onFocused, onClick = onClick,
        ) {
            val video = game.video
            // Selecionado e sem tema próprio: toca o vídeo no card (com tema, o vídeo aparece na moldura grande).
            if (focused && video != null && !hasOwnTheme(game)) VideoPreview(video, Modifier.fillMaxSize(), sound = true)
            else if (game.cover != null) Box(Modifier.fillMaxSize().background(Color(0xFF101018))) {
                AsyncImage(game.cover, game.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
            else GameArt(game, Modifier.fillMaxSize())
        }
        if (hasSave) {
            Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(3.dp).background(Color(0x55FFFFFF))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(0.6f).background(Color(0xFFE5484D)))
            }
        }
    }
}

/** Tema feito para o jogo (não o tema padrão do sistema). */
private fun hasOwnTheme(game: Game): Boolean =
    game.theme != null && !game.theme.nameWithoutExtension.equals("default", ignoreCase = true)

/** Sinopse num parágrafo corrido: tira quebras de linha e espaços sobrando que embolam o texto. */
private fun cleanSynopsis(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return raw.replace("\r", "")
        .replace(Regex("<[^>]+>"), " ")
        .replace(Regex("\\s*\\n\\s*\\n\\s*"), "\n")
        .lines().joinToString("\n") { it.replace(Regex("\\s+"), " ").trim() }
        .replace(Regex("(?<=[^.!?:])\n"), " ")
        .trim()
        .takeIf { it.isNotEmpty() }
}

// ---------------------------------------------------------------- roleta nova

@Composable
private fun HubWheel(items: List<HubItem>, index: Int, accent: Color, counter: String, letter: String, highlighted: Boolean) {
    var last by remember { mutableIntStateOf(index) }
    val spin = remember { Animatable(0f) }
    LaunchedEffect(index) {
        val diff = (index - last).coerceIn(-1, 1)
        last = index
        if (diff != 0) {
            spin.snapTo(diff.toFloat())
            spin.animateTo(0f, tween(170, easing = FastOutSlowInEasing))
        }
    }
    val n = items.size
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cy = maxHeight * 0.42f
        val capsuleW = 214.dp
        val capsuleH = 92.dp
        // Itens vizinhos (desenhados primeiro, por trás da cápsula)
        for (off in -5..5) {
            if (off == 0 || n == 0) continue
            val o = off + spin.value
            if (abs(o) > 4.8f) continue
            val item = items[((index + off) % n + n) % n]
            val extra = if (o > 0) 44.dp else (-22).dp
            val y = cy + 62.dp * o + extra
            val w = 120.dp
            val h = 40.dp
            val x = (WheelW - w) / 2 + (o * o * 4f).dp
            Box(
                Modifier.offset(x = x, y = y - h / 2).size(w, h)
                    .graphicsLayer { alpha = (0.8f - abs(o) * 0.16f).coerceAtLeast(0.18f) },
                contentAlignment = Alignment.Center,
            ) { WheelLabel(item, small = true) }
        }
        // Cápsula do item escolhido
        if (n > 0) {
            val item = items[index]
            Box(
                Modifier.offset(x = WheelW - 14.dp - capsuleW, y = cy - capsuleH / 2).size(capsuleW, capsuleH)
                    .graphicsLayer { translationY = spin.value * 18f }
                    .shadow(28.dp, RoundedCornerShape(22.dp), ambientColor = accent, spotColor = accent)
                    .background(Color(0xD90A0A10), RoundedCornerShape(22.dp))
                    .border(2.dp, if (highlighted) Gold else Gold.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) { WheelLabel(item, small = false) }
            // contador e letra
            Row(
                Modifier.offset(x = WheelW - 14.dp - capsuleW, y = cy + capsuleH / 2 + 10.dp).width(capsuleW),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    counter, color = Color(0xFFE1E1E8), fontSize = 12.sp,
                    modifier = Modifier.background(Color(0x1FFFFFFF), RoundedCornerShape(13.dp)).padding(horizontal = 12.dp, vertical = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                if (letter.isNotEmpty()) {
                    Box(Modifier.size(30.dp).background(Gold, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Text(letter, color = Color(0xFF141006), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        // trilho de posição
        if (n > 1) {
            val trackTop = 60.dp
            val trackH = maxHeight - 260.dp
            Box(Modifier.offset(x = WheelW - 7.dp, y = trackTop).width(3.dp).height(trackH).background(Color(0x33FFFFFF), RoundedCornerShape(2.dp)))
            Box(
                Modifier.offset(x = WheelW - 8.dp, y = trackTop + (trackH - 32.dp) * (index.toFloat() / (n - 1)))
                    .width(5.dp).height(32.dp).background(Gold, RoundedCornerShape(3.dp)),
            )
        }
    }
}

@Composable
private fun WheelLabel(item: HubItem, small: Boolean) {
    if (item.logo != null) {
        AsyncImage(item.logo, item.label, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    } else {
        Text(
            item.label, color = Color.White, fontSize = if (small) 15.sp else 22.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = if (small) 17.sp else 25.sp,
        )
    }
}

// ---------------------------------------------------------------- cor do jogo

/** Cor marcante da capa (a mais viva), usada na luz ambiente e no brilho da roleta. */
@Composable
fun rememberDominantColor(file: File?): Color {
    val color by produceState(initialValue = ArcadiaColors.Accent, file) {
        value = file?.let { f ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 16 }
                    val bmp = BitmapFactory.decodeFile(f.absolutePath, opts) ?: return@runCatching null
                    var best = 0
                    var bestScore = -1f
                    val hsv = FloatArray(3)
                    val stepX = (bmp.width / 24).coerceAtLeast(1)
                    val stepY = (bmp.height / 24).coerceAtLeast(1)
                    var y = 0
                    while (y < bmp.height) {
                        var x = 0
                        while (x < bmp.width) {
                            val p = bmp.getPixel(x, y)
                            android.graphics.Color.colorToHSV(p, hsv)
                            val score = hsv[1] * hsv[2]
                            if (score > bestScore) { bestScore = score; best = p }
                            x += stepX
                        }
                        y += stepY
                    }
                    bmp.recycle()
                    Color(best)
                }.getOrNull()
            }
        } ?: ArcadiaColors.Accent
    }
    return color
}
