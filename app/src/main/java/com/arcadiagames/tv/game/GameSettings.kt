package com.arcadiagames.tv.game

import android.content.Context
import android.view.KeyEvent
import com.swordfish.libretrodroid.ShaderConfig

/** Filtro de imagem. */
enum class VideoFilter(val label: String, val hint: String) {
    SHARP("Nítido HD", "Imagem limpa e definida em Full HD"),
    SHARP_HD("Nítido HD+ (alisado)", "Suaviza o serrilhado das bordas (mais pesado)"),
    PIXELS("Pixels originais", "Imagem crua, pixel por pixel"),
    SMOOTH("Suave", "Bordas mais macias"),
    CRT("TV antiga (CRT)", "Linhas de varredura de fliperama"),
    LCD("Portátil (LCD)", "Grade de tela de portátil");

    fun shader(): ShaderConfig = when (this) {
        SHARP -> ShaderConfig.Sharp
        SHARP_HD -> ShaderConfig.CUT3()
        PIXELS -> ShaderConfig.Default
        SMOOTH -> ShaderConfig.Default
        CRT -> ShaderConfig.CRT
        LCD -> ShaderConfig.LCD
    }
}

/** Tamanho da imagem na tela. */
enum class ScreenSize(val label: String, val hint: String) {
    FULL("Tela cheia (wide)", "Ocupa a TV inteira, sem faixas pretas e sem cortar a imagem"),
    ORIGINAL("Original 4:3", "Proporção do jogo, com faixas pretas dos lados");
}

/** Ações do jogo no padrão do controle de PS4 (as teclas do Android que cada botão do PS4 envia). */
enum class PadAction(val keyCode: Int, val label: String, val role: String) {
    CROSS(KeyEvent.KEYCODE_BUTTON_A, "✕  Cruz", "Botão 1 / pular / confirmar"),
    CIRCLE(KeyEvent.KEYCODE_BUTTON_B, "○  Círculo", "Botão 2"),
    SQUARE(KeyEvent.KEYCODE_BUTTON_X, "□  Quadrado", "Botão 3 / atirar"),
    TRIANGLE(KeyEvent.KEYCODE_BUTTON_Y, "△  Triângulo", "Botão 4"),
    L1(KeyEvent.KEYCODE_BUTTON_L1, "L1", "Botão 5"),
    R1(KeyEvent.KEYCODE_BUTTON_R1, "R1", "Botão 6"),
    L2(KeyEvent.KEYCODE_BUTTON_L2, "L2", "Botão 7"),
    R2(KeyEvent.KEYCODE_BUTTON_R2, "R2", "Botão 8"),
    SHARE(KeyEvent.KEYCODE_BUTTON_SELECT, "Share", "FICHA (crédito) / Select"),
    OPTIONS(KeyEvent.KEYCODE_BUTTON_START, "Options", "Start / começar"),
    L3(KeyEvent.KEYCODE_BUTTON_THUMBL, "L3", "Analógico esquerdo apertado"),
    R3(KeyEvent.KEYCODE_BUTTON_THUMBR, "R3", "Analógico direito apertado"),
}

object GameSettings {
    private fun prefs(c: Context) = c.getSharedPreferences("game_settings", 0)

    /** Emuladores de arcade que dá para trocar por jogo (cada um aceita romsets diferentes). */
    val ARCADE_CORES = listOf("fbneo", "mame2003_plus", "mame2010")
    fun coreLabel(core: String) = when (core) {
        "fbneo" -> "FinalBurn Neo"; "mame2003_plus" -> "MAME 2003-Plus"; "mame2010" -> "MAME 2010 (0.139)"; else -> core
    }
    /** Emulador escolhido para um jogo de arcade (ou null = o padrão do console). */
    fun coreFor(c: Context, gamePath: String): String? = prefs(c).getString("core:$gamePath", null)
    fun setCoreFor(c: Context, gamePath: String, core: String) = prefs(c).edit().putString("core:$gamePath", core).commit()

