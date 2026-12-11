package com.arcadiagames.tv.ui

import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.arcadiagames.tv.R
import kotlinx.coroutines.delay

/** Vídeos dos jogos da biblioteca usados no mosaico da abertura (um por console, sorteados). */
object IntroWall {
    private const val PREFS = "intro_wall"

    fun save(context: android.content.Context, lib: com.arcadiagames.tv.data.Library) {
        val picks = lib.bySystem.values.mapNotNull { games -> games.filter { it.video != null }.shuffled().firstOrNull()?.video }
            .shuffled().take(12)
            .ifEmpty { return }
        context.getSharedPreferences(PREFS, 0).edit().putString("videos", picks.joinToString("\n") { it.absolutePath }).apply()
    }

    fun load(context: android.content.Context, count: Int): List<java.io.File> =
        context.getSharedPreferences(PREFS, 0).getString("videos", null).orEmpty().split('\n')
            .filter { it.isNotBlank() }.map { java.io.File(it) }.filter { it.isFile }.shuffled().take(count)
}

/** Abertura: mosaico com vídeos dos jogos do HD e depois o logo. Qualquer botão pula. */
@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val wall = remember { IntroWall.load(context, 6) }
    var showWall by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(wall.size >= 3) }
    if (showWall) {
        VideoWall(wall, onSkip = onFinished, onDone = { showWall = false })
    } else {
        LogoIntro(onFinished)
    }
}

/** Parede de vídeos inclinada, que se afasta e escurece antes do logo. */
@Composable
private fun VideoWall(videos: List<java.io.File>, onSkip: () -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        anim.animateTo(1f, androidx.compose.animation.core.tween(3600, easing = androidx.compose.animation.core.LinearEasing))
        onDone()
    }
    val t = anim.value
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(Color(0xFF07020F))
            .focusRequester(focus).focusable()
            .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown) { onSkip(); true } else false },
    ) {
        val cols = 3
        val tileW = maxWidth / 3.2f
        val tileH = tileW * 0.75f
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxSize().graphicsLayer {
                rotationX = 18f
                rotationZ = -8f
                val s = 1.35f - 0.35f * t
                scaleX = s; scaleY = s
                translationX = (1f - t) * 220f
                alpha = if (t < 0.12f) t / 0.12f else if (t > 0.82f) (1f - t) / 0.18f else 1f
                cameraDistance = 14f * density
            },
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            videos.chunked(cols).forEach { row ->
                androidx.compose.foundation.layout.Row {
                    row.forEach { f ->
                        Box(
                            Modifier.padding(10.dp).size(tileW, tileH)
                                .border(2.dp, Color(0xFFFF3CC8), androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                        ) { WallTile(f) }
                    }
                }
            }
        }
        // véu roxo para combinar com o logo
        Box(Modifier.fillMaxSize().background(Color(0xFF2A0A4A).copy(alpha = 0.25f + 0.5f * t)))
    }
}

@Composable
private fun WallTile(file: java.io.File) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            seekTo(4000)
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }
    AndroidView(
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.texture_player, null) as PlayerView).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                this.player = player
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Vídeo do logo (sol, grade e cromado). */
@Composable
private fun LogoIntro(onFinished: () -> Unit) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val done = remember { booleanArrayOf(false) }
    fun finish() {
        if (!done[0]) { done[0] = true; onFinished() }
    }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(RawResourceDataSource.buildRawResourceUri(R.raw.intro)))
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) finish() }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { finish() }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        delay(9000) // segurança: nunca fica preso na abertura
        finish()
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus).focusable()
            .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown) { finish(); true } else false },
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.texture_player, null) as PlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
