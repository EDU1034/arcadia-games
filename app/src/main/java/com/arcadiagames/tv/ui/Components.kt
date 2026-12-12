package com.arcadiagames.tv.ui

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.GameSystem
import kotlinx.coroutines.delay
import java.io.File

object ArcadiaColors {
    val Background = Color(0xFF0D0D12)
    val Surface = Color(0xFF1B1530)
    val SurfaceLight = Color(0xFF2A2148)
    val Accent = Color(0xFF7C6CF0)
    val AccentLight = Color(0xFFC9C6FF)
    val Text = Color(0xFFF2F2F5)
    val TextSecondary = Color(0xFFB8B8C4)
    val TextMuted = Color(0xFF8A8A98)
    val Chip = Color(0x24FFFFFF)
}

@Composable
fun ArcadiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = ArcadiaColors.Accent,
            background = ArcadiaColors.Background,
            surface = ArcadiaColors.Surface,
            onBackground = ArcadiaColors.Text,
            onSurface = ArcadiaColors.Text,
        ),
        content = content,
    )
}

/** Caixa focável com controle remoto/controle: borda e leve aumento quando em foco. */
@Composable
fun FocusBox(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(10.dp),
    focusedScale: Float = 1.06f,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) focusedScale else 1f, label = "focusScale")
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused?.invoke()
            }
            .border(3.dp, if (focused) ArcadiaColors.Accent else Color.Transparent, shape)
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        content(focused)
    }
}

@Composable
fun ActionButton(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    FocusBox(modifier = modifier, shape = RoundedCornerShape(8.dp), focusedScale = 1.04f, onClick = onClick) { focused ->
        val bg = when {
            focused -> Color.White
            primary -> Color(0xE6FFFFFF)
            else -> ArcadiaColors.Chip
        }
        val fg = if (focused || primary) ArcadiaColors.Background else Color.White
        Box(
            Modifier
                .background(bg)
                .padding(horizontal = 22.dp, vertical = 12.dp),
        ) {
            Text(label, color = fg, fontSize = 16.sp, fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

/** Símbolo da marca: um "A" com um botão de play no lugar do traço. */
@Composable
fun ArcadiaMark(size: Dp, color: Color = Color.White, playColor: Color = ArcadiaColors.Accent) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 64f
        val path = Path().apply {
            moveTo(8 * s, 58 * s)
            lineTo(32 * s, 6 * s)
            lineTo(56 * s, 58 * s)
        }
        drawPath(path, color, style = Stroke(width = 8 * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val play = Path().apply {
            moveTo(26 * s, 33 * s)
            lineTo(26 * s, 51 * s)
            lineTo(41 * s, 42 * s)
            close()
        }
        drawPath(play, playColor)
    }
}

@Composable
fun ArcadiaLogo(height: androidx.compose.ui.unit.Dp = 40.dp) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(com.arcadiagames.tv.R.drawable.logo_wordmark),
        contentDescription = "Arcadia Retro Games",
        modifier = Modifier.height(height),
        contentScale = ContentScale.Fit,
    )
}

/** Capa do jogo, ou um cartão com o nome quando ainda não há capa. */
@Composable
fun GameArt(game: Game, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val cover = game.cover
    val logo = game.logo
    if (cover != null) {
        AsyncImage(model = cover, contentDescription = game.title, contentScale = contentScale, modifier = modifier)
    } else if (logo != null) {
        Box(modifier.background(Color(game.system.color)).padding(12.dp), contentAlignment = Alignment.Center) {
            AsyncImage(model = logo, contentDescription = game.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    } else {
        Box(modifier.background(Color(game.system.color)), contentAlignment = Alignment.BottomStart) {
            Column(Modifier.padding(10.dp)) {
                Text(game.system.name.uppercase(), color = Color(0xB3FFFFFF), fontSize = 10.sp, letterSpacing = 1.sp)
                Text(
                    game.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Prévia do jogo: toca o vídeo (sem som, em loop) ou mostra a capa. */
@Composable
fun GamePreview(game: Game?, modifier: Modifier = Modifier) {
    Box(modifier.background(ArcadiaColors.SurfaceLight)) {
        val video = game?.video
        when {
            game == null -> Unit
            video != null -> VideoPreview(video, Modifier.fillMaxSize())
            else -> GameArt(game, Modifier.fillMaxSize())
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPreview(file: File, modifier: Modifier = Modifier, fill: Boolean = false, sound: Boolean = false) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            // Prévia grande (com som): realça nitidez e cor do vídeo pequeno.
            if (sound) runCatching { setVideoEffects(listOf(VideoSharpen())) }
            if (sound) setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
        }
    }
    // Para o vídeo (e o som) quando o jogo abre ou o app vai para o fundo.
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> player.pause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> if (player.mediaItemCount > 0) player.play()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); player.release() }
    }
    LaunchedEffect(file) {
        player.stop()
        player.volume = 0f
        delay(450)
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.prepare()
        player.playWhenReady = true
        if (sound) {
            // Som entra suave quando a roleta para no jogo.
            delay(250)
            for (i in 1..10) { player.volume = i / 10f; delay(40) }
        }
    }
    AndroidView(
        factory = { ctx ->
            (android.view.LayoutInflater.from(ctx).inflate(com.arcadiagames.tv.R.layout.texture_player, null) as PlayerView).apply {
                resizeMode = if (fill) AspectRatioFrameLayout.RESIZE_MODE_FILL else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                isFocusable = false
                isFocusableInTouchMode = false
                this.player = player
            }
        },
        modifier = modifier,
    )
}

@Composable
fun Chip(text: String) {
    Box(Modifier.background(ArcadiaColors.Chip, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(text, color = ArcadiaColors.Text, fontSize = 13.sp)
    }
}

/** Barra de comandos do controle no rodapé. */
@Composable
fun HintBar(vararg hints: Pair<String, String>) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(ArcadiaColors.Background)
            .padding(horizontal = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { (key, label) ->
            Row {
                Text(key, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(label, color = ArcadiaColors.TextMuted, fontSize = 13.sp)
            }
        }
    }
}

fun metaLine(system: GameSystem, game: Game?): String {
    val parts = mutableListOf(system.name.uppercase())
    game?.year?.let { parts.add(it) }
    game?.genre?.let { parts.add(it.uppercase()) }
    game?.players?.let { parts.add(if (it == "1") "1 JOGADOR" else "$it JOGADORES") }
    return parts.joinToString(" · ")
}

@Composable
fun CenterMessage(title: String, body: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxSize().padding(64.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ArcadiaMark(72.dp)
        Spacer(Modifier.height(20.dp))
        Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(body, color = ArcadiaColors.TextSecondary, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 24.sp)
        Spacer(Modifier.height(24.dp))
        actions()
    }
}

/** Título do jogo: o logo (wheel do HyperSpin) quando houver, senão o nome em texto. */
@Composable
fun GameTitle(game: Game, fontSize: androidx.compose.ui.unit.TextUnit, logoHeight: Dp, maxLines: Int = 2) {
    val logo = game.logo
    if (logo != null) {
        AsyncImage(
            model = logo,
            contentDescription = game.title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            modifier = Modifier.height(logoHeight).width(logoHeight * 3.6f),
        )
    } else {
        Text(game.title, color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Bold, maxLines = maxLines, overflow = TextOverflow.Ellipsis, lineHeight = fontSize * 1.1f)
    }
}
