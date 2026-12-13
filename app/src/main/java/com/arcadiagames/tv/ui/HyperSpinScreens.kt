package com.arcadiagames.tv.ui

import androidx.compose.foundation.layout.requiredHeight

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.HyperTheme
import com.arcadiagames.tv.data.HyperThemeLoader
import com.arcadiagames.tv.data.ThemeAnim
import com.arcadiagames.tv.data.Systems
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- menu principal (roleta de sistemas)

@Composable
fun HsMainMenu(state: AppState) {
    val lib = state.library
    val systems = Systems.all.filter { lib.games(it.id).isNotEmpty() }
    if (systems.isEmpty()) {
        HomeScreen(state) // biblioteca vazia: mostra as instruções
        return
    }
    var index by remember { mutableIntStateOf(state.hsMenuIndex.coerceIn(0, systems.lastIndex)) }
    val system = systems[index]
    val previewGame = lib.games(system.id).let { g -> g.firstOrNull { it.video != null } ?: g.first() }

    HsScaffold(
        count = systems.size,
        index = index,
        onIndex = { index = it; state.hsMenuIndex = it },
        onSelect = { state.open(Screen.System(system.id)) },
        onMenu = { state.open(Screen.Settings) },
        onShoulder = null,
        stage = {
            ThemeStage(
                themeFile = lib.systemThemes[system.id],
                game = previewGame,
                fallbackTitle = system.name,
                animKey = system.id,
            )
        },
        wheel = { i -> WheelEntry(lib.systemLogos[systems[i].id], systems[i].name) },
        caption = "${system.name} · ${lib.games(system.id).size} jogos",
        hints = "A/✕ abrir   ↑↓ girar   Menu/Start configurações",
    )
}

// ---------------------------------------------------------------- jogos de um sistema

@Composable
fun HsSystemScreen(state: AppState, systemId: String) {
    val system = Systems.byId(systemId) ?: return
    val games = state.library.games(systemId)
    if (games.isEmpty()) {
        SystemScreen(state, systemId)
        return
    }
    val withGames = Systems.all.filter { state.library.games(it.id).isNotEmpty() }
    val pos = withGames.indexOfFirst { it.id == systemId }

    var index by remember(systemId) { mutableIntStateOf(state.hsGameIndex[systemId]?.coerceIn(0, games.lastIndex) ?: 0) }
    val game = games[index]

    HsScaffold(
        count = games.size,
        index = index,
        onIndex = { index = it; state.hsGameIndex[systemId] = it },
        onSelect = { state.play(game) },
        onMenu = { state.open(Screen.Settings) },
        onShoulder = { dir ->
            val next = withGames.getOrNull(pos + dir)
            if (next != null) state.replace(Screen.System(next.id))
        },
        letterJump = { dir ->
            val letter = games[index].title.firstOrNull()?.uppercaseChar()
            if (dir > 0) {
                games.indexOfFirst { it.title.firstOrNull()?.uppercaseChar()?.let { c -> letter != null && c > letter } == true }
                    .takeIf { it >= 0 } ?: 0
            } else {
                val prevLetter = games.take(index).lastOrNull { it.title.firstOrNull()?.uppercaseChar() != letter }?.title?.firstOrNull()?.uppercaseChar()
                if (prevLetter == null) games.lastIndex else games.indexOfFirst { it.title.firstOrNull()?.uppercaseChar() == prevLetter }
            }
        },
        stage = {
            ThemeStage(themeFile = game.theme, game = game, fallbackTitle = game.title, animKey = game.id)
        },
        wheel = { i -> WheelEntry(games[i].logo, games[i].title) },
        caption = listOfNotNull(game.title, game.year, game.developer).joinToString(" · "),
        hints = "A/✕ jogar   ↑↓ girar   ←→ letra   L1/R1 sistema   B/○ voltar",
        systemLogo = state.library.systemLogos[system.id],
        systemName = system.name,
    )
}

private data class WheelItem(val logo: File?, val label: String)

private fun WheelEntry(logo: File?, label: String) = WheelItem(logo, label)

// ---------------------------------------------------------------- estrutura comum: palco + roleta

