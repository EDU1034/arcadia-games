package com.arcadiagames.tv.data

/** Uma opção de configuração do emulador (core libretro). */
data class CoreVar(val key: String, val value: String)

/**
 * Um sistema (console) suportado. Cada sistema roda com um emulador libretro embutido,
 * baixado automaticamente na primeira vez que um jogo dele é aberto.
 */
data class GameSystem(
    val id: String,
    val name: String,
    val manufacturer: String,
    val year: Int,
    val bits: String,
    val extensions: Set<String>,
    val core: String,
    val color: Long,
    val variables: List<CoreVar> = emptyList(),
    /** Arcade usa o .zip direto; os demais sistemas extraem o jogo de dentro do .zip. */
    val extractZip: Boolean = true,
    /** Observação mostrada quando o sistema precisa de BIOS. */
    val biosNote: String? = null,
    /** Arquivos extras que o emulador precisa (baixados junto com ele, para Arcadia/bios/<pasta>). */
    val assetsUrl: String? = null,
    val assetsFolder: String? = null,
    /** Sistemas pesados: aviso de que precisa de um aparelho mais forte. */
    val heavy: Boolean = false,
    /** Sistema que só existe no HyperSpin: roda num emulador separado (sem core embutido). */
    val externalOnly: Boolean = false,
    /** Core vem do buildbot oficial do libretro (em vez do LemuroidCores). */
    val buildbot: Boolean = false,
) {
    val coreFile: String get() = "lib${core}_libretro_android.so"

    /** Nomes de pasta aceitos (o nosso + os usados por EmulationStation/ES-DE/Batocera). */
    val folders: List<String> get() = listOf(id) + (FOLDER_ALIASES[id] ?: emptyList())

    private companion object {
        val FOLDER_ALIASES = mapOf(
            "nes" to listOf("famicom", "fds"),
            "snes" to listOf("sfc", "superfamicom"),
            "megadrive" to listOf("genesis"),
            "mastersystem" to listOf("sms"),
            "gamegear" to listOf("gg"),
            "segacd" to listOf("megacd"),
            "psx" to listOf("ps1", "playstation"),
            "pcengine" to listOf("tg16", "turbografx16", "pce"),
            "ngp" to listOf("ngpc"),
            "wonderswan" to listOf("wonderswancolor", "wsc", "ws"),
            "3ds" to listOf("n3ds"),
            "mame" to listOf("mame2003plus", "mame2003_plus"),
            "arcade" to listOf("fbneo"),
            "dos" to listOf("pc", "msdos"),
        )
    }
}

object Systems {
    /** Sistemas extras vindos do HyperSpin (ex.: Capcom Classics, Dreamcast), que abrem num emulador separado. */
    @Volatile
    var extra: List<GameSystem> = emptyList()

    val all: List<GameSystem> get() = builtIn + extra

