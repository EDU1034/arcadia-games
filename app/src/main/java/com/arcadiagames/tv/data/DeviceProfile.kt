package com.arcadiagames.tv.data

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/**
 * Ajustes por aparelho. No NVIDIA Shield TV (Tegra X1) o Arcadia usa mais resolução nos
 * emuladores 3D, recompilador dinâmico no PlayStation, modo de desempenho contínuo
 * e a tela em 60 Hz (igual aos consoles), para não engasgar.
 */
object DeviceProfile {
    val isShield: Boolean by lazy {
        Build.MANUFACTURER.equals("NVIDIA", ignoreCase = true) ||
            Build.MODEL.contains("SHIELD", ignoreCase = true) ||
            Build.DEVICE.lowercase().let { it.startsWith("foster") || it.startsWith("darcy") || it.startsWith("mdarcy") || it.startsWith("sif") }
    }

    /** Aparelho forte o suficiente para os sistemas pesados (Dreamcast, GameCube, PSP, N64 em alta). */
    val isPowerful: Boolean get() = isShield

    /** Sistemas que mesmo no Shield continuam pesados. */
    fun stillHeavy(system: GameSystem): Boolean =
        if (!isPowerful) system.heavy else system.core in setOf("mednafen_saturn", "citra")

    /** Opções dos emuladores para este aparelho (por cima das opções padrão do sistema). */
    fun variables(system: GameSystem): List<CoreVar> {
        val base = LinkedHashMap<String, String>()
        system.variables.forEach { base[it.key] = it.value }
        if (isShield) {
            when (system.core) {
                "mupen64plus_next_gles3" -> {
                    base["mupen64plus-43screensize"] = "960x720"
                    base["mupen64plus-FrameDuping"] = "False"
                    base["mupen64plus-ThreadedRenderer"] = "True"
                }
                "pcsx_rearmed" -> {
                    base["pcsx_rearmed_drc"] = "enabled"
                    base["pcsx_rearmed_neon_enhancement_enable"] = "enabled"
                    base["pcsx_rearmed_neon_enhancement_no_main"] = "enabled"
                }
                "ppsspp" -> {
                    base["ppsspp_internal_resolution"] = "1440x816"
                    base["ppsspp_frame_duplication"] = "disabled"
                    base["ppsspp_fast_memory"] = "enabled"
                }
                "flycast" -> {
                    base["reicast_internal_resolution"] = "1280x960"
                    base["flycast_internal_resolution"] = "1280x960"
                    base["reicast_threaded_rendering"] = "enabled"
                    base["flycast_threaded_rendering"] = "enabled"
                }
                "melonds" -> base["melonds_threaded_renderer"] = "enabled"
            }
        }
        return base.map { CoreVar(it.key, it.value) }
    }

    /** Durante o jogo: desempenho contínuo, tela sempre ligada e 60 Hz quando a TV permitir. */
    fun tuneGameWindow(activity: Activity) {
        val window = activity.window
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching { window.setSustainedPerformanceMode(true) }
        runCatching {
            @Suppress("DEPRECATION")
            val display = activity.windowManager.defaultDisplay
            val current = display.mode
            val best = display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
            if (best != null && kotlin.math.abs(best.refreshRate - 60f) < 1f && best.modeId != current.modeId) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
            }
        }
    }
}