    /**
     * Proteção: marca o filtro antes de abrir o jogo e desmarca quando aparece a primeira imagem.
     * Se o app fechou no meio (filtro não funciona no aparelho), na próxima vez volta para o filtro simples.
     */
    fun beginLaunch(c: Context, systemId: String): VideoFilter {
        val p = prefs(c)
        val crashed = p.getString("launching", null)
        if (crashed != null) {
            // Fechou no meio: na próxima vez usa uma configuração mais leve (passo a passo).
            // Fechou no meio: na próxima vez abre no modo mais seguro (sem Ultra HD, filtro simples, sem o save automático).
            val e = p.edit().putBoolean("crash_fallback", true).putInt("hq2_level", 0)
            e.putString("filter_$crashed", VideoFilter.SMOOTH.name)
            e.apply()
        }
        val f = filter(c, systemId)
        p.edit().putString("launching", systemId).commit()
        return f
    }

    /** Atalhos R3 (acelerar) e L3 (voltar 5 s). Desligar para jogos que usam L3/R3. */
    fun hotkeys(c: Context) = prefs(c).getBoolean("hotkeys", true)
    fun setHotkeys(c: Context, on: Boolean) = prefs(c).edit().putBoolean("hotkeys", on).apply()

    fun launchOk(c: Context) = prefs(c).edit().remove("launching").apply()

    /** Qualidade do quadro na tela cheia: 2 = 2x (máxima), 1 = 1x, 0 = sem quadro fixo. */
    fun hqLevel(c: Context): Int = prefs(c).getInt("hq2_level", 1)
    fun setHqLevel(c: Context, level: Int) = prefs(c).edit().putInt("hq2_level", level).apply()

    /** Depois de um fechamento inesperado, abre o jogo do começo uma vez (sem o save que pode estar ruim). */
    fun consumeCrashFallback(c: Context): Boolean {
        val p = prefs(c); val v = p.getBoolean("crash_fallback", false)
        if (v) p.edit().remove("crash_fallback").apply()
        return v
    }

    fun filter(c: Context, systemId: String): VideoFilter =
        runCatching { VideoFilter.valueOf(prefs(c).getString("filter_$systemId", null) ?: prefs(c).getString("filter", null)!!) }
            .getOrDefault(VideoFilter.SHARP)

    fun setFilter(c: Context, systemId: String, f: VideoFilter) =
        prefs(c).edit().putString("filter_$systemId", f.name).putString("filter", f.name).apply()

    fun size(c: Context, systemId: String): ScreenSize =
        runCatching { ScreenSize.valueOf(prefs(c).getString("size_$systemId", null)!!) }.getOrDefault(ScreenSize.FULL)

    fun setSize(c: Context, systemId: String, s: ScreenSize) = prefs(c).edit().putString("size_$systemId", s.name).apply()

    /** Botão físico -> ação (só o que foi trocado; o resto segue o padrão do PS4). */
    fun controlMap(c: Context): Map<Int, Int> {
        val p = prefs(c)
        return PadAction.entries.mapNotNull { a ->
            val physical = p.getInt("key_${a.name}", -1)
            if (physical > 0 && physical != a.keyCode) physical to a.keyCode else null
        }.toMap()
    }

    fun physicalFor(c: Context, a: PadAction): Int = prefs(c).getInt("key_${a.name}", -1).takeIf { it > 0 } ?: a.keyCode

    fun assign(c: Context, a: PadAction, physical: Int) {
        val e = prefs(c).edit()
        // O botão físico só pode fazer uma coisa: tira de outra ação que estava com ele.
        PadAction.entries.filter { it != a && physicalFor(c, it) == physical }.forEach { e.remove("key_${it.name}") }
        e.putInt("key_${a.name}", physical).apply()
    }

    fun resetControls(c: Context) {
        val e = prefs(c).edit(); PadAction.entries.forEach { e.remove("key_${it.name}") }; e.apply()
    }

    fun keyName(code: Int): String = when (code) {
        KeyEvent.KEYCODE_BUTTON_A -> "✕"
        KeyEvent.KEYCODE_BUTTON_B -> "○"
        KeyEvent.KEYCODE_BUTTON_X -> "□"
        KeyEvent.KEYCODE_BUTTON_Y -> "△"
        KeyEvent.KEYCODE_BUTTON_SELECT -> "Share"
        KeyEvent.KEYCODE_BUTTON_START -> "Options"
        KeyEvent.KEYCODE_MENU -> "Options (Menu)"
        KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
        KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
        else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").removePrefix("BUTTON_").replace('_', ' ')
    }
}
