package com.arcadiagames.tv

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.arcadiagames.tv.data.CoreManager
import com.arcadiagames.tv.data.Systems
import com.arcadiagames.tv.game.GameActivity
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Teste de verdade num Android virtual: abre o jogo de teste (240p Test Suite, livre), aperta botões
 * como um controle e tira fotos antes e depois. Se o jogo responde, as fotos mudam.
 */
@RunWith(AndroidJUnit4::class)
class GameInputTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val out = File(ctx.filesDir, "teste").apply { mkdirs() }

    /** Fecha o jogo que ficou aberto de um teste anterior (senão o próximo start só traz ele de volta). */
    private fun killGame() {
        press(KeyEvent.KEYCODE_HOME); SystemClock.sleep(1500)
        repeat(3) {
            val pid = inst.uiAutomation.executeShellCommand("pidof com.arcadiagames.tv:game").use { pfd ->
                android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText().trim()
            }
            if (pid.isEmpty()) return
            // mesmo app (mesmo usuário do Android): pode fechar o próprio processo do jogo
            pid.split(" ").mapNotNull { it.toIntOrNull() }.forEach { android.os.Process.killProcess(it) }
            File(out, "fechar.txt").appendText("fechou pid $pid\n")
            SystemClock.sleep(1500)
        }
    }

    private fun shot(name: String): Bitmap? {
        val b = inst.uiAutomation.takeScreenshot() ?: return null
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }

    private fun diff(a: Bitmap?, b: Bitmap?): Int {
        if (a == null || b == null) return -1
        var n = 0
        for (y in 0 until a.height step 8) for (x in 0 until a.width step 8) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }

    /** Aperta um botão como um controle de jogo (fonte gamepad, sem número de controle — como no Shield). */
    private fun press(code: Int, holdMs: Long = 180) {
        val t = SystemClock.uptimeMillis()
        val down = KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0, 0, -1, 0, 0, InputDevice.SOURCE_GAMEPAD)
        inst.uiAutomation.injectInputEvent(down, true)
        SystemClock.sleep(holdMs)
        val t2 = SystemClock.uptimeMillis()
        inst.uiAutomation.injectInputEvent(KeyEvent(t, t2, KeyEvent.ACTION_UP, code, 0, 0, -1, 0, 0, InputDevice.SOURCE_GAMEPAD), true)
        SystemClock.sleep(600)
    }

    /** MAME 2010 com um jogo de arcade liberado (Gridlee, distribuído de graça pelos donos): ficha + Start. */
    @Test
    fun mameCoinAndStart() {
        killGame()
        val log = StringBuilder()
        val rom = File(ctx.filesDir, "mame/gridlee.zip").apply { parentFile?.mkdirs() }
        inst.uiAutomation.executeShellCommand("cat /data/local/tmp/gridlee.zip").use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { i -> rom.outputStream().use { i.copyTo(it) } }
        }
        if (rom.length() < 1000) { File(out, "mame.txt").writeText("sem a ROM do Gridlee"); return }
        val mame = Systems.byId("arcade")!!.copy(id = "hs_mame_teste", name = "MAME", core = "mame2010", buildbot = true)
        val core = runBlocking { CoreManager(ctx).download(mame) {} }
        log.appendLine("núcleo MAME: ${core.length()} bytes")
        ctx.startActivity(
            android.content.Intent(ctx, GameActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("core", "mame2010").putExtra("buildbot", true).putExtra("fresh", true)
                .putExtra("system", "hs_mame_teste").putExtra("game_path", rom.absolutePath)
                .putExtra("original_path", rom.absolutePath).putExtra("title", "Gridlee"),
        )
        SystemClock.sleep(25_000)
        val a = shot("m1_abriu")
        press(KeyEvent.KEYCODE_BUTTON_A); SystemClock.sleep(1500)          // passa avisos do MAME, se houver
        press(KeyEvent.KEYCODE_DPAD_LEFT); press(KeyEvent.KEYCODE_DPAD_RIGHT)
        val b = shot("m2_avisos")
        press(KeyEvent.KEYCODE_BUTTON_SELECT, 250); SystemClock.sleep(1500)  // ficha
        val c = shot("m3_ficha")
        press(KeyEvent.KEYCODE_BUTTON_START, 250); SystemClock.sleep(4000)  // começar
        val d = shot("m4_start")
        log.appendLine("mudou depois do A: ${diff(a, b)} · ficha: ${diff(b, c)} · start: ${diff(c, d)} pontos")
        // sai (Home) e abre de novo "de onde parou": não pode fechar
        reopen(log, "hs_mame_teste", rom, "mame2010", true, "m5_reaberto")
        File(out, "mame.txt").writeText(log.toString())
        println(log)
    }

    private fun alive(): Boolean {
        val r = inst.uiAutomation.executeShellCommand("pidof com.arcadiagames.tv:game").use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText().trim()
        }
        return r.isNotEmpty()
    }

    private fun reopen(log: StringBuilder, sys: String, rom: File, core: String, buildbot: Boolean, shotName: String) {
        press(KeyEvent.KEYCODE_HOME); SystemClock.sleep(3000)
        ctx.startActivity(
            android.content.Intent(ctx, GameActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("core", core).putExtra("buildbot", buildbot).putExtra("fresh", false)
                .putExtra("system", sys).putExtra("game_path", rom.absolutePath)
                .putExtra("original_path", rom.absolutePath).putExtra("title", "reaberto"),
        )
        SystemClock.sleep(20_000)
        shot(shotName)
        log.appendLine("reabriu de onde parou e continua aberto: ${alive()}")
    }

    /** Sair do jogo pelo menu tem que voltar para a tela do Arcadia (e não fechar o app): NES e MAME. */
    @Test
    fun quitReturnsToApp() {
        val log = StringBuilder()
        val rom = File(ctx.filesDir, "240pee_sair.nes")
        inst.uiAutomation.executeShellCommand("cat /data/local/tmp/240pee.nes").use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { i -> rom.outputStream().use { i.copyTo(it) } }
        }
        runBlocking { CoreManager(ctx).download(Systems.byId("nes")!!) {} }
        val mrom = File(ctx.filesDir, "mame_sair/gridlee.zip").apply { parentFile?.mkdirs() }
        inst.uiAutomation.executeShellCommand("cat /data/local/tmp/gridlee.zip").use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { i -> mrom.outputStream().use { i.copyTo(it) } }
        }
        val mame = Systems.byId("arcade")!!.copy(id = "hs_mame_sair", name = "MAME", core = "mame2010", buildbot = true)
        runBlocking { CoreManager(ctx).download(mame) {} }
        killGame()
        val main = inst.startActivitySync(
            android.content.Intent(ctx, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        SystemClock.sleep(6000)
        shot("q0_arcadia")
        for ((n, launch) in listOf(
            "nes" to { GameActivity.start(main, "nes", rom.absolutePath, rom.absolutePath, "Teste sair", fresh = true) },
            "mame" to {
                main.startActivity(
                    android.content.Intent(main, GameActivity::class.java)
                        .putExtra("core", "mame2010").putExtra("buildbot", true).putExtra("fresh", true)
                        .putExtra("system", "hs_mame_sair").putExtra("game_path", mrom.absolutePath)
                        .putExtra("original_path", mrom.absolutePath).putExtra("title", "Gridlee"),
                )
            },
        )) {
            inst.runOnMainSync { launch() }
            SystemClock.sleep(if (n == "mame") 25_000 else 14_000)
            shot("q1_${n}_jogo")
            press(KeyEvent.KEYCODE_BACK); SystemClock.sleep(3000)
            repeat(10) { press(KeyEvent.KEYCODE_DPAD_DOWN); SystemClock.sleep(350) }
            shot("q2_${n}_no_sair")
            press(KeyEvent.KEYCODE_DPAD_CENTER); SystemClock.sleep(6000)
            shot("q3_${n}_depois_de_sair")
            val top = inst.uiAutomation.executeShellCommand("dumpsys activity activities").use { pfd ->
                android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readLines()
            }.filter { it.contains("mResumedActivity") }.joinToString(" | ") { it.trim() }
            log.appendLine("$n: tela na frente depois de sair: $top")
            log.appendLine("$n: voltou para o Arcadia: ${top.contains("MainActivity")}")
        }
        File(out, "sair.txt").writeText(log.toString())
    }

    @Test
    fun buttonsReachTheGame() {
        val log = StringBuilder()
        val rom = File(ctx.filesDir, "240pee.nes")
        // a ROM de teste foi posta em /data/local/tmp pelo CI: copia lendo pelo shell
        inst.uiAutomation.executeShellCommand("cat /data/local/tmp/240pee.nes").use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { i -> rom.outputStream().use { i.copyTo(it) } }
        }
        check(rom.length() > 1000) { "ROM de teste não foi copiada" }
        log.appendLine("rom: ${rom.length()} bytes")
        val nes = Systems.byId("nes")!!
        runBlocking { CoreManager(ctx).download(nes) {} }
        log.appendLine("núcleo: ${CoreManager(ctx).coreFile(nes)} ${CoreManager(ctx).coreFile(nes).length()} bytes")
        // 4:3 sem esticar: sobram faixas dos lados -> a moldura com a arte do jogo tem que aparecer
        killGame()
        com.arcadiagames.tv.game.GameSettings.setSize(ctx, "nes", com.arcadiagames.tv.game.ScreenSize.ORIGINAL)
        SystemClock.sleep(500)
        val cover = File(ctx.filesDir, "capa_teste.png")
        android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
            android.graphics.Canvas(b).apply {
                drawColor(0xFFC03050.toInt())
                drawText("CAPA DO JOGO", 30f, 200f, android.graphics.Paint().apply { color = -1; textSize = 34f; isFakeBoldText = true })
            }
            cover.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        // tema do HyperSpin falso: fundo + personagem (Artwork1) dentro de um zip, como no HD
        fun img(w: Int, h: Int, bg: Int, txt: String, f: File) {
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(b).apply {
                drawColor(bg)
                val p = android.graphics.Paint().apply { color = 0xFFFFD040.toInt(); isAntiAlias = true }
                drawCircle(w / 2f, h / 3f, w / 5f, p)
                drawRect(w * 0.3f, h * 0.45f, w * 0.7f, h * 0.9f, p)
                drawText(txt, 10f, h - 20f, android.graphics.Paint().apply { color = -1; textSize = w / 9f; isFakeBoldText = true })
            }
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val td = File(ctx.filesDir, "tema_teste").apply { deleteRecursively(); mkdirs() }
        img(1024, 768, 0xFF1A3A8A.toInt(), "FUNDO DO TEMA", File(td, "Background.png"))
        img(300, 500, 0xFF8A1A3A.toInt(), "PERSONAGEM", File(td, "Artwork1.png"))
        File(td, "Theme.xml").writeText("<Theme><artwork1 x=\"760\" y=\"520\"/></Theme>")
        val themeZip = File(ctx.filesDir, "tema_teste.zip")
        java.util.zip.ZipOutputStream(themeZip.outputStream()).use { z ->
            td.listFiles()!!.forEach { f -> z.putNextEntry(java.util.zip.ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        }
        GameActivity.start(ctx, "nes", rom.absolutePath, rom.absolutePath, "240p Test Suite", fresh = true,
            art = com.arcadiagames.tv.game.SideArtInfo("Jogo de teste", cover, null, "1990", "Estúdio", themeZip))
        SystemClock.sleep(16_000)
        val a = shot("1_abriu_com_moldura")
        press(KeyEvent.KEYCODE_BUTTON_A)          // passa a tela de abertura
        SystemClock.sleep(1500)
        val b = shot("2_depois_do_A")
        press(KeyEvent.KEYCODE_DPAD_DOWN); press(KeyEvent.KEYCODE_DPAD_DOWN); press(KeyEvent.KEYCODE_DPAD_DOWN)
        val c = shot("3_depois_de_descer_3x")
        press(KeyEvent.KEYCODE_BUTTON_A)          // entra no teste escolhido
        SystemClock.sleep(1500)
        val d = shot("4_depois_do_A_de_novo")
        press(KeyEvent.KEYCODE_BUTTON_START)
        SystemClock.sleep(1000)
        val e = shot("5_depois_do_start")
        log.appendLine("mudou depois do A: ${diff(a, b)} pontos")
        log.appendLine("mudou depois do direcional: ${diff(b, c)} pontos")
        log.appendLine("mudou depois do 2º A: ${diff(c, d)} pontos")
        log.appendLine("mudou depois do Start: ${diff(d, e)} pontos")
        reopen(log, "nes", rom, "fceumm", false, "6_reaberto")
        File(out, "resultado.txt").writeText(log.toString())
        println(log)
    }
}
