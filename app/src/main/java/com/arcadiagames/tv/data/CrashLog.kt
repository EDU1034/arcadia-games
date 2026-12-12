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
        val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "600", "-v", "brief"))
        val lines = p.inputStream.bufferedReader().readLines()
        val key = lines.filter { l ->
            l.contains("Fatal signal") || l.contains("FATAL") || l.contains("libretro", true) || l.contains("AndroidRuntime") ||
                l.contains("SIGSEGV") || l.contains("SIGABRT") || l.contains("Abort message") || l.contains("LibretroDroid", true) ||
                l.contains("lowmemorykiller", true) || l.contains("OutOfMemory")
        }
        (if (key.isNotEmpty()) key else lines).takeLast(25).joinToString("\n")
    }.getOrDefault("")

    /** Erro da última vez (e apaga), ou null. */
    fun take(c: Context): String? = runCatching {
        val f = file(c)
        if (!f.exists()) null else f.readText().also { f.delete() }
    }.getOrNull()

    /** Marca que um jogo vai abrir; se o app morrer no meio (erro no emulador), a próxima abertura avisa. */
    fun markGame(c: Context, title: String) = c.getSharedPreferences("crash", 0).edit().putString("game", title).commit()
    fun gameOk(c: Context) = c.getSharedPreferences("crash", 0).edit().remove("game").apply()
    fun takeGame(c: Context): String? {
        val p = c.getSharedPreferences("crash", 0); val g = p.getString("game", null)
        if (g != null) p.edit().remove("game").apply()
        return g
    }
}
