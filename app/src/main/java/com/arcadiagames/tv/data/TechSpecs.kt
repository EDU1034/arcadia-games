package com.arcadiagames.tv.data

/**
 * Tecnologia do aparelho em que o jogo rodava (processador, som, imagem).
 * Vale para todos os jogos do sistema; aparece junto da sinopse.
 */
object TechSpecs {
    private val specs = listOf(
        listOf("neo geo pocket") to "Processador Toshiba TLCS-900H 6,1 MHz + Z80 · tela 160×152 · 146 cores na tela (4.096 na paleta)",
        listOf("neo geo cd") to "Motorola 68000 12 MHz + Z80 4 MHz · som Yamaha YM2610 · CD-ROM 1x · 320×224 com 4.096 cores na tela",
        listOf("neo geo", "neogeo", "mvs", "aes") to "Placa SNK Neo Geo MVS: Motorola 68000 12 MHz + Z80 4 MHz · som Yamaha YM2610 (FM + ADPCM, 15 canais) · 320×224 com 4.096 cores na tela (65.536 na paleta) · até 380 sprites",
        listOf("cps3", "cps-3", "cps iii") to "Placa Capcom CPS-3: processador Hitachi SH-2 25 MHz · som de 16 canais (PCM) · 384×224 · jogos em CD-ROM com cartucho de segurança",
        listOf("cps2", "cps-2", "cps ii") to "Placa Capcom CPS-2: Motorola 68000 16 MHz + Z80 8 MHz · som QSound (16 canais) · 384×224 · 4.096 cores na tela · criptografia anticópia",
        listOf("cps1", "cps-1", "cps i", "capcom play system") to "Placa Capcom CPS-1: Motorola 68000 10 MHz + Z80 3,58 MHz · som Yamaha YM2151 + OKI MSM6295 · 384×224 · 4.096 cores na tela",
        listOf("super nintendo", "snes", "super famicom") to "Processador Ricoh 5A22 (65C816) 3,58 MHz · 128 KB de RAM · som Sony SPC700 com 8 canais · 256×224 · 32.768 cores (256 na tela) · Mode 7 (rotação e zoom)",
        listOf("nintendo 64", "n64") to "Processador NEC VR4300 (64 bits) 93,75 MHz · chip gráfico RCP (SGI) 62,5 MHz · 4 MB de RAM (8 MB com Expansion Pak) · até 640×480",
        listOf("game boy advance", "gba") to "Processador ARM7TDMI (32 bits) 16,8 MHz · tela 240×160 · 32.768 cores · som de 6 canais",
        listOf("game boy color", "gbc") to "Processador Sharp LR35902 até 8,4 MHz · tela 160×144 · 56 cores na tela (32.768 na paleta)",
        listOf("game boy") to "Processador Sharp LR35902 4,19 MHz · 8 KB de RAM · tela 160×144 com 4 tons de cinza · som de 4 canais",
        listOf("nintendo ds", "nds") to "Processadores ARM946E-S 67 MHz + ARM7TDMI 33 MHz · duas telas 256×192 (uma de toque) · 4 MB de RAM",
        listOf("nintendo", "nes", "famicom") to "Processador Ricoh 2A03 (6502) 1,79 MHz · 2 KB de RAM · imagem 256×240 · 54 cores na paleta (25 na tela) · som de 5 canais",
        listOf("mega drive", "genesis", "megadrive") to "Motorola 68000 7,6 MHz + Z80 3,58 MHz · som Yamaha YM2612 (FM, 6 canais) + PSG · 320×224 · 512 cores (61 na tela)",
        listOf("sega cd", "mega-cd", "mega cd") to "Mega Drive + Motorola 68000 12,5 MHz extra · CD-ROM 1x · som PCM Ricoh RF5C164 (8 canais) · rotação e zoom por hardware",
        listOf("32x") to "Mega Drive + dois Hitachi SH-2 23 MHz · 32.768 cores na tela · gráficos 3D simples",
        listOf("master system", "mark iii") to "Processador Zilog Z80 3,58 MHz · 8 KB de RAM · 256×192 · 64 cores (32 na tela) · som Texas SN76489",
        listOf("game gear") to "Processador Zilog Z80 3,58 MHz · tela 160×144 · 4.096 cores na paleta (32 na tela) · som SN76489",
        listOf("saturn") to "Dois Hitachi SH-2 28,6 MHz · chips gráficos VDP1 e VDP2 · som Yamaha SCSP (32 canais) + Motorola 68EC000 · CD-ROM 2x",
        listOf("dreamcast", "naomi") to "Processador Hitachi SH-4 200 MHz · gráficos PowerVR2 100 MHz · 16 MB de RAM · som Yamaha AICA · GD-ROM",
        listOf("playstation 2", "ps2") to "Processador Emotion Engine 294 MHz · Graphics Synthesizer 147 MHz · 32 MB de RAM · DVD-ROM",
        listOf("playstation portable", "psp") to "Processador MIPS R4000 até 333 MHz · tela 480×272 · 32 MB de RAM · disco UMD",
        listOf("playstation", "psx", "ps1") to "Processador MIPS R3000A 33,8 MHz · 2 MB de RAM + 1 MB de vídeo · CD-ROM 2x · até 640×480 · 360 mil polígonos por segundo",
        listOf("pc engine", "turbografx", "pce") to "Processador Hudson HuC6280 7,16 MHz · 256×239 · 482 cores na tela (512 na paleta) · som de 6 canais",
        listOf("atari 2600", "2600", "vcs") to "Processador MOS 6507 1,19 MHz · 128 bytes de RAM · chip de vídeo e som TIA · 128 cores",
        listOf("atari 7800", "7800") to "Processador 6502C 1,79 MHz · chip gráfico MARIA · 4 KB de RAM · 256 cores",
        listOf("lynx") to "Processador 65C02 4 MHz + chip gráfico Suzy (16 bits) · tela 160×102 · 4.096 cores · zoom por hardware",
        listOf("wonderswan") to "Processador NEC V30MZ 3,07 MHz · tela 224×144 · 241 cores (Color)",
        listOf("colecovision", "coleco") to "Processador Zilog Z80 3,58 MHz · chip de vídeo TMS9918A · 256×192 · 16 cores",
        listOf("intellivision") to "Processador General Instrument CP1610 (16 bits) 894 kHz · 159×96 · 16 cores",
        listOf("msx") to "Processador Zilog Z80 3,58 MHz · vídeo TMS9918 · 256×192 · 16 cores · som AY-3-8910",
    )

    fun forSystem(system: GameSystem): String? {
        val n = (system.name + " " + system.id).lowercase()
        return specs.firstOrNull { (keys, _) -> keys.any { k -> Regex("(^|[^a-z0-9])" + Regex.escape(k) + "($|[^a-z0-9])").containsMatchIn(n) } }?.second
    }
}
