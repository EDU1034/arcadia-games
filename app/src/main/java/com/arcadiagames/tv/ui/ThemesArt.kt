package com.arcadiagames.tv.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.HyperThemeLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Gold = Color(0xFFD6B46E)

/** Artes do tema do HyperSpin de um jogo: fundo (fanart) e personagem. */
data class GameArtSet(val fanart: File?, val character: File?)

@Composable
fun rememberGameArt(game: Game): GameArtSet {
    val context = LocalContext.current
    val own = game.theme?.takeIf { !it.nameWithoutExtension.equals("default", true) }
    val art by produceState(GameArtSet(null, null), own) {
        value = if (own == null) GameArtSet(null, null) else withContext(Dispatchers.IO) {
            runCatching {
                val t = HyperThemeLoader.load(context, own) ?: return@runCatching GameArtSet(null, null)
                fun size(f: File): Pair<Int, Int> {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, o); return o.outWidth to o.outHeight
                }
                val arts = t.artworks.map { it.file to size(it.file) }
                val bg = t.background?.let { it to size(it) }
                // Fundo: o fundo do tema se for grande, senão a maior arte larga
                val fan = (listOfNotNull(bg) + arts).filter { (_, s) -> s.first >= 700 && s.first >= s.second }
                    .maxByOrNull { (f, s) -> s.first * s.second + f.length() / 50 }?.first
                // Personagem: a maior arte "em pé" (mais alta que larga), que não seja o fundo
                val chr = arts.filter { (f, s) -> f != fan && s.second >= s.first * 0.85 && s.second >= 300 }
                    .maxByOrNull { (_, s) -> s.first * s.second }?.first
                GameArtSet(fan, chr)
            }.getOrDefault(GameArtSet(null, null))
        }
    }
    return art
}

// ================================================================ tema ROLETA CURVA

