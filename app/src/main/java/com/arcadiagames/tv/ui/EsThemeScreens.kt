package com.arcadiagames.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.arcadiagames.tv.data.EsElem
import com.arcadiagames.tv.data.EsStoryboard
import com.arcadiagames.tv.data.EsAnimator
import com.arcadiagames.tv.data.EsExpr
import com.arcadiagames.tv.data.EsThemeModel
import com.arcadiagames.tv.data.EsThemeParser
import com.arcadiagames.tv.data.EsThemeStore
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.Systems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

// ---------------------------------------------------------------- ajudantes do tema

private fun EsElem.f2(key: String): Pair<Float, Float>? =
    props[key]?.trim()?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size >= 2 }?.let { it[0] to it[1] }

private fun EsElem.f(key: String): Float? = props[key]?.trim()?.toFloatOrNull()

private fun esColor(s: String?): Color? {
    val h = s?.trim()?.removePrefix("#") ?: return null
    return runCatching {
        when (h.length) {
            6 -> Color(android.graphics.Color.parseColor("#$h"))
            8 -> { val v = h.toLong(16); Color(((v shr 24) and 0xFF).toInt(), ((v shr 16) and 0xFF).toInt(), ((v shr 8) and 0xFF).toInt(), (v and 0xFF).toInt()) }
            else -> null
        }
    }.getOrNull()
}

private val fontCache = HashMap<String, FontFamily?>()
private fun esFont(path: String?): FontFamily? {
    if (path == null) return null
    return fontCache.getOrPut(path) {
        runCatching { FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.createFromFile(path))) }.getOrNull()
    }
}

internal data class EsRect(val x: Dp, val y: Dp, val w: Dp, val h: Dp, val fit: Boolean)

private fun EsElem.rect(W: Dp, H: Dp, defPos: Pair<Float, Float> = 0f to 0f, defSize: Pair<Float, Float> = 0f to 0f): EsRect {
    val pos = f2("pos") ?: ((f("x") ?: defPos.first) to (f("y") ?: defPos.second))
    val max = f2("maxSize")
    var size = f2("size") ?: ((f("w") ?: max?.first ?: defSize.first) to (f("h") ?: max?.second ?: defSize.second))
    var fit = max != null && props["size"] == null
    if (size.first == 0f && size.second > 0f) { size = (size.second * 1.7f * H.value / W.value) to size.second; fit = true }
    if (size.second == 0f && size.first > 0f) { size = size.first to (size.first * 0.6f * W.value / H.value); fit = true }
    val origin = f2("origin") ?: (0f to 0f)
    val w = W * size.first; val h = H * size.second
    val ww = if (w.value.isFinite() && w.value > 0f) w.coerceAtMost(W * 2) else 0.dp
    val hh = if (h.value.isFinite() && h.value > 0f) h.coerceAtMost(H * 2) else 0.dp
    val x = (W * pos.first - ww * origin.first).let { if (it.value.isFinite()) it else 0.dp }
    val y = (H * pos.second - hh * origin.second).let { if (it.value.isFinite()) it else 0.dp }
    return EsRect(x, y, ww, hh, fit)
}

private fun EsElem.visible(bind: (String) -> String): Boolean {
    val v = props["visible"] ?: return true
    return EsExpr.truth(bind(v))
}

private fun defaultZ(e: EsElem): Float = e.f("zIndex") ?: when {
    e.name.contains("background", true) -> 0f
    e.type == "image" -> 10f
    e.type == "video" -> 30f
    e.type == "textlist" -> 20f
    e.type == "carousel" -> 40f
    e.type == "text" || e.type == "datetime" -> 40f
    else -> 35f
}

