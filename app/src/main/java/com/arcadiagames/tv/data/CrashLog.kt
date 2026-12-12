package com.arcadiagames.tv.data

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Guarda o erro que fechou o app, para mostrar na próxima abertura (e salvar em Arcadia/erro.txt). */
object CrashLog {
    private fun file(c: Context) = File(c.filesDir, "last_crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }

    private class Handler(val c: Context, val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                val text = "Arcadia ${Build.MODEL} Android ${Build.VERSION.RELEASE}\nThread: ${t.name}\n$sw"
                file(c).writeText(text)
                runCatching { File(ArcadiaPaths.root, "erro.txt").writeText(text) }
            }
            previous?.uncaughtException(t, e)
        }
    }

    /** Últimas linhas do registro do Android deste app (mostra erros do emulador, que não passam pelo Java). */
    fun logcatTail(): String = runCatching {
        fun read(vararg args: String) = runCatching {
            Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "brief") + args).inputStream.bufferedReader().readLines()
        }.getOrDefault(emptyList())
        val crash = read("-b", "crash")
        val main = read("-t", "3000")
        // Linhas que dizem por que fechou (sem as mensagens normais do MAME)
        val important = Regex("Fatal signal|SIGSEGV|SIGABRT|SIGBUS|Abort message|FATAL EXCEPTION|AndroidRuntime|backtrace|#0[0-9] pc|" +
            "OutOfMemory|lowmemory|Out of memory|GL error|EGL|libretrodroid|signal [0-9]+|Process .* has died|Killing", RegexOption.IGNORE_CASE)
        val key = (crash + main).filter { important.containsMatchIn(it) && !it.contains("Libretro Core") }
        val text = if (key.isNotEmpty()) key.takeLast(30) else main.filter { !it.contains("Libretro Core") }.takeLast(30)
        text.joinToString("\n")
    }.getOrDefault("")

    /** Erro da última vez (e apaga), ou null. */
    fun take(c: Context): String? = runCatching {
        val f = file(c)
        if (!f.exists()) null else f.readText().also { f.delete() }
    }.getOrNull()

    /** Marca que um jogo vai abrir; se o app morrer no meio (erro no emulador), a próxima abertura avisa. */
    private fun gameFile(c: Context) = File(c.filesDir, "game_running.txt")
    fun markGame(c: Context, title: String) = runCatching { gameFile(c).writeText(title + "\n" + android.os.Process.myPid()) }
    fun gameOk(c: Context) = runCatching { gameFile(c).delete() }
    /** Jogo que estava aberto e não terminou normalmente (se o processo do jogo já morreu). */
    fun takeGame(c: Context): String? = runCatching {
        val f = gameFile(c)
        if (!f.exists()) return null
        val lines = f.readLines()
        val pid = lines.getOrNull(1)?.toIntOrNull()
        // processo do jogo ainda vivo: não é queda
        if (pid != null && File("/proc/$pid").exists()) return null
        f.delete()
        lines.firstOrNull().orEmpty()
    }.getOrNull()
}