@Composable
private fun HsScaffold(
    count: Int,
    index: Int,
    onIndex: (Int) -> Unit,
    onSelect: () -> Unit,
    onMenu: () -> Unit,
    onShoulder: ((Int) -> Unit)?,
    stage: @Composable () -> Unit,
    wheel: (Int) -> WheelItem,
    caption: String,
    hints: String,
    letterJump: ((Int) -> Int)? = null,
    systemLogo: File? = null,
    systemName: String? = null,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focus.requestFocus() }
    }
    fun move(d: Int) {
        if (count == 0) return
        onIndex(((index + d) % count + count) % count)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionDown -> { move(1); true }
                    Key.DirectionUp -> { move(-1); true }
                    Key.DirectionRight -> { letterJump?.let { onIndex(it(1)) } ?: move(5); true }
                    Key.DirectionLeft -> { letterJump?.let { onIndex(it(-1)) } ?: move(-5); true }
                    Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { onSelect(); true }
                    Key.ButtonL1 -> { onShoulder?.invoke(-1); true }
                    Key.ButtonR1 -> { onShoulder?.invoke(1); true }
                    Key.ButtonL2 -> { move(-25); true }
                    Key.ButtonR2 -> { move(25); true }
                    Key.Menu, Key.ButtonStart -> { onMenu(); true }
                    else -> false
                }
            },
    ) {
        stage()

        // Roleta na direita
        val items = (-5..5).associateWith { off -> wheel(((index + off) % count + count) % count) }
        Wheel(items, index, Modifier.align(Alignment.CenterEnd))

        // Logo do sistema no topo (como no HyperSpin)
        if (systemLogo != null || systemName != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 40.dp).width(240.dp).height(56.dp), contentAlignment = Alignment.CenterEnd) {
                if (systemLogo != null) {
                    AsyncImage(systemLogo, systemName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                } else {
                    Text(systemName.orEmpty(), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Legenda e comandos
        Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 16.dp)) {
            Text(
                caption, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.background(Color(0xB3000000), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                hints, color = Color(0xFFDDDDDD), fontSize = 13.sp,
                modifier = Modifier.background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun Wheel(items: Map<Int, WheelItem>, index: Int, modifier: Modifier) {
    // Pequena animação de giro: a roleta desliza a cada movimento.
    var last by remember { mutableIntStateOf(index) }
    val anim = remember { Animatable(0f) }
    LaunchedEffect(index) {
        val diff = (index - last).coerceIn(-1, 1)
        last = index
        if (diff != 0) {
            anim.snapTo(diff.toFloat())
            anim.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
        }
    }
    Box(modifier.width(380.dp).fillMaxHeight()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val centerY = maxHeight / 2
            val spacing = 92.dp
            for ((off, item) in items) {
                val o = off + anim.value
                if (abs(o) > 4.6f) continue
                val center = abs(o) < 0.5f
                val scale = if (center) 1f else 0.62f
                val w = 330.dp * scale
                val h = 130.dp * scale
                val x = 380.dp - w - 20.dp - (abs(o) * 16f).dp
                val y = centerY + spacing * o - h / 2
                Box(
                    Modifier
                        .offset(x = x, y = y)
                        .size(w, h)
                        .graphicsLayer { alpha = if (center) 1f else 0.6f },
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.logo != null) {
                        AsyncImage(item.logo, item.label, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } else {
                        Text(
                            item.label, color = Color.White, fontSize = if (center) 24.sp else 16.sp,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 2,
                            modifier = Modifier.background(Color(0x80000000), RoundedCornerShape(8.dp)).padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- palco do tema

/**
 * Desenha um tema do HyperSpin: fundo, artes 1–4 e o vídeo nas posições do Theme.xml,
 * com as animações de entrada (fade, grow, entrar pela esquerda/direita...).
 * Sem tema, monta um palco simples com a capa e o vídeo.
 */
@Composable
fun ThemeStage(themeFile: File?, game: Game?, fallbackTitle: String, animKey: String, showVideo: Boolean = true) {
    val context = LocalContext.current
    val theme by produceState<HyperTheme?>(initialValue = null, themeFile) {
        value = themeFile?.let { HyperThemeLoader.load(context, it) }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val unit: Dp = maxHeight / HyperTheme.HEIGHT          // 1 unidade do tema em dp
        val stageW = unit * HyperTheme.WIDTH
        val t = theme

        // Fundo esticado e escurecido para preencher a tela 16:9
        t?.background?.let {
            AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f })
        }

        Box(Modifier.width(stageW).fillMaxHeight()) {
            if (t == null) {
                FallbackStage(if (showVideo) game else game?.copy(video = null), fallbackTitle, unit)
                return@Box
            }
            t.background?.let { AsyncImage(it, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }

            val v = t.video
            if (v != null && v.below && showVideo) VideoLayer(v, game, unit, animKey)
            for (art in t.artworks) {
                AnimatedLayer(art.x, art.y, art.w, art.h, art.rotation, art.anim, unit, "$animKey-a${art.index}") {
                    AsyncImage(art.file, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                }
            }
            if (v != null && !v.below && showVideo) VideoLayer(v, game, unit, animKey)
        }
    }
}

@Composable
private fun VideoLayer(v: com.arcadiagames.tv.data.ThemeVideo, game: Game?, unit: Dp, animKey: String) {
    val b = v.border
    AnimatedLayer(v.x, v.y, v.w + b * 2, v.h + b * 2, v.rotation, v.anim, unit, "$animKey-v") {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (b > 0) Modifier.border(unit * b, Color(v.borderColor), RoundedCornerShape(unit * 6)) else Modifier)
                .padding(unit * b)
                .background(Color.Black),
        ) {
            val video = game?.video
            when {
                video != null -> VideoPreview(video, Modifier.fillMaxSize(), fill = true, sound = true)
                game != null -> GameArt(game, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun AnimatedLayer(
    x: Float, y: Float, w: Float, h: Float, rotation: Float,
    anim: ThemeAnim, unit: Dp, key: String,
    content: @Composable () -> Unit,
) {
    val animated = anim.type != "none" || anim.start != "none"
    val progress = remember(key) { Animatable(if (animated) 0f else 1f) }
    LaunchedEffect(key) {
        if (!animated) return@LaunchedEffect
        delay((anim.delay * 600).roundToInt().toLong())
        progress.animateTo(1f, tween((anim.time * 700).roundToInt().coerceAtLeast(150), easing = FastOutSlowInEasing))
    }
    val rest = anim.rest
    val bob = if (rest != "none") {
        val inf = rememberInfiniteTransition(label = "rest")
        inf.animateFloat(-1f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "bob").value
    } else 0f

    val density = LocalDensity.current
    val unitPx = with(density) { unit.toPx() }
    val p = progress.value
    Box(
        Modifier
            .offset(x = unit * (x - w / 2), y = unit * (y - h / 2))
            .size(unit * w, unit * h)
            .graphicsLayer {
                rotationZ = rotation
                val t = anim.type
                if (t.contains("fade") || (t != "none" && !t.contains("grow") && anim.start == "none")) alpha = p
                if (t.startsWith("grow")) {
                    when {
                        t.contains("x") -> scaleX = p
                        t.contains("y") -> scaleY = p
                        else -> { scaleX = p; scaleY = p }
                    }
                }
                val far = (1f - p) * 1100f * unitPx
                when (anim.start) {
                    "left" -> translationX = -far
                    "right" -> translationX = far
                    "top" -> translationY = -far
                    "bottom" -> translationY = far
                }
                when (rest) {
                    "hover" -> translationY += bob * 6f * unitPx
                    "pulse" -> { scaleX *= 1f + bob * 0.02f; scaleY *= 1f + bob * 0.02f }
                    "spin" -> rotationZ += bob * 3f
                }
            },
    ) { content() }
}

@Composable
private fun FallbackStage(game: Game?, title: String, unit: Dp) {
    Box(Modifier.fillMaxSize().background(Color(game?.system?.color ?: 0xFF1B1530))) {
        game?.cover?.let {
            AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.25f })
        }
        Box(
            Modifier.offset(x = unit * 112, y = unit * 150).size(unit * 640, unit * 480)
                .border(unit * 8, Color.White, RoundedCornerShape(unit * 8)).padding(unit * 8).background(Color.Black),
        ) {
            val video = game?.video
            when {
                video != null -> VideoPreview(video, Modifier.fillMaxSize(), fill = true, sound = true)
                game != null -> GameArt(game, Modifier.fillMaxSize())
            }
        }
        Row(Modifier.offset(x = unit * 112, y = unit * 40)) {
            if (game != null) GameTitle(game, fontSize = 34.sp, logoHeight = unit * 90) else
                Text(title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------- tema no estilo streaming

/**
 * Banner do jogo no estilo streaming feito com o tema do HyperSpin: o tema inteiro (fundo,
 * personagens e vídeo animados) ocupa a direita do destaque e se funde com a cor do fundo à esquerda,
 * onde ficam o nome e a sinopse.
 */
@Composable
fun ThemeBanner(game: Game, modifier: Modifier = Modifier, fadeColor: Color = ArcadiaColors.Surface) {
    BoxWithConstraints(modifier) {
        // O tema ocupa ~2/3 da largura (chega perto do texto); se ficar mais alto que o destaque, corta em cima/embaixo.
        val stageW = maxOf(maxHeight * (HyperTheme.WIDTH / HyperTheme.HEIGHT), maxWidth * 0.66f)
        val stageH = stageW * (HyperTheme.HEIGHT / HyperTheme.WIDTH)
        Box(Modifier.align(Alignment.TopEnd).width(stageW).fillMaxHeight().clipToBounds()) {
            Box(Modifier.align(Alignment.Center).requiredHeight(stageH).width(stageW)) {
                ThemeStage(themeFile = game.theme, game = game, fallbackTitle = game.title, animKey = game.id)
            }
        }
        // Degradê: a arte "some" na cor do fundo à esquerda (onde fica o texto) e embaixo (onde ficam as capas).
        Box(
            Modifier.align(Alignment.TopEnd).width(stageW).fillMaxHeight().background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to fadeColor, 0.22f to fadeColor.copy(alpha = 0.75f), 0.42f to fadeColor.copy(alpha = 0.15f), 0.55f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.align(Alignment.BottomEnd).width(stageW).height(maxHeight * 0.3f).background(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, fadeColor)),
            ),
        )
        Box(
            Modifier.fillMaxHeight().width(maxWidth - stageW + 2.dp).background(fadeColor),
        )
    }
}