@Composable
fun CurvedWheelScreen(state: AppState, systemId: String) {
    val games = remember(systemId, state.library, state.favorites, state.statsVersion) { state.gamesFor(systemId) }
    if (games.isEmpty()) { CenterMessage("Nenhum jogo aqui ainda", "Volte e escolha outro console."); return }
    var index by remember(systemId) { mutableIntStateOf((state.hsGameIndex[systemId] ?: 0).coerceIn(0, games.lastIndex)) }
    val g = games[index.coerceIn(0, games.lastIndex)]
    val art = rememberGameArt(g)
    val focus = remember { FocusRequester() }
    LaunchedEffect(systemId) { delay(60); runCatching { focus.requestFocus() } }
    fun set(i: Int) { index = ((i % games.size) + games.size) % games.size; state.hsGameIndex[systemId] = index }
    var last by remember { mutableIntStateOf(index) }
    val spin = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(index) {
        val d = (index - last).coerceIn(-1, 1); last = index
        if (d != 0) { spin.snapTo(d.toFloat()); spin.animateTo(0f, tween(160)) }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionDown -> { set(index + 1); true }
                    Key.DirectionUp -> { set(index - 1); true }
                    Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { state.play(g); true }
                    Key.ButtonY -> { set((games.indices).random()); true }      // △ aleatório
                    Key.ButtonX -> { state.toggleFavorite(g); true }            // □ favorito
                    Key.ButtonL1, Key.ButtonR1, Key.ButtonL2, Key.ButtonR2, Key.Menu, Key.ButtonStart ->
                        themeGameKeys(e.key, state, systemId, games, index) { set(it) }
                    else -> false
                }
            },
    ) {
        val W = maxWidth; val H = maxHeight
        // fundo: arte do tema (ou capa), escurecida
        val bg = art.fanart ?: g.cover
        if (bg != null) AsyncImage(bg, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.5f })
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0x66000000), Color(0x33000000), Color(0x99000000)))))

        // personagem grande à esquerda
        if (art.character != null) {
            AsyncImage(art.character, null, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                modifier = Modifier.offset(x = -W * 0.01f, y = H * 0.06f).width(W * 0.33f).height(H * 0.94f))
        } else if (g.cover != null) {
            AsyncImage(g.cover, null, contentScale = ContentScale.Fit, modifier = Modifier.offset(x = W * 0.02f, y = H * 0.18f).width(W * 0.22f).height(H * 0.6f))
        }

        // vídeo com moldura arredondada
        val vx = W * 0.26f; val vy = H * 0.12f; val vw = W * 0.435f; val vh = H * 0.6f
        Box(
            Modifier.offset(vx, vy).size(vw, vh).shadow(18.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp)).background(Color.Black).border(4.dp, Color(0xEEFFFFFF), RoundedCornerShape(28.dp)),
        ) {
            val v = g.video
            if (v != null) VideoPreview(v, Modifier.fillMaxSize(), fill = false, sound = true)
            else if (g.cover != null) AsyncImage(g.cover, g.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        // logo do jogo por cima, no alto
        Box(Modifier.offset(W * 0.27f, H * 0.0f).width(W * 0.42f).height(H * 0.22f), contentAlignment = Alignment.Center) {
            if (g.logo != null) AsyncImage(g.logo, g.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            else Text(g.title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        }
        // sinopse logo abaixo do vídeo
        Column(
            Modifier.offset(vx, vy + vh + 10.dp).width(vw).background(Color(0xD0080810), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(listOfNotNull(g.year, g.genre, g.developer, g.players?.let { "$it jog." }).joinToString(" · ").ifEmpty { g.system.name },
                color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(g.description?.replace(Regex("\\s+"), " ") ?: "Sinopse ainda não baixada.", color = Color(0xFFE8E8F0), fontSize = 12.sp,
                lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }

        // anel decorativo e roleta curva à direita
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width * 1.33f; val cy = size.height / 2f; val r = size.height * 0.83f
            drawCircle(Color(0xFF0C0C14), radius = r * 0.93f, center = Offset(cx, cy))
            drawCircle(Color(0xFF2A2A36), radius = r * 0.93f, center = Offset(cx, cy), style = Stroke(width = 10f))
            for (k in -7..7) {
                val a = Math.toRadians(k * 9.0)
                drawCircle(Color.Black, radius = size.height * 0.018f, center = Offset((cx - r * 0.82f * cos(a)).toFloat(), (cy + r * 0.82f * sin(a)).toFloat()))
            }
        }
        val cx = W * 1.33f; val cy = H / 2; val r = H * 1.0f
        for (off in -6..6) {
            val i = ((index + off) % games.size + games.size) % games.size
            if (games.size < 13 && abs(off) > games.size / 2) continue
            val o = off + spin.value
            val ang = Math.toRadians(o * 8.5)
            val sel = off == 0
            val pw = if (sel) W * 0.235f else W * 0.2f
            val ph = if (sel) H * 0.135f else H * 0.1f
            val px = cx - r * cos(ang).toFloat()
            val py = cy + r * sin(ang).toFloat()
            val item = games[i]
            Box(
                Modifier.offset(px - pw / 2, py - ph / 2).size(pw, ph)
                    .graphicsLayer { rotationZ = (-o * 8.5f); alpha = if (sel) 1f else (1f - abs(o) * 0.1f).coerceAtLeast(0.35f) }
                    .shadow(8.dp, RoundedCornerShape(ph / 2)).clip(RoundedCornerShape(ph / 2))
                    .background(Color(0xFF1A1A28))
                    .border(if (sel) 4.dp else 3.dp, if (sel) Color.White else Color(0xFF555566), RoundedCornerShape(ph / 2)),
                contentAlignment = Alignment.Center,
            ) {
                LaunchedEffect(item.id, item.cover) { if (item.cover == null) state.requestCover(item) }
                if (item.cover != null) AsyncImage(item.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (sel) 0.95f else 0.7f })
                if (item.logo != null) AsyncImage(item.logo, item.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp))
                else Text(item.title, color = Color.White, fontSize = if (sel) 18.sp else 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 14.dp))
            }
        }
        // ponteiro do escolhido
        Canvas(Modifier.offset(W * 0.965f, H / 2 - 14.dp).size(26.dp, 28.dp)) {
            val p = androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height / 2); lineTo(size.width, 0f); lineTo(size.width, size.height); close() }
            drawPath(p, Color(0xFFF0F0F5))
        }
        Row(Modifier.align(Alignment.BottomStart).padding(start = 30.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            listOf("Options" to "Menu", "□" to if (g.id in state.favorites) "Tirar favorito" else "Favorito", "△" to "Aleatório", "✕" to "Jogar", "↑↓" to "Escolher").forEach { (k, t) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(k, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.width(5.dp))
                    Text(t.uppercase(), color = Color(0xFFE6E6EE), fontSize = 12.sp, letterSpacing = 1.sp)
                }
            }
        }
    }
}

// ================================================================ tema FANART