/** Textos ligados ao jogo/sistema. */
private fun bindGameText(name: String, g: Game?, state: EsStats): String? = when (name) {
    "md_name" -> g?.title
    "md_description" -> g?.description?.replace(Regex("\\s+"), " ")
    "md_developer" -> g?.developer
    "md_publisher" -> g?.developer
    "md_genre" -> g?.genre
    "md_players" -> g?.players
    "md_playcount" -> g?.let { state.playCount(it.id).toString() }
    "md_lastplayed" -> g?.let { state.lastPlayed(it.id) ?: "Nunca" }
    "md_releasedate" -> g?.year
    "md_lbl_rating" -> "Nota:"; "md_lbl_releasedate" -> "Lançamento:"; "md_lbl_developer" -> "Desenvolvedora:"
    "md_lbl_publisher" -> "Editora:"; "md_lbl_genre" -> "Gênero:"; "md_lbl_players" -> "Jogadores:"
    "md_lbl_lastplayed" -> "Último jogo:"; "md_lbl_playcount" -> "Vezes jogado:"; "md_lbl_gametime" -> "Tempo:"
    else -> null
}

/** Números do jogador (vezes jogado, último jogo) — separado do AppState para dar para testar. */
class EsStats(val playCount: (String) -> Int = { 0 }, val lastPlayed: (String) -> String? = { null })

fun AppState.esStats() = EsStats({ playCount(it) }, { lastPlayedLabel(it) })

/** Qual animação o elemento toca neste evento (abrir a tela, trocar para o próximo/anterior). */
private fun storyboardFor(e: EsElem, event: String): Pair<EsStoryboard, Boolean>? {
    e.storyboards[event]?.let { return it to false }
    if (event.startsWith("activate")) e.storyboards["activate"]?.let { return it to false }
    if (event == "open") e.storyboards["activate"]?.let { return it to false }
    // sem animação para este evento: fica como terminou a animação de abertura
    e.storyboards["open"]?.let { return it to true }
    return null
}

/**
 * Desenha todos os elementos de uma view do tema. [special] desenha textlist/carousel.
 * [event] = "open" na primeira vez; "activateNext"/"activatePrev" quando troca a seleção ([eventKey] muda).
 */
@Composable
internal fun EsCanvas(
    zip: File,
    elems: Collection<EsElem>,
    stats: EsStats,
    game: Game?,
    systemLogo: File?,
    systemName: String,
    total: Int,
    event: String = "open",
    eventKey: Any = Unit,
    special: @Composable (EsElem, EsRect) -> Unit,
) {
    fun bind(s: String) = s.replace("{system:total}", total.toString()).replace("{system:name}", systemName)
        .replace("{system:fullName}", systemName).replace("{game:name}", game?.title ?: "")
        .replace(Regex("\\{[a-z]+:[A-Za-z]+}"), "")
    // Relógio das animações: zera a cada evento e para quando todas terminam.
    val clock = remember(eventKey) { androidx.compose.runtime.mutableLongStateOf(0L) }
    val boards = remember(elems, event) { elems.mapNotNull { storyboardFor(it, event)?.takeIf { p -> !p.second }?.first } }
    LaunchedEffect(eventKey, boards) {
        if (boards.isEmpty()) return@LaunchedEffect
        val endless = boards.any { it.endless }
        val maxLen = boards.maxOf { it.length }
        val start = androidx.compose.runtime.withFrameMillis { it }
        while (true) {
            androidx.compose.runtime.withFrameMillis { clock.longValue = it - start }
            if (!endless && clock.longValue > maxLen + 60) break
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val W = maxWidth; val H = maxHeight
        for (e in elems.sortedWith(compareBy({ defaultZ(it) }, { it.order }))) {
            if (!e.visible(::bind)) continue
            key(e.name) {
                val sb = storyboardFor(e, event)
                if (sb == null) {
                    EsElementView(zip, e, W, H, stats, game, systemLogo, total, ::bind, special)
                } else {
                    val r = e.rect(W, H, defSize = 0.2f to 0.2f)
                    val base = mapOf(
                        "opacity" to (e.f("opacity") ?: 1f), "scale" to (e.f("scale") ?: 1f), "rotation" to (e.f("rotation") ?: 0f),
                        "x" to ((r.x + r.w * (e.f2("origin")?.first ?: 0f)) / W), "y" to ((r.y + r.h * (e.f2("origin")?.second ?: 0f)) / H),
                    )
                    val pivotX = ((r.x + r.w / 2) / W).coerceIn(0f, 1f); val pivotY = ((r.y + r.h / 2) / H).coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            val t = if (sb.second) Long.MAX_VALUE / 4 else clock.longValue
                            val v = EsAnimator.values(sb.first, t, base)
                            val baseOp = base["opacity"]!!.takeIf { it > 0f } ?: 1f
                            alpha = ((v["opacity"] ?: baseOp) / baseOp).coerceIn(0f, 1f)
                            val sc = (v["scale"] ?: base["scale"]!!) / (base["scale"]!!.takeIf { it != 0f } ?: 1f)
                            scaleX = sc; scaleY = sc
                            rotationZ = (v["rotation"] ?: base["rotation"]!!) - base["rotation"]!!
                            translationX = ((v["x"] ?: base["x"]!!) - base["x"]!!) * size.width
                            translationY = ((v["y"] ?: base["y"]!!) - base["y"]!!) * size.height
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(pivotX, pivotY)
                        },
                    ) { EsElementView(zip, e, W, H, stats, game, systemLogo, total, ::bind, special) }
                }
            }
        }
    }
}

