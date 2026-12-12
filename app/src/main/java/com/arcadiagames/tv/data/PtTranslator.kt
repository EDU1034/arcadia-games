package com.arcadiagames.tv.data

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Traduz as sinopses (que vêm em inglês das bases grátis) para português, no próprio aparelho
 * (tradutor do Google ML Kit: baixa o idioma uma vez, ~30 MB, e depois funciona sem internet).
 * A tradução fica salva junto da sinopse, no HD ("desc_pt"), e não é refeita.
 */
object PtTranslator {
    private val translator by lazy {
        Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.PORTUGUESE)
                .build(),
        )
    }

    /** Baixa o idioma se precisar. Chamar fora da tela principal. */
    fun ready(): Boolean = runCatching {
        Tasks.await(translator.downloadModelIfNeeded(DownloadConditions.Builder().build()), 10, TimeUnit.MINUTES); true
    }.getOrDefault(false)

    /** Traduz um texto longo, parágrafo por parágrafo (cada pedaço até ~800 letras). */
    fun translate(text: String): String? = runCatching {
        // a linha de crédito fica como está
        val credit = Regex("\\n*\\(C\\)[^\\n]*$").find(text)?.value ?: ""
        val body = text.removeSuffix(credit)
        val out = body.split(Regex("\\n\\s*\\n")).joinToString("\n\n") { para ->
            chunks(para.replace(Regex("\\s+"), " ").trim()).joinToString(" ") { piece ->
                if (piece.isBlank()) piece else Tasks.await(translator.translate(piece), 60, TimeUnit.SECONDS)
            }
        }
        (out + credit).trim().takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun chunks(p: String, max: Int = 800): List<String> {
        if (p.length <= max) return listOf(p)
        val out = ArrayList<String>(); val cur = StringBuilder()
        for (s in p.split(Regex("(?<=[.!?])\\s+"))) {
            if (cur.length + s.length + 1 > max && cur.isNotEmpty()) { out.add(cur.toString()); cur.clear() }
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(s)
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun infoFile(game: Game) = File(ArcadiaPaths.media(game.system), "info/${game.file.nameWithoutExtension}.json")

    /** Precisa traduzir? (tem sinopse e ainda não tem a versão em português) */
    fun needs(game: Game): Boolean {
        val f = infoFile(game)
        val json = if (f.exists()) runCatching { JSONObject(f.readText()) }.getOrNull() else null
        if (json?.optString("desc_pt")?.isNotBlank() == true) return false
        return !(json?.optString("desc").isNullOrBlank()) || !game.description.isNullOrBlank()
    }

    /** Traduz e salva a sinopse deste jogo. */
    fun translateGame(game: Game): Boolean {
        val f = infoFile(game)
        val json = if (f.exists()) runCatching { JSONObject(f.readText()) }.getOrNull() ?: JSONObject() else JSONObject()
        if (json.optString("desc_pt").isNotBlank()) return false
        val src = json.optString("desc").ifBlank { game.description.orEmpty() }
        if (src.isBlank()) return false
        val pt = translate(src) ?: return false
        if (json.optString("desc").isBlank()) json.put("desc", src)
        json.put("desc_pt", pt)
        f.parentFile?.mkdirs()
        f.writeText(json.toString())
        return true
    }
}