@Composable
fun FanartScreen(state: AppState, systemId: String) {
    var onlyFav by remember(systemId) { mutableStateOf(false) }
    val all = remember(systemId, state.library, state.favorites, state.statsVersion) { state.gamesFor(systemId) }
    val games = if (onlyFav) all.filter { it.id in state.favorites }.ifEmpty { all } else all
    if (games.isEmpty()) { CenterMessage("Nenhum jogo aqui ainda", "Volte e escolha outro console."); return }
    var index by remember(systemId) { mutableIntStateOf((state.hsGameIndex[systemId] ?: 0).coerceIn(0, games.lastIndex)) }
    val g = games[index.coerceIn(0, games.lastIndex)]
    val art = rememberGameArt(g)
    val focus = remember { FocusRequester() }
    LaunchedEffect(systemId) { delay(60); runCatching { focus.requestFocus() } }
    fun set(i: Int) { index = i.coerceIn(0, games.lastIndex); state.hsGameIndex[systemId] = index }
    val entry = state.menuEntries().firstOrNull { it.id == systemId }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionRight -> { set(index + 1); true }
                    Key.DirectionLeft -> { set(index - 1); true }
                    Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { state.play(g); true }
                    Key.ButtonX -> { onlyFav = !onlyFav; set(0); true }
                    else -> themeGameKeys(e.key, state, systemId, games, index) { set(it) }
                }
            },
    ) {
        val W = maxWidth; val H = maxHeight
        val bg = art.fanart ?: g.cover
        if (bg != null) AsyncImage(bg, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF0040610), 0.45f to Color(0xA0040610), 0.7f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xF0040610))))

        // ficha no alto à esquerda
        Column(Modifier.offset(W * 0.035f, H * 0.04f).width(W * 0.44f)) {
            Box(Modifier.height(H * 0.17f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                if (g.logo != null) AsyncImage(g.logo, g.title, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, modifier = Modifier.fillMaxSize())
            }
            Text(g.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOfNotNull(g.year, g.players?.let { "$it jogadores" }, g.genre, if (g.id in state.favorites) "★ Favorito" else null).forEach { t ->
                    Box(Modifier.border(1.5.dp, Color(0xFFDCDCE6), RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        Text(t, color = if (t.startsWith("★")) Gold else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(g.description?.replace(Regex("\\s+"), " ") ?: "Sinopse ainda não baixada.", color = Color(0xFFEBEBF2), fontSize = 14.sp,
                lineHeight = 20.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                Text("TODOS OS JOGOS", color = if (!onlyFav) Gold else Color(0xFFB4B4C0), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("SÓ FAVORITOS", color = if (onlyFav) Gold else Color(0xFFB4B4C0), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        // logo do sistema no canto
        if (entry?.logo != null) AsyncImage(entry.logo, entry.name, contentScale = ContentScale.Fit, modifier = Modifier.offset(W * 0.83f, H * 0.03f).width(W * 0.14f).height(H * 0.08f))
        // vídeo inclinado à direita
        Box(
            Modifier.offset(W * 0.61f, H * 0.14f).width(W * 0.355f).height(H * 0.47f)
                .graphicsLayer { rotationZ = 3.5f }.shadow(20.dp).background(Color(0xFFF0F0F5)).padding(5.dp).background(Color.Black),
        ) {
            val v = g.video
            if (v != null) VideoPreview(v, Modifier.fillMaxSize(), fill = false, sound = true)
            else if (g.cover != null) AsyncImage(g.cover, g.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        // fileira de caixas
        val bw = W * 0.104f; val bh = H * 0.24f
        Row(Modifier.align(Alignment.BottomStart).padding(start = W * 0.02f, bottom = H * 0.04f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val start = (index - 1).coerceAtLeast(0)
            for (i in start until (start + 9).coerceAtMost(games.size)) {
                val item = games[i]
                val sel = i == index
                val sc by animateFloatAsState(if (sel) 1.3f else 1f, label = "box")
                LaunchedEffect(item.id, item.cover) { if (item.cover == null) state.requestCover(item) }
                Box(
                    Modifier.width(bw * sc).height(bh * sc).offset(y = if (sel) -(H * 0.02f) else 0.dp)
                        .shadow(10.dp).background(Color(0xFF15151E))
                        .then(if (sel) Modifier.border(3.dp, Gold) else Modifier),
                ) {
                    if (item.cover != null) AsyncImage(item.cover, item.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    else GameArt(item, Modifier.fillMaxSize())
                }
            }
        }
        ButtonBar("A", "Jogar", "←→", "Escolher", "X", if (onlyFav) "Todos" else "Só favoritos", "Y", "Favorito", "L1/R1", "Console", modifier = Modifier.align(Alignment.TopCenter).offset(y = H - 30.dp).height(30.dp))
    }
}

/** Mesmas teclas de console/letra/favorito/menu dos outros temas. */
fun themeGameKeys(key: Key, state: AppState, systemId: String, games: List<Game>, index: Int, set: (Int) -> Unit): Boolean {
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
        Key.ButtonL2 -> { set(letterJump(-1)); true }
        Key.ButtonR2 -> { set(letterJump(1)); true }
        Key.ButtonY -> { games.getOrNull(index)?.let { state.toggleFavorite(it) }; true }
        Key.Menu, Key.ButtonStart -> { state.open(Screen.Settings); true }
        else -> false
    }
}
