package com.arcadiagames.tv.game

import com.arcadiagames.tv.data.ArcadiaPaths
import com.arcadiagames.tv.data.GameSystem
import java.io.File

/**
 * Progresso dos jogos, guardado em Arcadia/saves/<sistema>/ para o usuário poder fazer backup.
 *  - .state = ponto exato onde parou (save state)
 *  - .srm   = memória do cartucho (o "save" do próprio jogo)
 */
class SaveStore(system: GameSystem, rom: File) {
    val dir: File = ArcadiaPaths.saves(system).apply { mkdirs() }
    private val base = rom.nameWithoutExtension
    private val stateFile = File(dir, "$base.state")
    private val sramFile = File(dir, "$base.srm")

    fun hasState(): Boolean = stateFile.exists() && stateFile.length() > 0

    fun readState(): ByteArray? = stateFile.takeIf { it.exists() && it.length() > 0 }?.readBytes()
    fun readSram(): ByteArray? = sramFile.takeIf { it.exists() && it.length() > 0 }?.readBytes()

    fun writeState(data: ByteArray) = writeSafely(stateFile, data)
    fun deleteState() { stateFile.delete() }

    // Slots de save (1 a 4), além do automático
    private fun slotFile(n: Int) = File(dir, "$base.slot$n.state")
    fun writeSlot(n: Int, data: ByteArray) = writeSafely(slotFile(n), data)
    /** Foto da tela tirada quando o slot foi salvo. */
    fun slotPicture(n: Int) = File(dir, "$base.slot$n.jpg")
    fun hasSlot(n: Int) = slotFile(n).let { it.exists() && it.length() > 0 }
    fun slotTime(n: Int): Long = slotFile(n).lastModified()
    fun readSlot(n: Int): ByteArray? = slotFile(n).takeIf { it.exists() && it.length() > 0 }?.readBytes()
    fun slotLabel(n: Int): String {
        val f = slotFile(n)
        if (!f.exists()) return "vazio"
        return java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(f.lastModified()))
    }
    fun writeSram(data: ByteArray) = writeSafely(sramFile, data)

    private fun writeSafely(target: File, data: ByteArray) {
        if (data.isEmpty()) return
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(data)
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }
}