/** Um elemento do tema (imagem, vídeo, texto, lista...). */
@Composable
private fun EsElementView(
    zip: File, e: EsElem, W: Dp, H: Dp, stats: EsStats, game: Game?, systemLogo: File?, total: Int,
    bind: (String) -> String, special: @Composable (EsElem, EsRect) -> Unit,
) {
    when (e.type) {
        "image" -> {
            val gameFile: File? = when (e.name) {
                "md_image", "md_thumbnail", "md_fanart", "md_boxart", "md_box", "md_titleshot" -> game?.cover
                "md_marquee", "md_wheel" -> game?.logo
                else -> null
            }
            val entry = if (e.name.startsWith("md_")) null else e.paths.firstOrNull()
            // imagem do tema: tirada do zip do HD em segundo plano
            val themeFile by produceState<File?>(null, zip, entry) {
                value = entry?.let { en -> withContext(Dispatchers.IO) { EsThemeStore.asset(zip, en) } }
            }
            val file: File? = gameFile ?: themeFile ?: (if (e.name == "logo") systemLogo else null)
            val color = esColor(e.props["color"])
            if (file == null) {
                if (color != null && color.alpha > 0f && e.name.contains("background", true)) {
                    val r = e.rect(W, H, defSize = 1f to 1f)
                    Box(Modifier.offset(r.x, r.y).size(r.w, r.h).background(color))
                }
                return
            }
            val r = e.rect(W, H, defSize = if (e.name.contains("background", true)) 1f to 1f else 0.2f to 0.2f)
            val tint = color?.takeIf { it != Color.White && it.alpha > 0f }
            AsyncImage(
                file, null,
                contentScale = if (r.fit || e.name.startsWith("md_") || e.name == "logo") ContentScale.Fit else ContentScale.FillBounds,
                colorFilter = tint?.let { ColorFilter.tint(it, BlendMode.Modulate) },
                modifier = Modifier.offset(r.x, r.y).size(r.w, r.h).graphicsLayer {
                    alpha = (e.f("opacity") ?: 1f).coerceIn(0f, 1f) * (if (color != null && color.alpha == 0f) 0f else 1f)
                    rotationZ = e.f("rotation") ?: 0f
                },
            )
        }
        "video" -> {
            if (e.name != "md_video" && !e.name.contains("video")) return
            val r = e.rect(W, H, defSize = 0.4f to 0.4f)
            Box(Modifier.offset(r.x, r.y).size(r.w, r.h).clip(RoundedCornerShape(2.dp))) {
                val v = game?.video
                if (v != null) VideoPreview(v, Modifier.fillMaxSize(), fill = false, sound = true)
                else if (game?.cover != null) AsyncImage(game.cover, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
        "text", "datetime" -> {
            if (e.name == "logoText") return
            val raw = bindGameText(e.name, game, stats)
                ?: when (e.name) { "systemInfo" -> "$total jogos disponíveis"; else -> e.props["text"]?.let(bind) }
                ?: return
            if (raw.isBlank()) return
            val r = e.rect(W, H, defSize = 0.3f to 0.05f)
            val fs = ((e.f("fontSize") ?: 0.035f).coerceIn(0.005f, 0.3f)) * H.value
            val align = when (e.props["alignment"] ?: e.props["horizontalAlignment"]) { "center" -> TextAlign.Center; "right" -> TextAlign.End; else -> TextAlign.Start }
            val up = e.props["forceUppercase"].let { it == "true" || it == "1" }
            val line = (e.f("lineSpacing") ?: 1.3f).coerceIn(0.8f, 3f)
            val multi = e.name == "md_description" || r.h.value > fs * 2.2f
            val bg = esColor(e.props["backgroundColor"])
            Box(
                Modifier.offset(r.x, r.y).size(r.w, r.h).then(if (bg != null && bg.alpha > 0f) Modifier.background(bg) else Modifier),
                contentAlignment = when (e.props["verticalAlignment"]) { "center" -> Alignment.CenterStart; "bottom" -> Alignment.BottomStart; else -> Alignment.TopStart },
            ) {
                Text(
                    if (up) raw.uppercase() else raw, color = esColor(e.props["color"]) ?: Color.White,
                    fontSize = fs.sp, lineHeight = (fs * line).sp, fontFamily = esFont(e.props["fontPath"]),
                    textAlign = align, maxLines = if (multi) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        "textlist", "carousel" -> special(e, e.rect(W, H, defPos = 0f to 0.15f, defSize = 0.5f to 0.7f))
        "helpsystem" -> {
            val pos = e.f2("pos")
            Box(Modifier.offset(0.dp, if (pos != null) H * pos.second - 18.dp else H - 34.dp).width(W)) {
                ButtonBar("A", "Abrir", "B", "Voltar", "Y", "Favorito", "Options", "Menu")
            }
        }
        else -> Unit
    }
}

/** Estado do tema: carregando, pronto ou com erro (aí o app mostra o tema Arcadia no lugar). */
private sealed interface EsLoad {
    data object Loading : EsLoad
    data class Ok(val model: EsThemeModel) : EsLoad
    data class Failed(val why: String) : EsLoad
}

@Composable
private fun rememberEsLoad(dir: File, esSys: String, name: String): EsLoad {
    val m by produceState<EsLoad>(EsLoad.Loading, dir, esSys) {
        value = withContext(Dispatchers.IO) {
            runCatching { EsThemeParser.load(dir, esSys, name, name) }
                .fold({ EsLoad.Ok(it) }, { EsLoad.Failed(it.message ?: it.javaClass.simpleName) })
        }
    }
    return m
}

@Composable
private fun rememberEsModel(dir: File, esSys: String, name: String): EsThemeModel? =
    (rememberEsLoad(dir, esSys, name) as? EsLoad.Ok)?.model

@Composable
private fun EsLoadingBox(text: String) {
    var secs by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); secs++ } }
    Box(Modifier.fillMaxSize().background(Color(0xFF0C0C14)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$text ${if (secs > 0) "(${secs}s)" else ""}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Temas grandes demoram um pouco só na primeira vez.", color = Color(0xFF9090A4), fontSize = 13.sp)
        }
    }
}

// ---------------------------------------------------------------- tela de consoles do tema

@Composable
fun EsSystemScreen(state: AppState) {
    val dir = state.esThemeDir?.let { File(it) }?.takeIf { it.isFile && it.name.endsWith(".zip") }
    if (dir == null) { EsThemeStoreScreen(state); return }
    val entries = state.menuEntries()
    if (entries.isEmpty()) { HomeScreen(state); return }
    var index by remember { mutableIntStateOf(state.hsMenuIndex.coerceIn(0, entries.lastIndex)) }
    val e = entries[index]
    val esSys = EsThemeParser.esSystem(Systems.byId(e.id), e.id)
    val load = rememberEsLoad(dir, esSys, e.name)
    val model = (load as? EsLoad.Ok)?.model
    val games = remember(e.id, state.library, state.favorites) { state.gamesFor(e.id) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); runCatching { focus.requestFocus() } }
    LaunchedEffect(Unit) { state.esGuard(true); delay(8000); state.esGuard(false) }
    var event by remember { mutableStateOf("open") }
    fun set(i: Int) {
        event = if (i > index) "activateNext" else "activatePrev"
        index = ((i % entries.size) + entries.size) % entries.size; state.hsMenuIndex = index
    }
    val view = model?.view("system")
    // Logos de todos os consoles lidos em segundo plano (ler o tema na tela travava o app).
    val logos by produceState(emptyMap<String, File?>(), dir, entries.size) {
        value = withContext(Dispatchers.IO) { entries.associate { it.id to logoFor(dir, it) } }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable()
            .onKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (ev.key) {
                    Key.DirectionRight, Key.DirectionDown, Key.ButtonR1 -> { set(index + 1); true }
                    Key.DirectionLeft, Key.DirectionUp, Key.ButtonL1 -> { set(index - 1); true }
                    Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { state.open(Screen.System(e.id)); true }
                    Key.Menu, Key.ButtonStart -> { state.open(Screen.Settings); true }
                    else -> false
                }
            },
    ) {
        if (view == null) {
            when (load) {
                EsLoad.Loading -> EsLoadingBox("Carregando o tema…")
                is EsLoad.Failed -> Box(Modifier.fillMaxSize()) {
                    SystemCarouselScreen(state)
                    Text("O tema não abriu: ${load.why}", color = Color(0xFFFFB86B), fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).background(Color(0xCC000000)).padding(8.dp))
                }
                is EsLoad.Ok -> SystemCarouselScreen(state)   // o tema não tem tela de consoles
            }
            return@Box
        }
        EsCanvas(dir, view.values.filter { it.name != "logo" }, state.esStats(), null, state.library.systemLogos[e.id], e.name, games.size, event, index) { el, r ->
            if (el.type != "carousel") return@EsCanvas
            val vertical = (el.props["type"] ?: "horizontal").startsWith("vertical")
            val count = (el.f("maxLogoCount") ?: 3f).toInt().coerceIn(1, 9)
            val bg = esColor(el.props["color"])
            val ls = el.f2("logoSize")?.takeIf { it.first <= 1f && it.second <= 1f } ?: (0.25f to 0.155f)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val W = maxWidth; val H = maxHeight
                Box(Modifier.offset(r.x, r.y).size(r.w, r.h).then(if (bg != null && bg.alpha > 0f) Modifier.background(bg) else Modifier))
                val lw = W * ls.first; val lh = H * ls.second
                val scale = el.f("logoScale") ?: 1.2f
                for (off in -(count / 2)..(count / 2)) {
                    val en = entries[((index + off) % entries.size + entries.size) % entries.size]
                    val logo = logos[en.id] ?: en.logo
                    val sel = off == 0
                    val cx = if (vertical) r.x + r.w / 2 else r.x + r.w / 2 + (r.w / count) * off
                    val cy = if (vertical) r.y + r.h / 2 + (r.h / count) * off else r.y + r.h / 2
                    Box(
                        Modifier.offset(cx - lw / 2, cy - lh / 2).size(lw, lh)
                            .graphicsLayer { val s = if (sel) scale else 1f; scaleX = s; scaleY = s; alpha = if (sel) 1f else 0.5f },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (logo != null) AsyncImage(logo, en.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        else Text(en.name, color = Color.White, fontSize = (lh.value * 0.3f).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** Logo do sistema pelo tema (elemento "logo" com ${system.theme}), senão o do HyperSpin. */
private fun logoFor(dir: File, en: AppState.MenuEntry): File? = runCatching {
    val esSys = EsThemeParser.esSystem(Systems.byId(en.id), en.id)
    val m = runCatching { EsThemeParser.load(dir, esSys, en.name, en.name) }.getOrNull()
    m?.view("system")?.get("logo")?.paths?.firstOrNull()?.let { EsThemeStore.asset(dir, it) } ?: en.logo
}.getOrNull()

// ---------------------------------------------------------------- lista de jogos do tema

@Composable
fun EsGamesScreen(state: AppState, systemId: String) {
    val dir = state.esThemeDir?.let { File(it) }?.takeIf { it.isFile && it.name.endsWith(".zip") }
    if (dir == null) { ListGamesScreen(state, systemId); return }
    val games = remember(systemId, state.library, state.favorites, state.statsVersion) { state.gamesFor(systemId) }
    if (games.isEmpty()) { CenterMessage("Nenhum jogo aqui ainda", "Volte e escolha outro console."); return }
    val entry = state.menuEntries().firstOrNull { it.id == systemId }
    val esSys = EsThemeParser.esSystem(Systems.byId(systemId), systemId)
    val load = rememberEsLoad(dir, esSys, entry?.name ?: systemId)
    val model = (load as? EsLoad.Ok)?.model
    var index by remember(systemId) { mutableIntStateOf((state.hsGameIndex[systemId] ?: 0).coerceIn(0, games.lastIndex)) }
    val g = games[index.coerceIn(0, games.lastIndex)]
    val focus = remember { FocusRequester() }
    LaunchedEffect(systemId) { delay(60); runCatching { focus.requestFocus() } }
    LaunchedEffect(systemId) { state.esGuard(true); delay(8000); state.esGuard(false) }
    var event by remember(systemId) { mutableStateOf("open") }
    fun set(i: Int) {
        val n = i.coerceIn(0, games.lastIndex)
        if (n != index) event = if (n > index) "activateNext" else "activatePrev"
        index = n; state.hsGameIndex[systemId] = index
    }
    val view = model?.let { if (games.any { it.video != null }) it.view("video", "detailed", "basic") else it.view("detailed", "video", "basic") }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 4).coerceAtLeast(0))
    LaunchedEffect(index) {
        val first = listState.firstVisibleItemIndex; val visible = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(5)
        if (index < first + 1 || index > first + visible - 2) listState.scrollToItem((index - visible / 2).coerceAtLeast(0))
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable()
            .onKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (ev.key) {
                    Key.DirectionDown -> { set(index + 1); true }
                    Key.DirectionUp -> { set(index - 1); true }
                    Key.DirectionRight -> { set(index + 10); true }
                    Key.DirectionLeft -> { set(index - 10); true }
                    Key.ButtonA, Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> { state.play(g); true }
                    else -> themeGameKeys(ev.key, state, systemId, games, index) { set(it) }
                }
            },
    ) {
        if (view == null) {
            if (load == EsLoad.Loading) EsLoadingBox("Carregando o tema…") else ListGamesScreen(state, systemId)
            return@Box
        }
        LaunchedEffect(g.id, g.cover) { if (g.cover == null) state.requestCover(g) }
        EsCanvas(dir, view.values, state.esStats(), g, entry?.logo, entry?.name ?: "", games.size, event, index) { el, r ->
            if (el.type != "textlist") return@EsCanvas
            val fs = (el.f("fontSize") ?: 0.03f).coerceIn(0.005f, 0.2f)
            val line = (el.f("lineSpacing") ?: 1.5f).coerceIn(0.8f, 3f)
            val font = esFont(el.props["fontPath"])
            val primary = esColor(el.props["primaryColor"]) ?: Color(0xFFDDDDDD)
            val selColor = esColor(el.props["selectedColor"]) ?: Color.White
            val selBg = esColor(el.props["selectorColor"]) ?: Color(0xFF2A6DD8)
            val align = when (el.props["alignment"] ?: el.props["horizontalAlignment"]) { "center" -> TextAlign.Center; "right" -> TextAlign.End; else -> TextAlign.Start }
            val margin = el.f("horizontalMargin") ?: 0.01f
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val H = maxHeight; val W = maxWidth
                val rowH = H * fs * line
                LazyColumn(state = listState, modifier = Modifier.offset(r.x, r.y).size(r.w, r.h)) {
                    itemsIndexed(games, key = { _, it -> it.id }) { i, item ->
                        val sel = i == index
                        Box(Modifier.fillMaxWidth().height(rowH).then(if (sel) Modifier.background(selBg) else Modifier).padding(horizontal = W * margin), contentAlignment = Alignment.CenterStart) {
                            Text(
                                (if (item.id in state.favorites) "★ " else "") + item.title,
                                color = if (sel) selColor else primary, fontSize = (fs * H.value).sp, fontFamily = font,
                                textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- loja de temas

@Composable
fun EsThemeStoreScreen(state: AppState) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(120); runCatching { first.requestFocus() } }
    val dl = state.esDownload
    var focusedIdx by remember { mutableIntStateOf(0) }
    val where by produceState("…", state.esVersion) { value = withContext(Dispatchers.IO) { runCatching { EsThemeStore.locationLabel }.getOrDefault("") } }
    // Quais temas já estão baixados: lido em segundo plano (o HD pode ser lento).
    val installedMap by produceState(emptyMap<String, File>(), state.esVersion) {
        value = withContext(Dispatchers.IO) {
            EsThemeStore.ALL.mapNotNull { t -> runCatching { EsThemeStore.installedDir(t) }.getOrNull()?.let { t.name to it } }.toMap()
        }
    }
    val sel = EsThemeStore.ALL[focusedIdx.coerceIn(0, EsThemeStore.ALL.lastIndex)]
    Column(Modifier.fillMaxSize().background(Color(0xFF0C0C14))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Temas do Batocera", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("${EsThemeStore.ALL.size} temas · A baixa e usa · Y apaga · os temas ficam $where", color = if (where.contains("memória")) Color(0xFFFFB86B) else Color(0xFFB4B4C4), fontSize = 13.sp)
            }
            if (dl != null) Text("Baixando ${dl.first}: ${(dl.second * 100).toInt()}%", color = ArcadiaColors.AccentLight, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            LazyColumn(Modifier.width(430.dp).fillMaxHeight(), contentPadding = PaddingValues(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(EsThemeStore.ALL) { i, t ->
                    val installed = installedMap[t.name]
                    val active = installed != null && state.esThemeDir == installed.absolutePath && state.uiTheme == UiTheme.ES
                    FocusBox(
                        Modifier.fillMaxWidth().height(50.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                            .onKeyEvent { ev -> if (ev.type == KeyEventType.KeyDown && ev.key == Key.ButtonY && installed != null) { state.esDelete(t); true } else false },
                        focusedScale = 1.02f, onFocused = { focusedIdx = i }, onClick = { state.esUse(t) },
                    ) { focused ->
                        Row(
                            Modifier.fillMaxSize().background(if (focused) Color(0xFF2A2A40) else Color(0x14FFFFFF), RoundedCornerShape(10.dp)).padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(t.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when { dl?.first == t.name -> "${(dl.second * 100).toInt()}%"; active -> "✓ Em uso"; installed != null -> "Baixado"; else -> "" },
                                color = if (active) Color(0xFFD6B46E) else Color(0xFFB0B0C4), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A1A26)), contentAlignment = Alignment.Center) {
                    Text("Carregando prévia…", color = Color(0xFF7A7A90), fontSize = 14.sp)
                    AsyncImage(sel.preview, sel.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Text(sel.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                val inst = installedMap[sel.name]
                Text(
                    if (inst != null) "Já baixado — aperte A para usar" else "Aperte A para baixar e usar",
                    color = ArcadiaColors.AccentLight, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
                Text("Autor: github.com/${sel.repo}", color = Color(0xFF9090A4), fontSize = 13.sp)
            }
        }
    }
}
