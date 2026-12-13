package com.arcadiagames.tv.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil.Coil
import coil.ImageLoader
import com.arcadiagames.tv.data.Game
import com.arcadiagames.tv.data.GameSystem
import com.arcadiagames.tv.data.Library
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Desenha os 5 temas novos com jogos de teste, aperta botões e tira fotos (antes de mandar o APK). */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp")
class NewThemesRenderTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val limite: org.junit.rules.Timeout = org.junit.rules.Timeout.seconds(240)

    private fun png(f: File, w: Int, h: Int, color: Int, text: String) {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(color)
        val p = Paint().apply { this.color = android.graphics.Color.WHITE; textSize = h / 9f; isAntiAlias = true; isFakeBoldText = true }
        c.drawText(text, w * 0.08f, h * 0.55f, p)
        f.parentFile?.mkdirs(); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderNewThemes() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dir = File(ctx.cacheDir, "fake").apply { mkdirs() }
        val out = File("build/shots").apply { mkdirs() }
        Coil.setImageLoader(ImageLoader.Builder(ctx).dispatcher(Dispatchers.Unconfined).build())
        val snes = GameSystem("snes", "Super Nintendo", "Nintendo", 1990, "16-BIT", setOf("sfc"), "snes9x", 0xFF000000)
        // tema do HyperSpin de mentira: fundo + 1 arte + lugar do vídeo
        val themeDir = File(dir, "th").apply { mkdirs() }
        png(File(themeDir, "Background.png"), 1024, 768, 0xFF3A6AD8.toInt(), "FUNDO DO TEMA")
        png(File(themeDir, "Artwork1.png"), 400, 300, 0xFFE0A020.toInt(), "ARTE")
        File(themeDir, "Theme.xml").writeText("<Theme><artwork1 x=\"760\" y=\"520\"/><video x=\"340\" y=\"360\" w=\"480\" h=\"360\" bsize=\"6\"/></Theme>")
        val themeZip = File(dir, "jogo.zip")
        ZipOutputStream(themeZip.outputStream()).use { z ->
            themeDir.listFiles()!!.forEach { f -> z.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
        val colors = listOf(0xFFB03030, 0xFF308030, 0xFF3050B0, 0xFF9030A0, 0xFFB07020, 0xFF208090, 0xFF606060, 0xFFA03060)
        val games = (0 until 8).map { i ->
            val cover = File(dir, "capa$i.png"); png(cover, 300, 400, colors[i].toInt(), "JOGO ${i + 1}")
            Game(
                snes, File(dir, "Jogo de Teste $i (USA).sfc").apply { writeText("x") }, "Jogo de Teste ${i + 1}",
                "Uma sinopse de teste bem comprida para ver se a caixa quebra as linhas direito e não passa por cima de nada na tela do tema.",
                "199$i", if (i % 2 == 0) "Plataforma" else "Ação", "2", "Estúdio ${i % 3}", cover, null, null, themeZip,
            )
        }
        val state = AppState(ctx, CoroutineScope(SupervisorJob() + Dispatchers.Main))
        state.setLibraryForTest(Library(mapOf("snes" to games)))
        val dat = buildString {
            (0 until 4).forEach { append("game (\n\tname \"Jogo de Teste $it (USA)\"\n)\n") }
            (1..14).forEach { append("game (\n\tname \"Outro Jogo $it (USA)\"\n)\n") }
            append("game (\n\tname \"Outro Jogo 1 (Japan)\"\n)\ngame (\n\tname \"Outro Jogo 2 (USA) (Beta)\"\n)\n")
        }
        val parsed = com.arcadiagames.tv.data.Catalog.parse(dat)
        check(parsed.size == 18) { "catálogo leu ${parsed.size} jogos" }
        com.arcadiagames.tv.data.Catalog.offline = true
        com.arcadiagames.tv.data.Catalog.preloadForTest("Nintendo - Super Nintendo Entertainment System", parsed)
        var which by mutableStateOf("")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize()) {
                when (which) {
                    "fliperama" -> FliperamaScreen(state, "snes")
                    "neon84" -> Neon84Screen(state, "snes")
                    "galeria3d" -> Galeria3DScreen(state, "snes")
                    "cinema" -> CinemaScreen(state, "snes")
                    "streaming" -> StreamingDetalhadoScreen(state, "snes")
                    "inicio" -> HomeScreen(state)
                    "catalogo" -> CatalogScreen(state, "snes")
                    else -> Unit
                }
            }
        }
        fun settle(ms: Long) { var l = ms; while (l > 0) { compose.mainClock.advanceTimeBy(100); l -= 100; Thread.sleep(25) } }
        for ((name, keys) in listOf(
            "fliperama" to listOf(Key.DirectionDown, Key.DirectionDown),
            "neon84" to listOf(Key.DirectionRight, Key.DirectionRight),
            "galeria3d" to listOf(Key.DirectionRight, Key.DirectionRight),
            "cinema" to listOf(Key.DirectionRight),
            "streaming" to listOf(Key.DirectionRight, Key.DirectionDown),
            "inicio" to listOf(Key.DirectionRight, Key.DirectionRight),
            "catalogo" to listOf(Key.DirectionDown, Key.DirectionRight, Key.DirectionRight),
        )) {
            which = name
            println("tema novo começando: $name")
            settle(1500)
            println("tema novo assentou: $name")
            compose.onRoot().captureRoboImage(File(out, "novo_${name}_1.png").path)
            for (k in keys) { runCatching { compose.onRoot().performKeyInput { pressKey(k) } }; settle(600) }
            compose.onRoot().captureRoboImage(File(out, "novo_${name}_2_depois_dos_botoes.png").path)
            println("tema novo ok: $name")
        }
    }
}
