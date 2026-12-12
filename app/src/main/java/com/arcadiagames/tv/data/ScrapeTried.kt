package com.arcadiagames.tv.data

import android.content.Context
import java.io.File

/** Jogos que a busca automática já procurou (não repete a cada vez que liga; tenta de novo depois de 30 dias). */
object ScrapeTried {
    private const val DAYS = 30
    private fun file(c: Context) = File(c.filesDir, "scrape_tried.txt")
    private fun today() = System.currentTimeMillis() / 86_400_000L

    fun load(c: Context): Set<String> = runCatching {
        val now = today()
        file(c).takeIf { it.exists() }?.readLines()?.mapNotNull { line ->
            val i = line.lastIndexOf('\t')
            if (i <= 0) null else line.substring(0, i).takeIf { now - (line.substring(i + 1).toLongOrNull() ?: 0) < DAYS }
        }?.toSet()
    }.getOrNull() ?: emptySet()

    @Synchronized
    fun add(c: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        runCatching {
            val day = today()
            file(c).appendText(ids.joinToString("") { "$it\t$day\n" })
        }
    }
}
