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
    COIN20(-2, "Inserir 20 fichas", "Coloca 20 créditos de uma vez"),
    MENU(-3, "Menu do Arcadia", "Pausa e abre o menu (salvar, imagem, sair)");

    /** É um botão do jogo (vai para o emulador) ou uma função do Arcadia. */
    val isGameButton: Boolean get() = keyCode > 0

    companion object {
        const val CODE_COIN20 = -2
        const val CODE_MENU = -3
    }
}

/** Os controles que o Arcadia configura separado (os dois podem ser usados ao mesmo tempo: jogador 1 e 2). */
enum class Pad(val id: String, val label: String) {
    PS4("ps4", "Controle PS4"),
    SHIELD("shield", "Controle NVIDIA Shield");

    /** Botão físico padrão de cada ação neste controle (0 = nenhum). */
    fun defaultFor(a: PadAction): Int = when (this) {
        PS4 -> when (a) {
            PadAction.COIN20 -> 0
            PadAction.MENU -> KeyEvent.KEYCODE_BUTTON_MODE
            else -> a.keyCode
        }
        SHIELD -> when (a) {
            PadAction.SHARE -> 0                       // o controle do Shield não tem Select
            PadAction.COIN20 -> 0
            PadAction.MENU -> KeyEvent.KEYCODE_BACK    // botão Voltar abre o menu
            else -> a.keyCode
        }
    }

    companion object {
        /** Qual controle mandou o botão (pela fabricante do aparelho). */
        fun of(device: android.view.InputDevice?): Pad {
            if (device == null) return PS4
            if (device.vendorId == 0x0955 || device.name.contains("NVIDIA", true) || device.name.contains("SHIELD", true)) return SHIELD
            return PS4
        }
    }
}

object GameSettings {
    private fun prefs(c: Context) = @Suppress("DEPRECATION") c.getSharedPreferences("game_settings", Context.MODE_MULTI_PROCESS)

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
            val e = p.edit().putBoolean("crash_fallback", true).putInt("hq2_level", 1)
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

    private fun keyOf(pad: Pad, a: PadAction) = "pad_${pad.id}_${a.name}"

    /** Botão físico usado para a ação neste controle (0 = nenhum). */
    fun physicalFor(c: Context, pad: Pad, a: PadAction): Int {
        resetOnce(c)
        val p = prefs(c)
        if (p.contains(keyOf(pad, a))) return p.getInt(keyOf(pad, a), 0)
        // configuração antiga (antes dos dois controles) vale para o PS4
        if (pad == Pad.PS4) p.getInt("key_${a.name}", -1).takeIf { it > 0 }?.let { return it }
        return pad.defaultFor(a)
    }
    fun physicalFor(c: Context, a: PadAction): Int = physicalFor(c, Pad.PS4, a)

    /** Botões trocados (físico -> botão do jogo), como na versão que funcionava; só botões do jogo, nunca o direcional. */
    fun controlMap(c: Context): Map<Int, Int> =
        PadAction.entries.filter { it.isGameButton }.mapNotNull { a ->
            val physical = physicalFor(c, Pad.PS4, a)
            if (physical > 0 && physical != a.keyCode && canAssign(physical)) physical to a.keyCode else null
        }.toMap()

    private val NEVER_REMAP = setOf(
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_ENTER,
    )
    /** Botões que não podem ser trocados (direcional e Home). */
    fun canAssign(code: Int) = code !in NEVER_REMAP

    /** Botão físico -> ação, para um controle. */
    fun padMap(c: Context, pad: Pad): Map<Int, PadAction> {
        resetOnce(c)
        val m = HashMap<Int, PadAction>()
        PadAction.entries.forEach { a -> physicalFor(c, pad, a).takeIf { it != 0 && canAssign(it) }?.let { m[it] = a } }
        // No Shield o Options do PS4 pode chegar como "Menu": vira o Start, se ninguém usa esse botão.
        if (KeyEvent.KEYCODE_MENU !in m) m[KeyEvent.KEYCODE_MENU] = PadAction.OPTIONS
        return m
    }

    /** Uma vez: volta os controles ao padrão (a versão anterior podia ter gravado o direcional por engano). */
    private fun resetOnce(c: Context) {
        val p = prefs(c)
        if (p.getBoolean("controls_reset_v3", false)) return
        val e = p.edit()
        p.all.keys.filter { it.startsWith("pad_") || it.startsWith("key_") }.forEach { e.remove(it) }
        e.putBoolean("controls_reset_v3", true).commit()
    }

    fun assign(c: Context, pad: Pad, a: PadAction, physical: Int) {
        if (!canAssign(physical)) return
        val e = prefs(c).edit()
        // O botão físico só pode fazer uma coisa: tira de outra ação que estava com ele.
        PadAction.entries.filter { it != a && physicalFor(c, pad, it) == physical }.forEach { e.putInt(keyOf(pad, it), 0) }
        e.putInt(keyOf(pad, a), physical)
        if (pad == Pad.PS4) e.remove("key_${a.name}")
        e.apply()
    }
    fun assign(c: Context, a: PadAction, physical: Int) = assign(c, Pad.PS4, a, physical)

    fun clear(c: Context, pad: Pad, a: PadAction) = prefs(c).edit().putInt(keyOf(pad, a), 0).apply()

    fun resetControls(c: Context, pad: Pad = Pad.PS4) {
        val e = prefs(c).edit()
        PadAction.entries.forEach { e.remove(keyOf(pad, it)); if (pad == Pad.PS4) e.remove("key_${it.name}") }
        e.apply()
    }

    fun keyName(code: Int, pad: Pad): String = if (pad == Pad.SHIELD) when (code) {
        KeyEvent.KEYCODE_BUTTON_A -> "A"; KeyEvent.KEYCODE_BUTTON_B -> "B"
        KeyEvent.KEYCODE_BUTTON_X -> "X"; KeyEvent.KEYCODE_BUTTON_Y -> "Y"
        KeyEvent.KEYCODE_BUTTON_START -> "Start (▶)"
        else -> keyName(code)
    } else keyName(code)

    fun keyName(code: Int): String = when (code) {
        0 -> "—"
        KeyEvent.KEYCODE_BUTTON_MODE -> "PS"
        KeyEvent.KEYCODE_BACK -> "Voltar"
        KeyEvent.KEYCODE_DPAD_UP -> "↑"; KeyEvent.KEYCODE_DPAD_DOWN -> "↓"
        KeyEvent.KEYCODE_DPAD_LEFT -> "←"; KeyEvent.KEYCODE_DPAD_RIGHT -> "→"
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
