package com.arcadiagames.tv.data

import org.junit.Test
import java.io.File

/** Abre temas do Batocera de verdade (baixados pelo CI) e mostra o que o leitor entendeu e quanto demorou. */
class EsThemeTest {
    @Test
    fun parseRealThemes() {
        val dir = File(System.getenv("ES_THEMES_DIR") ?: return)
        EsThemeStore.cacheDir = File(dir, "cache")
        val systems = listOf("mame", "neogeo", "snes", "nes", "megadrive", "psx", "favorites")
        dir.listFiles { f -> f.name.endsWith(".zip") }?.sortedBy { it.name }?.forEach { zip ->
            println("######## ${zip.name} (${zip.length() / 1_000_000} MB)")
            for (sys in systems) {
                val t0 = System.currentTimeMillis()
                try {
                    val m = EsThemeParser.load(zip, sys, sys.uppercase(), sys.uppercase())
                    val dt = System.currentTimeMillis() - t0
                    println("== $sys: $dt ms · views=" + m.views.mapValues { it.value.size })
                    println("   default=${m.defaultView} inherits=${m.inherits.entries.take(6)}")
                    val chosen = mapOf("system" to m.view("system"), "jogos" to m.view("video", "detailed", "basic"))
                    for ((vn, v) in chosen) {
                        if (v == null) { println("   [$vn] (nenhuma)"); continue }
                        val imgs = v.values.count { it.paths.isNotEmpty() }
                        println("   [$vn] ${v.size} elementos, $imgs imagens: " + v.values.take(30).joinToString { e ->
                            "${e.type}:${e.name}" + (if (e.paths.isNotEmpty()) "=img" else "") + (e.props["pos"]?.let { "@$it" } ?: "")
                        })
                    }
                    val logo = m.views["system"]?.get("logo")?.paths?.firstOrNull()
                    if (logo != null) println("   logo -> $logo -> " + EsThemeStore.asset(zip, logo)?.length())
                } catch (t: Throwable) {
                    println("== $sys FALHOU: $t"); t.printStackTrace(System.out)
                }
            }
        }
    }
}