    val builtIn: List<GameSystem> = listOf(
        GameSystem("nes", "Nintendo (NES)", "Nintendo", 1983, "8-BIT",
            setOf("nes", "fds", "unf", "unif", "zip"), "fceumm", 0xFF2B2A4A),
        GameSystem("snes", "Super Nintendo", "Nintendo", 1990, "16-BIT",
            setOf("sfc", "smc", "fig", "swc", "bs", "zip"), "snes9x", 0xFF2B2A4A),
        GameSystem("n64", "Nintendo 64", "Nintendo", 1996, "64-BIT",
            setOf("n64", "z64", "v64", "zip"), "mupen64plus_next_gles3", 0xFF2B2A4A,
            listOf(
                CoreVar("mupen64plus-43screensize", "320x240"),
                CoreVar("mupen64plus-FrameDuping", "True"),
            )),
        GameSystem("gb", "Game Boy", "Nintendo", 1989, "PORTÁTIL",
            setOf("gb", "zip"), "gambatte", 0xFF2B2A4A,
            listOf(
                CoreVar("gambatte_gb_colorization", "internal"),
                CoreVar("gambatte_gb_internal_palette", "GB - Pocket"),
            )),
        GameSystem("gbc", "Game Boy Color", "Nintendo", 1998, "PORTÁTIL",
            setOf("gbc", "zip"), "gambatte", 0xFF2B2A4A,
            listOf(CoreVar("gambatte_gbc_color_correction", "disabled"))),
        GameSystem("gba", "Game Boy Advance", "Nintendo", 2001, "PORTÁTIL",
            setOf("gba", "zip"), "mgba", 0xFF2B2A4A),
        GameSystem("nds", "Nintendo DS", "Nintendo", 2004, "PORTÁTIL",
            setOf("nds", "zip"), "melonds", 0xFF2B2A4A,
            listOf(
                CoreVar("melonds_number_of_screen_layouts", "1"),
                CoreVar("melonds_threaded_renderer", "enabled"),
            ),
            biosNote = "Coloque bios7.bin, bios9.bin e firmware.bin na pasta Arcadia/bios"),
        GameSystem("3ds", "Nintendo 3DS", "Nintendo", 2011, "PORTÁTIL 3D",
            setOf("3ds", "cci", "cxi", "3dsx"), "citra", 0xFF2B2A4A,
            listOf(
                CoreVar("citra_use_acc_mul", "disabled"),
                CoreVar("citra_touch_touchscreen", "enabled"),
                CoreVar("citra_mouse_touchscreen", "disabled"),
                CoreVar("citra_render_touchscreen", "disabled"),
                CoreVar("citra_use_hw_shader_cache", "disabled"),
            ),
            extractZip = false, heavy = true),

        GameSystem("mastersystem", "Master System", "Sega", 1985, "8-BIT",
            setOf("sms", "zip"), "genesis_plus_gx", 0xFF1F3346),
        GameSystem("megadrive", "Mega Drive", "Sega", 1988, "16-BIT",
            setOf("md", "gen", "smd", "bin", "68k", "zip"), "genesis_plus_gx", 0xFF1F3346),
        GameSystem("segacd", "Sega CD", "Sega", 1991, "16-BIT CD",
            setOf("cue", "chd", "iso", "m3u"), "genesis_plus_gx", 0xFF1F3346,
            extractZip = false,
            biosNote = "Coloque bios_CD_U.bin, bios_CD_E.bin e bios_CD_J.bin na pasta Arcadia/bios"),
        GameSystem("gamegear", "Game Gear", "Sega", 1990, "PORTÁTIL",
            setOf("gg", "zip"), "genesis_plus_gx", 0xFF1F3346),

        GameSystem("psx", "PlayStation", "Sony", 1994, "32-BIT",
            setOf("cue", "chd", "pbp", "m3u"), "pcsx_rearmed", 0xFF332236,
            listOf(CoreVar("pcsx_rearmed_drc", "disabled")),
            extractZip = false),
        GameSystem("psp", "PSP", "Sony", 2004, "PORTÁTIL",
            setOf("iso", "cso", "pbp", "chd"), "ppsspp", 0xFF332236,
            listOf(CoreVar("ppsspp_frame_duplication", "enabled")),
            extractZip = false,
            assetsUrl = "https://github.com/Swordfish90/LemuroidCores/raw/1.15/assets/ppsspp.zip",
            assetsFolder = "PPSSPP"),

        GameSystem("arcade", "Arcade", "Arcade", 1980, "FLIPERAMA",
            setOf("zip", "7z"), "fbneo", 0xFF3A2320, extractZip = false),
        GameSystem("neogeo", "Neo Geo", "Arcade", 1990, "FLIPERAMA",
            setOf("zip", "7z"), "fbneo", 0xFF3A2320, extractZip = false,
            biosNote = "Coloque neogeo.zip junto com os jogos, na pasta Arcadia/roms/neogeo"),
        GameSystem("mame", "MAME", "Arcade", 1980, "FLIPERAMA",
            setOf("zip"), "mame2003_plus", 0xFF3A2320, extractZip = false,
            biosNote = "Use jogos no formato MAME 2003-Plus (romset 0.78)"),

        GameSystem("atari2600", "Atari 2600", "Atari", 1977, "8-BIT",
            setOf("a26", "bin", "zip"), "stella", 0xFF2E2A22),
        GameSystem("atari7800", "Atari 7800", "Atari", 1986, "8-BIT",
            setOf("a78", "zip"), "prosystem", 0xFF2E2A22),
        GameSystem("lynx", "Atari Lynx", "Atari", 1989, "PORTÁTIL",
            setOf("lnx", "zip"), "handy", 0xFF2E2A22,
            listOf(CoreVar("handy_rot", "None"))),

        GameSystem("pcengine", "PC Engine", "Outros", 1987, "16-BIT",
            setOf("pce", "zip"), "mednafen_pce_fast", 0xFF22332E),
        GameSystem("ngp", "Neo Geo Pocket", "Outros", 1998, "PORTÁTIL",
            setOf("ngp", "ngc", "zip"), "mednafen_ngp", 0xFF22332E),
        GameSystem("wonderswan", "WonderSwan", "Outros", 1999, "PORTÁTIL",
            setOf("ws", "wsc", "zip"), "mednafen_wswan", 0xFF22332E,
            listOf(CoreVar("wswan_rotate_display", "landscape"))),
        GameSystem("dos", "PC (MS-DOS)", "Outros", 1981, "PC",
            setOf("zip", "dosz"), "dosbox_pure", 0xFF22332E, extractZip = false),
    )

    val manufacturers = listOf("Nintendo", "Sega", "Sony", "Arcade", "Atari", "Outros")

    fun byId(id: String): GameSystem? = builtIn.firstOrNull { it.id == id } ?: extra.firstOrNull { it.id == id }
}
