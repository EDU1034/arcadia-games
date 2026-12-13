package com.arcadiagames.tv.game

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

/** O que a moldura mostra: arte do jogo (capa), logo e ficha. */
data class SideArtInfo(val title: String, val cover: File?, val logo: File?, val year: String?, val company: String?, val theme: File? = null)

/** Imagens tiradas do tema do HyperSpin do jogo: fundo e a maior arte (personagem). */
data class ThemeImages(val background: File?, val art: File?)

/**
 * Mede as faixas pretas dos lados olhando a própria imagem do jogo (cópia da tela, sem mexer no emulador).
 * Devolve a largura de cada faixa em fração da tela (0 = sem faixa).
 */
object BarDetector {
    fun measure(view: SurfaceView, done: (left: Float, right: Float) -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 24 || view.width <= 0 || view.height <= 0) return
        val w = 192; val h = 108
        val bmp = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return
        runCatching {
            PixelCopy.request(view, bmp, { result ->
                if (result != PixelCopy.SUCCESS) return@request
                fun dark(x: Int): Boolean {
                    for (y in 0 until h step 3) {
                        val c = bmp.getPixel(x, y)
                        val l = ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)
                        if (l > 36) return false
                    }
                    return true
                }
                var l = 0; while (l < w / 2 && dark(l)) l++
                var r = 0; while (r < w / 2 && dark(w - 1 - r)) r++
                // tela toda escura (cena preta do jogo) não conta como faixa
                if (l >= w / 2 - 2 || r >= w / 2 - 2) return@request
                // o jogo fica centralizado: as duas faixas são iguais. Usa a menor, para não cobrir
                // partes escuras do próprio jogo (cenário preto na borda).
                val m = minOf(l, r) / w.toFloat()
                done(m, m)
            }, Handler(Looper.getMainLooper()))
        }
    }
}

/** Painéis com a arte do jogo nas faixas pretas (jogos em pé ou 4:3 sem esticar). */
@Composable
fun SideArt(info: SideArtInfo, left: Float, right: Float) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val lw = maxWidth * left; val rw = maxWidth * right
        if (left > 0.06f) Box(Modifier.align(Alignment.CenterStart).width(lw).fillMaxHeight()) { Panel(info, lw, isLeft = true) }
        if (right > 0.06f) Box(Modifier.align(Alignment.CenterEnd).width(rw).fillMaxHeight()) { Panel(info, rw, isLeft = false) }
    }
}

@Composable
private fun Panel(info: SideArtInfo, width: Dp, isLeft: Boolean) {
    val context = LocalContext.current
    val images by androidx.compose.runtime.produceState(ThemeImages(null, null), info.theme) {
        value = info.theme?.let { z ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val t = com.arcadiagames.tv.data.HyperThemeLoader.load(context, z)
                    ThemeImages(t?.background, t?.artworks?.maxByOrNull { it.w * it.h }?.file)
                }.getOrNull()
            }
        } ?: ThemeImages(null, null)
    }
    val bgImage = images.background ?: info.cover
    val art = images.art ?: info.cover
    Box(Modifier.fillMaxSize().background(Color(0xFF07070E))) {
        // fundo: o fundo do tema do HyperSpin (ou a capa), bem desfocado
        if (bgImage != null) AsyncImage(
            ImageRequest.Builder(context).data(bgImage).size(40, 54).build(), null,
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High, modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().background(Color(0x9907070E)))
        // painel de vidro escuro com faixas neon
        Box(
            Modifier.fillMaxSize().padding(horizontal = width * 0.07f, vertical = 22.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xB30A0A12), Color(0x8C05050A))))
                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(22.dp)),
        ) {
            Row(Modifier.align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight().padding(vertical = 26.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(Color(0xFFFF4FC8), Color(0xFF00E6FF), Color(0xFFFFD25A)).let { if (isLeft) it else it.reversed() }.forEach {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(it.copy(alpha = 0.85f), RoundedCornerShape(2.dp)))
                }
            }
            Column(
                Modifier.fillMaxSize().padding(start = if (isLeft) 34.dp else 14.dp, end = if (isLeft) 14.dp else 34.dp, top = 24.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                if (isLeft) {
                    // a arte do jogo (capa)
                    if (art != null) AsyncImage(art, info.title, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)))
                    else Spacer(Modifier.weight(1f))
                    Text("ARCADIA", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 14.dp))
                } else {
                    if (info.logo != null) AsyncImage(info.logo, info.title, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(width * 0.5f))
                    else Text(info.title, color = Color(0xFFFFD25A), fontSize = if (width >= 170.dp) 22.sp else 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    listOfNotNull(info.company, info.year).joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Color(0xFFC8C8D8), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp), textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(28.dp))
                    // faixa estreita: só arte e nome (as dicas não cabem)
                    if (width >= 170.dp) listOf("Share" to "Ficha", "Options" to "Start", "PS" to "Menu").forEach { (k, v) ->
                        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.background(Color.White, RoundedCornerShape(7.dp)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Text(k, color = Color(0xFF14141E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("  $v", color = Color(0xFFEDEDF4), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
