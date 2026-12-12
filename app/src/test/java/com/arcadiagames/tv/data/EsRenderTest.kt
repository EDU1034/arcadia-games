package com.arcadiagames.tv.data

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.Coil
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import com.arcadiagames.tv.ui.EsCanvas
import com.arcadiagames.tv.ui.EsStats
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Desenha de verdade a tela de consoles e a lista de jogos de cada tema baixado pelo CI e salva fotos em
 * app/build/shots, em vários momentos da animação. As fotos são conferidas antes de mandar o APK.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-mdpi")
class EsRenderTest {
    @get:Rule val compose = createComposeRule()

    private val snes = GameSystem("snes", "Super Nintendo", "Nintendo", 1990, "16-bit", setOf("sfc"), "snes9x", 0xFF000000)

    @Test
    fun renderThemes() {
        val dir = File(System.getenv("ES_THEMES_DIR") ?: return)
        val out = File("build/shots").apply { mkdirs() }
        EsThemeStore.cacheDir = File(dir, "cache-render")
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Coil.setImageLoader(
            ImageLoader.Builder(ctx).components { add(SvgDecoder.Factory()) }
                .dispatcher(Dispatchers.Unconfined).build(),
        )
        val zips = dir.listFiles { f -> f.name.endsWith(".zip") }?.sortedBy { it.name } ?: return
        var phase by androidx.compose.runtime.mutableStateOf(0)
        var current by androidx.compose.runtime.mutableStateOf<Triple<File, EsThemeModel, String>?>(null)
        val fakeGames = (1..12).map { n ->
            Game(snes, File("/x/jogo$n.sfc"), "Jogo de teste número $n", "Sinopse de teste do jogo $n. Um texto comprido para ver se a caixa da sinopse quebra as linhas direito e não passa por cima de outras coisas.", "1993", "Ação", "2", "Estúdio", null, null)
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
          Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
            val c = current
            if (c != null) {
                val (zip, model, kind) = c
                val view = if (kind == "system") model.view("system") else model.view("video", "detailed", "basic")
                if (view == null) {
                    Box(Modifier.fillMaxSize().background(Color.DarkGray)) { Text("SEM VIEW $kind", color = Color.White, fontSize = 30.sp) }
                } else {
                    EsCanvas(zip, view.values.filter { kind != "system" || it.name != "logo" }, EsStats(), if (kind == "system") null else fakeGames[3],
                        null, "Super Nintendo", 12, "open", phase) { el, r ->
                        if (el.type == "carousel") {
                            val logo = model.view("system")?.get("logo")?.paths?.firstOrNull()?.let { EsThemeStore.asset(zip, it) }
                            Box(Modifier.offset(r.x, r.y).size(r.w, r.h).background(Color(0x3300FF00))) {
                                if (logo != null) AsyncImage(logo, null, Modifier.fillMaxSize())
                            }
                        } else {
                            Column(Modifier.offset(r.x, r.y).size(r.w, r.h).background(Color(0x22FFFFFF))) {
                                fakeGames.forEach { g -> Text(g.title, color = if (g == fakeGames[3]) Color.Yellow else Color.White, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
          }
        }
        for (zip in zips) {
            for (sys in listOf("snes", "mame")) {
                val model = try { EsThemeParser.load(zip, sys, "Super Nintendo", "Super Nintendo") } catch (t: Throwable) { println("FALHOU $zip $t"); continue }
                for (kind in listOf("system", "jogos")) {
                    current = Triple(zip, model, kind); phase++
                    // momentos da animação: começo, meio e fim
                    for ((label, ms) in listOf("0000ms" to 0L, "0300ms" to 300L, "2500ms" to 2200L)) {
                        var left = ms
                        while (left > 0) { compose.mainClock.advanceTimeBy(100); left -= 100; Thread.sleep(20) }
                        repeat(15) { compose.mainClock.advanceTimeByFrame(); Thread.sleep(40) }
                        compose.onRoot().captureRoboImage(File(out, "${zip.nameWithoutExtension.take(24)}_${sys}_${kind}_$label.png").path)
                    }
                    println("foto: ${zip.name} $sys $kind")
                }
            }
        }
    }
}
