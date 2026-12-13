package com.arcadiagames.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.arcadiagames.tv.data.ArcadiaPaths
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.game.SaveStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private val Gold = Color(0xFFD6B46E)

// =====================================================================================
//  Efeito glass (vidro fosco): painel translúcido com brilho em cima, borda clara e sombra.
// =====================================================================================

fun Modifier.glass(
    shape: Shape = RoundedCornerShape(22.dp),
    tint: Color = Color.White,
    strength: Float = 0.14f,
    border: Color = Color.White.copy(alpha = 0.20f),
): Modifier = this
    .shadow(18.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
    .clip(shape)
    // vidro escuro: preto translúcido, com um leve brilho em cima e um toque da cor do tema
    .background(Brush.verticalGradient(listOf(Color(0xB30A0A12), Color(0x8C05050A))))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), endY = 160f))
    .background(tint.copy(alpha = if (tint == Color.White) 0f else strength * 0.6f))
    .border(1.dp, if (border == Color.White.copy(alpha = 0.20f)) border else border.copy(alpha = 0.85f), shape)

/** Barra de botões em vidro, no canto de baixo. */
@Composable
fun GlassHints(vararg keysAndLabels: String, modifier: Modifier = Modifier) {
    Row(
        modifier.glass(RoundedCornerShape(18.dp), strength = 0.10f).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        keysAndLabels.toList().chunked(2).forEach { (k, label) ->
            Box(Modifier.background(Color.White, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                Text(k, color = Color(0xFF14141E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text(label, color = Color(0xFFE6E6F0), fontSize = 12.sp, modifier = Modifier.padding(end = 10.dp))
        }
    }
}

/** Logo do jogo (wheel do HyperSpin) ou o nome, se não tiver. */
@Composable
fun GameLogo(g: Game, modifier: Modifier, align: Alignment = Alignment.Center, fontSize: Int = 28) {
    Box(modifier, contentAlignment = align) {
        if (g.logo != null) AsyncImage(g.logo, g.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(), alignment = align)
        else Text(g.title, color = Color.White, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center)
    }
}

/** Fundo desfocado feito com a capa em tamanho bem pequeno e ampliada (funciona em qualquer Android). */
@Composable
fun SoftBackdrop(g: Game, dim: Float = 0.55f) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0A12))) {
        val src = g.cover
        if (src != null) AsyncImage(
            ImageRequest.Builder(context).data(src).size(48, 36).build(), null,
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.15f; scaleY = 1.15f },
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

/** O tema do HyperSpin do jogo (4:3, com o vídeo dentro). */
@Composable
fun HsStage(g: Game, modifier: Modifier) {
    Box(modifier.aspectRatio(4f / 3f).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
        ThemeStage(themeFile = g.theme, game = g, fallbackTitle = g.title, animKey = g.id)
    }
}

private fun metaLine(g: Game): String =
    listOfNotNull(g.year, g.genre, g.developer, g.players?.let { "$it jog." }).joinToString("  ·  ")

private fun cleanDesc(g: Game): String = g.description?.replace(Regex("\\s+"), " ")?.trim() ?: "Sinopse ainda não baixada."

/** Estado comum: lista de jogos, posição e teclas de sempre (L1/R1 console, L2/R2 letra, Y favorito). */
private class Pick(val games: List<Game>, val index: Int, val set: (Int) -> Unit) { val g: Game get() = games[index] }

@Composable
private fun rememberPick(state: AppState, systemId: String, wrap: Boolean = true): Pick? {
    val games = remember(systemId, state.library, state.favorites, state.statsVersion) { state.gamesFor(systemId) }
    if (games.isEmpty()) { CenterMessage("Nenhum jogo aqui ainda", "Volte e escolha outro console."); return null }
    var index by remember(systemId) { mutableIntStateOf((state.hsGameIndex[systemId] ?: 0).coerceIn(0, games.lastIndex)) }
    val i = index.coerceIn(0, games.lastIndex)
    val g = games[i]
    LaunchedEffect(g.id) { if (g.cover == null) state.requestCover(g) }
    return Pick(games, i) { n ->
        index = if (wrap) ((n % games.size) + games.size) % games.size else n.coerceIn(0, games.lastIndex)
        state.hsGameIndex[systemId] = index
    }
}

private fun Modifier.gameKeys(
    state: AppState, systemId: String, p: Pick, focus: FocusRequester,
    prev: Key = Key.DirectionUp, next: Key = Key.DirectionDown, extra: (Key) -> Boolean = { false },
): Modifier = this.focusRequester(focus).focusable().onKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
    when (e.key) {
        next -> { p.set(p.index + 1); true }
        prev -> { p.set(p.index - 1); true }
        Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { state.play(p.g); true }
        else -> extra(e.key) || themeGameKeys(e.key, state, systemId, p.games, p.index) { p.set(it) }
    }
}

@Composable
private fun rememberFocus(key: Any): FocusRequester {
    val f = remember { FocusRequester() }
    LaunchedEffect(key) { delay(60); runCatching { f.requestFocus() } }
    return f
}

/** Posição animada da lista (desliza suave entre um jogo e outro). */
@Composable
private fun slide(index: Int): Float = animateFloatAsState(index.toFloat(), tween(260, easing = FastOutSlowInEasing), label = "slide").value

// =====================================================================================
//  1) FLIPERAMA — o tema do HyperSpin dentro de um gabinete, marquise acesa e roleta reta
// =====================================================================================

@Composable
fun FliperamaScreen(state: AppState, systemId: String) {
    val p = rememberPick(state, systemId) ?: return
    val g = p.g
    val focus = rememberFocus(systemId)
    val pos = slide(p.index)
    // marquise pisca ao trocar de jogo
    val flicker = remember { Animatable(1f) }
    LaunchedEffect(g.id) {
        flicker.snapTo(0.25f); flicker.animateTo(1f, tween(90)); flicker.animateTo(0.45f, tween(70)); flicker.animateTo(1f, tween(160))
    }
    val glowPulse by rememberInfiniteTransition(label = "neon").animateFloat(0.55f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "p")

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0E0A1C)).gameKeys(state, systemId, p, focus)) {
        val W = maxWidth; val H = maxHeight
        SoftBackdrop(g, dim = 0.72f)
        // gabinete
        val cabW = W * 0.62f
        Canvas(Modifier.offset(W * 0.04f, H * 0.08f).width(cabW).fillMaxHeight()) {
            val path = Path().apply {
                moveTo(size.width * 0.04f, 0f); lineTo(size.width * 0.96f, 0f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(path, Color(0xFF1C1430))
            drawPath(path, Color(0xFFFF4FC8).copy(alpha = glowPulse), style = Stroke(width = 5f))
        }
        Column(Modifier.offset(W * 0.04f, H * 0.08f).width(cabW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            // marquise com o logo do jogo
            Box(
                Modifier.padding(top = 14.dp).fillMaxWidth(0.86f).height(H * 0.15f)
                    .glass(RoundedCornerShape(16.dp), tint = Color(0xFFFFD36B), strength = 0.10f, border = Color(0xFFFFD36B))
                    .graphicsLayer { alpha = flicker.value },
                contentAlignment = Alignment.Center,
            ) { GameLogo(g, Modifier.fillMaxHeight(0.85f).fillMaxWidth(0.7f)) }
            Spacer(Modifier.height(12.dp))
            // tela do fliperama (tema do HyperSpin) com linhas de tubo
            Box(Modifier.background(Color.Black, RoundedCornerShape(14.dp)).padding(14.dp)) {
                Box(Modifier.height(H * 0.62f).aspectRatio(4f / 3f)) {
                    HsStage(g, Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize()) {
                        var y = 0f
                        while (y < size.height) { drawLine(Color.Black.copy(alpha = 0.16f), Offset(0f, y), Offset(size.width, y), 1.2f); y += 4f }
                    }
                    Box(Modifier.fillMaxSize().border(2.dp, Color(0xAA78DCFF), RoundedCornerShape(10.dp)))
                }
            }
        }
        // roleta reta em vidro, à direita
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).width(W * 0.29f).fillMaxHeight(0.86f).glass(RoundedCornerShape(28.dp), strength = 0.08f)) {
            val itemH = H * 0.13f
            for (off in -4..4) {
                val i = p.index + off
                if (i < 0 || i > p.games.lastIndex) continue
                val d = i - pos
                if (abs(d) > 4.2f) continue
                val sel = i == p.index
                val y = (H * 0.86f) / 2 + itemH * d - itemH / 2
                Box(
                    Modifier.offset(0.dp, y).fillMaxWidth().height(itemH).padding(horizontal = 14.dp, vertical = 6.dp)
                        .then(if (sel) Modifier.glass(RoundedCornerShape(18.dp), tint = Color(0xFFFF4FC8), strength = 0.16f, border = Color(0xFFFF7AD9)) else Modifier)
                        .graphicsLayer { alpha = if (sel) 1f else (1f - abs(d) * 0.18f).coerceAtLeast(0.25f) },
                    contentAlignment = Alignment.Center,
                ) { GameLogo(p.games[i], Modifier.fillMaxHeight(0.82f).fillMaxWidth(0.86f), fontSize = 18) }
            }
        }
        GlassHints("A", "Jogar", "▲▼", "Jogos", "L1/R1", "Console", "Y", "Favorito", modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
    }
}

// =====================================================================================
//  2) NEON 84 — céu roxo, sol listrado, chão quadriculado que anda, tela neon e logos no chão
// =====================================================================================

@Composable
fun Neon84Screen(state: AppState, systemId: String) {
    val p = rememberPick(state, systemId) ?: return
    val g = p.g
    val focus = rememberFocus(systemId)
    val pos = slide(p.index)
    val run by rememberInfiniteTransition(label = "grid").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "g")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0.6f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "p")

    BoxWithConstraints(Modifier.fillMaxSize().gameKeys(state, systemId, p, focus, prev = Key.DirectionLeft, next = Key.DirectionRight)) {
        val W = maxWidth; val H = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val hz = size.height * 0.56f
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1E0B3C), Color(0xFF6A1E6E), Color(0xFFB2346E)), endY = hz), size = Size(size.width, hz))
            // sol listrado
            val r = size.height * 0.24f; val c = Offset(size.width / 2, hz - r * 0.35f)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFFF4F8B)), startY = c.y - r, endY = c.y + r), r, c)
            for (k in 0..6) { val yy = c.y + r * (0.05f + k * 0.13f); drawRect(Color(0xFF6A1E6E), Offset(c.x - r, yy), Size(r * 2, 3f + k * 2.2f)) }
            // chão
            drawRect(Color(0xFF0E0420), Offset(0f, hz), Size(size.width, size.height - hz))
            val pink = Color(0xFFFF3CDC)
            for (i in -24..24) drawLine(pink.copy(alpha = 0.7f), Offset(size.width / 2 + i * size.width * 0.02f, hz), Offset(size.width / 2 + i * size.width * 0.14f, size.height), 2f)
            for (k in 0..16) {
                val t = ((k + run) / 16f)
                val y = hz + (size.height - hz) * t * t
                drawLine(pink.copy(alpha = 0.25f + 0.6f * t), Offset(0f, y), Offset(size.width, y), 2f)
            }
        }
        // tela neon com o tema do HyperSpin
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = H * 0.06f).height(H * 0.52f).aspectRatio(4f / 3f)
                .border(5.dp, Color(0xFF00F0FF).copy(alpha = pulse), RoundedCornerShape(16.dp)).padding(7.dp),
        ) { HsStage(g, Modifier.fillMaxSize()) }
        // ficha em vidro, à esquerda
        Column(
            Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = H * 0.07f).width(W * 0.24f)
                .glass(RoundedCornerShape(22.dp), tint = Color(0xFFFF9CF0), strength = 0.08f).padding(16.dp),
        ) {
            Text(g.system.name.uppercase(), color = Color(0xFFFFE27A), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(metaLine(g), color = Color(0xFFFFB0F0), fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
            Text(cleanDesc(g), color = Color(0xFFF0E6FF), fontSize = 12.sp, lineHeight = 17.sp, maxLines = 9, overflow = TextOverflow.Ellipsis)
        }
        // logos dos jogos no chão (desliza para os lados)
        val slot = W * 0.21f
        for (off in -3..3) {
            val i = p.index + off
            if (i < 0 || i > p.games.lastIndex) continue
            val d = i - pos
            val sel = i == p.index
            val w = if (sel) W * 0.22f else W * 0.15f
            Box(
                Modifier.offset(W / 2 + slot * d - w / 2, H * (if (sel) 0.70f else 0.73f)).width(w).height(H * (if (sel) 0.15f else 0.10f))
                    .graphicsLayer { alpha = if (sel) 1f else 0.55f },
            ) { GameLogo(p.games[i], Modifier.fillMaxSize(), fontSize = 18) }
        }
        GlassHints("A", "Jogar", "◀ ▶", "Jogos", "L1/R1", "Console", "Y", "Favorito", modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
    }
}

// =====================================================================================
//  3) GALERIA 3D — capas em 3D com reflexo, ficha em vidro e o tema numa "TV"
// =====================================================================================

@Composable
fun Galeria3DScreen(state: AppState, systemId: String) {
    val p = rememberPick(state, systemId) ?: return
    val g = p.g
    val focus = rememberFocus(systemId)
    val pos = slide(p.index)
    BoxWithConstraints(Modifier.fillMaxSize().gameKeys(state, systemId, p, focus, prev = Key.DirectionLeft, next = Key.DirectionRight)) {
        val W = maxWidth; val H = maxHeight
        SoftBackdrop(g, dim = 0.45f)
        Column(Modifier.padding(start = 26.dp, top = 22.dp).width(W * 0.5f).glass(RoundedCornerShape(26.dp)).padding(20.dp)) {
            GameLogo(g, Modifier.height(H * 0.16f).fillMaxWidth(0.75f), align = Alignment.CenterStart)
            Text(metaLine(g), color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            Text(cleanDesc(g), color = Color(0xFFF0F0F6), fontSize = 14.sp, lineHeight = 20.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = 26.dp).height(H * 0.46f).shadow(20.dp, RoundedCornerShape(14.dp))) {
            HsStage(g, Modifier.fillMaxHeight().border(2.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(10.dp)))
        }
        // capas em 3D
        val cardH = H * 0.30f; val cardW = cardH * 0.75f
        val gap = W * 0.13f
        val order = (-5..5).mapNotNull { off -> (p.index + off).takeIf { it in p.games.indices } }.sortedByDescending { abs(it - pos) }
        for (i in order) {
            val d = i - pos
            val sel = i == p.index
            val dx = if (abs(d) < 0.5f) gap * (d * 2f) else gap * (d + (if (d > 0) 0.6f else -0.6f))
            val scale = if (sel) 1.25f else 1f
            val x = W / 2 + dx - cardW / 2; val y = H * 0.52f
            Box(Modifier.offset(x, y).width(cardW).height(cardH * 1.35f)
                .graphicsLayer {
                    rotationY = (-d * 45f).coerceIn(-50f, 50f); cameraDistance = 14f * density
                    scaleX = scale; scaleY = scale
                }) {
                Column {
                    val c = p.games[i].cover
                    Box(Modifier.width(cardW).height(cardH).clip(RoundedCornerShape(6.dp)).background(Color(0xFF22222E)), contentAlignment = Alignment.Center) {
                        if (c != null) AsyncImage(c, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        else Text(p.games[i].title, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                    if (c != null) AsyncImage(c, null, contentScale = ContentScale.Fit,
                        modifier = Modifier.padding(top = 4.dp).width(cardW).height(cardH * 0.3f).graphicsLayer { scaleY = -1f; alpha = 0.16f },
                        alignment = Alignment.BottomCenter)
                }
            }
        }
        GlassHints("A", "Jogar", "◀ ▶", "Capas", "L1/R1", "Console", "Y", "Favorito", modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
    }
}

// =====================================================================================
//  4) CINEMA — tema do HyperSpin grande com zoom lento e faixas de vidro que entram deslizando
// =====================================================================================

@Composable
fun CinemaScreen(state: AppState, systemId: String) {
    val p = rememberPick(state, systemId) ?: return
    val g = p.g
    val focus = rememberFocus(systemId)
    val zoom by rememberInfiniteTransition(label = "kb").animateFloat(1f, 1.06f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "z")
    val bars = remember { Animatable(1f) }
    LaunchedEffect(g.id) { bars.snapTo(1f); bars.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
    BoxWithConstraints(Modifier.fillMaxSize().gameKeys(state, systemId, p, focus, prev = Key.DirectionLeft, next = Key.DirectionRight)) {
        val W = maxWidth; val H = maxHeight
        SoftBackdrop(g, dim = 0.5f)
        Box(Modifier.align(Alignment.Center).fillMaxHeight().graphicsLayer { scaleX = zoom; scaleY = zoom }) {
            HsStage(g, Modifier.fillMaxHeight())
        }
        // faixa de cima
        Row(
            Modifier.fillMaxWidth().height(H * 0.13f).graphicsLayer { translationY = -bars.value * size.height }
                .glass(RoundedCornerShape(0.dp), tint = Color(0xFF0A0A14), strength = 0.45f).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameLogo(g, Modifier.fillMaxHeight(0.8f).width(W * 0.2f), align = Alignment.CenterStart)
            Spacer(Modifier.width(20.dp))
            Text("${g.system.name.uppercase()}  ·  ${metaLine(g)}", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        // faixa de baixo
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(H * 0.24f).graphicsLayer { translationY = bars.value * size.height }
                .glass(RoundedCornerShape(0.dp), tint = Color(0xFF0A0A14), strength = 0.45f).padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Text(cleanDesc(g), color = Color(0xFFF0F0F6), fontSize = 15.sp, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(W * 0.58f))
            Row(Modifier.align(Alignment.TopEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (off in -1..2) {
                    val i = p.index + off
                    if (i !in p.games.indices) continue
                    Box(
                        Modifier.width(W * 0.085f).height(H * 0.08f)
                            .then(if (off == 0) Modifier.border(2.dp, Gold, RoundedCornerShape(10.dp)) else Modifier)
                            .padding(4.dp).graphicsLayer { alpha = if (off == 0) 1f else 0.5f },
                    ) { GameLogo(p.games[i], Modifier.fillMaxSize(), fontSize = 11) }
                }
            }
            GlassHints("A", "Jogar", "◀ ▶", "Jogos", "L1/R1", "Console", "Y", "Favorito", modifier = Modifier.align(Alignment.BottomStart))
        }
    }
}

// =====================================================================================
//  5) STREAMING DETALHADO — muitos dados do jogo, abas, saves com foto e parecidos
// =====================================================================================

/** Dados extras do jogo (nota, editora, data, região, arquivo, saves) lidos fora da tela principal. */
class GameExtras(
    val rating: Float?, val publisher: String?, val release: String?, val region: String?,
    val fileSize: String?, val slots: List<SlotInfo>,
)
class SlotInfo(val n: Int, val time: Long, val picture: File?)

private val regionNames = mapOf("USA" to "EUA", "Europe" to "Europa", "Japan" to "Japão", "Brazil" to "Brasil", "World" to "Mundo")

private fun loadExtras(g: Game): GameExtras {
    val info = File(ArcadiaPaths.media(g.system), "info/${g.file.nameWithoutExtension}.json")
    val j = if (info.exists()) runCatching { JSONObject(info.readText()) }.getOrNull() else null
    val region = Regex("\\(([^)]*)\\)").findAll(g.file.name).map { it.groupValues[1] }
        .firstOrNull { r -> regionNames.keys.any { r.contains(it) } }
        ?.split(',')?.joinToString(", ") { regionNames[it.trim()] ?: it.trim() }
    val bytes = g.file.length()
    val size = when { bytes <= 0 -> null; bytes < 1_000_000 -> "${bytes / 1024} KB"; else -> "%.1f MB".format(bytes / 1_048_576f) }
    val store = runCatching { SaveStore(g.system, g.file) }.getOrNull()
    val slots = (1..4).mapNotNull { n ->
        if (store?.hasSlot(n) == true) SlotInfo(n, store.slotTime(n), store.slotPicture(n).takeIf { it.exists() }) else null
    }
    return GameExtras(
        j?.optString("rating")?.toFloatOrNull(), j?.optString("publisher")?.ifBlank { null }, j?.optString("release")?.ifBlank { null },
        region, size, slots,
    )
}

private fun ago(t: Long): String {
    val d = (System.currentTimeMillis() - t) / 86_400_000L
    return when { d <= 0 -> "hoje"; d == 1L -> "ontem"; d < 7 -> "$d dias"; d < 30 -> "${d / 7} sem"; else -> "${d / 30} mês" }
}

@Composable
private fun Chip(text: String, accent: Boolean = false) {
    Box(Modifier.glass(RoundedCornerShape(50), tint = if (accent) Color(0xFF8C7DFF) else Color.White, strength = if (accent) 0.32f else 0.10f)
        .padding(horizontal = 12.dp, vertical = 4.dp)) { Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun Stars(r: Float) {
    val full = (r.coerceIn(0f, 5f)).roundToInt()
    Row { repeat(5) { Text("★", color = if (it < full) Gold else Color(0xFF5A5A6E), fontSize = 18.sp) } }
}

@Composable
fun StreamingDetalhadoScreen(state: AppState, systemId: String) {
    val p = rememberPick(state, systemId, wrap = false) ?: return
    val g = p.g
    val focus = rememberFocus(systemId)
    var tab by remember { mutableIntStateOf(0) }           // 0 visão geral, 1 detalhes, 2 saves, 3 parecidos
    var slotSel by remember(g.id) { mutableIntStateOf(0) }
    var simSel by remember(g.id) { mutableIntStateOf(0) }
    val extras by produceState<GameExtras?>(null, g.id, state.statsVersion) { value = withContext(Dispatchers.IO) { runCatching { loadExtras(g) }.getOrNull() } }
    val similar = remember(g.id, p.games) {
        p.games.filter { it.id != g.id && ((g.genre != null && it.genre == g.genre) || (g.developer != null && it.developer == g.developer)) }.take(20)
    }
    val tabs = listOf("Visão geral", "Detalhes", "Saves", "Parecidos")

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0xFF09090F)).focusRequester(focus).focusable().onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            val slots = extras?.slots.orEmpty()
            when (e.key) {
                Key.DirectionUp -> { tab = (tab + tabs.size - 1) % tabs.size; true }
                Key.DirectionDown -> { tab = (tab + 1) % tabs.size; true }
                Key.DirectionLeft -> { when (tab) { 2 -> slotSel = (slotSel - 1).coerceAtLeast(0); 3 -> simSel = (simSel - 1).coerceAtLeast(0); else -> p.set(p.index - 1) }; true }
                Key.DirectionRight -> { when (tab) { 2 -> slotSel = (slotSel + 1).coerceAtMost((slots.size - 1).coerceAtLeast(0)); 3 -> simSel = (simSel + 1).coerceAtMost((similar.size - 1).coerceAtLeast(0)); else -> p.set(p.index + 1) }; true }
                Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> {
                    when (tab) {
                        2 -> slots.getOrNull(slotSel)?.let { state.play(g, slot = it.n) } ?: state.play(g)
                        3 -> similar.getOrNull(simSel)?.let { s -> p.set(p.games.indexOf(s)); tab = 0 }
                        else -> state.play(g)
                    }; true
                }
                Key.ButtonX -> { tab = 1; true }
                else -> themeGameKeys(e.key, state, systemId, p.games, p.index) { p.set(it) }
            }
        },
    ) {
        val W = maxWidth; val H = maxHeight
        // tema do HyperSpin à direita, misturando com o fundo
        Box(Modifier.align(Alignment.TopEnd).height(H * 0.72f).aspectRatio(4f / 3f)) {
            HsStage(g, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF09090F), Color(0x0009090F)), endX = 600f)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x0009090F), Color(0xFF09090F)), startY = 350f)))
        }
        Column(Modifier.padding(start = 24.dp, top = 18.dp).width(W * 0.47f)) {
            // ficha em vidro
            Column(Modifier.glass(RoundedCornerShape(24.dp), strength = 0.08f).padding(16.dp)) {
                GameLogo(g, Modifier.height(H * 0.15f).fillMaxWidth(0.7f), align = Alignment.CenterStart)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    g.year?.let { Chip(it, accent = true) }; g.genre?.let { Chip(it) }; g.players?.let { Chip("$it jog.") }
                    extras?.region?.let { Chip(it) }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    extras?.rating?.let { Stars(it); Text("  Nota %.1f  ·  ".format(it), color = Color(0xFFCDCDDC), fontSize = 13.sp) }
                    Text(
                        listOfNotNull(
                            "Jogado ${state.playCount(g.id)}x", state.lastPlayedLabel(g.id)?.let { "Último: $it" }, state.playTimeLabel(g.id),
                        ).joinToString("  ·  "),
                        color = Color(0xFFCDCDDC), fontSize = 13.sp, maxLines = 1,
                    )
                }
                Text(cleanDesc(g), color = Color(0xFFEDEDF4), fontSize = 14.sp, lineHeight = 20.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.background(Color.White, RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 7.dp)) {
                        Text("▶  Jogar", color = Color(0xFF101018), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    if (!extras?.slots.isNullOrEmpty()) Box(Modifier.glass(RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 7.dp)) {
                        Text("Saves (${extras!!.slots.size})", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.glass(RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 7.dp)) {
                        Text(if (g.id in state.favorites) "★  Na minha lista" else "♡  Minha lista", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            // abas
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                tabs.forEachIndexed { i, t ->
                    Column {
                        Text(t, color = if (i == tab) Color.White else Color(0xFF9696AA), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        if (i == tab) Box(Modifier.padding(top = 3.dp).width(28.dp).height(3.dp).background(Color(0xFF8C7DFF), RoundedCornerShape(2.dp)))
                    }
                }
            }
        }
        // conteúdo da aba (parte de baixo)
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(H * 0.30f).padding(start = 24.dp, end = 24.dp, bottom = 46.dp)) {
            when (tab) {
                0 -> CoverRow("Jogos de ${g.system.name}", p.games, p.index, W)
                1 -> DetailsTab(g, extras, state)
                2 -> SavesTab(g, extras?.slots.orEmpty(), slotSel, W)
                else -> if (similar.isEmpty()) Text("Ainda não achei jogos parecidos (mesmo gênero ou desenvolvedora).", color = Color(0xFFB0B0C0), fontSize = 14.sp)
                else CoverRow("Do mesmo gênero / desenvolvedora", similar, simSel, W)
            }
        }
        GlassHints(
            "A", when (tab) { 2 -> "Carregar save"; 3 -> "Ver jogo"; else -> "Jogar" }, "▲▼", "Abas", "◀ ▶", "Navegar", "X", "Detalhes", "Y", "Lista", "L1/R1", "Console",
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun CoverRow(title: String, games: List<Game>, sel: Int, W: Dp) {
    val pos = slide(sel)
    Column {
        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
            val h = maxHeight; val w = h * 1.38f; val step = w + 12.dp
            val first = (sel - 2).coerceAtLeast(0)
            for (i in (sel - 3).coerceAtLeast(0)..(sel + 8).coerceAtMost(games.lastIndex)) {
                val x = step * (i - pos + (sel - first).toFloat())
                val selected = i == sel
                Box(
                    Modifier.offset(x, 0.dp).width(w).height(h).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1E1E2C))
                        .then(if (selected) Modifier.border(3.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val c = games[i].cover
                    if (c != null) AsyncImage(c, games[i].title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                    else Text(games[i].title, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp))
                }
            }
        }
    }
}

@Composable
private fun DetailsTab(g: Game, x: GameExtras?, state: AppState) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(2.6f).fillMaxHeight().glass(RoundedCornerShape(18.dp), strength = 0.07f).padding(12.dp)) {
            Text("Ficha técnica", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            listOfNotNull(
                "Console" to g.system.name,
                (x?.release ?: g.year)?.let { "Lançamento" to it },
                g.genre?.let { "Gênero" to it }, g.developer?.let { "Desenvolvedora" to it }, x?.publisher?.let { "Editora" to it },
                g.players?.let { "Jogadores" to it }, x?.region?.let { "Região" to it },
                "Emulador" to g.system.core, "Arquivo" to (g.file.name + (x?.fileSize?.let { " · $it" } ?: "")),
            ).take(9).chunked(3).let { cols ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    cols.forEach { col ->
                        Column(Modifier.weight(1f)) {
                            col.forEach { (k, v) ->
                                Row(Modifier.padding(top = 2.dp)) {
                                    Text(k, color = Color(0xFF9696AA), fontSize = 11.sp, modifier = Modifier.width(84.dp))
                                    Text(v, color = Color(0xFFEDEDF4), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            com.arcadiagames.tv.data.TechSpecs.forSystem(g.system)?.let { tech ->
                Text("⚙ $tech", color = Color(0xFFB9C3E0), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
        listOf(
            "${state.playCount(g.id)}" to "vezes jogado", (state.playTimeLabel(g.id) ?: "—") to "tempo total",
            (state.lastPlayedLabel(g.id) ?: "nunca") to "última partida", "${x?.slots?.size ?: 0}" to "saves",
        ).forEach { (n, l) ->
            Column(Modifier.weight(0.55f).fillMaxHeight(0.7f).glass(RoundedCornerShape(18.dp), strength = 0.07f).padding(12.dp)) {
                Text(n, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(l, color = Color(0xFFA0A0B4), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SavesTab(g: Game, slots: List<SlotInfo>, sel: Int, W: Dp) {
    if (slots.isEmpty()) {
        Text("Nenhum save ainda. Durante o jogo, aperte PS → Slots de save para salvar.", color = Color(0xFFB0B0C0), fontSize = 14.sp)
        return
    }
    Column {
        Text("Saves — A carrega direto daquele ponto", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            slots.forEachIndexed { i, s ->
                Box(
                    Modifier.width(W * 0.17f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1E1E2C))
                        .then(if (i == sel) Modifier.border(3.dp, Color.White, RoundedCornerShape(12.dp)) else Modifier),
                ) {
                    val pic = s.picture ?: g.cover
                    if (pic != null) AsyncImage(pic, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0xB0000000)).padding(6.dp)) {
                        Text("Slot ${s.n} · ${ago(s.time)}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
