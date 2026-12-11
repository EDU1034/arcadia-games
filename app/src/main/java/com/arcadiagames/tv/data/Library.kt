package com.arcadiagames.tv.data

import android.os.Environment
import java.io.File

data class Game(
    val system: GameSystem,
    val file: File,
    val title: String,
    val description: String?,
    val year: String?,
    val genre: String?,
    val players: String?,
    val developer: String?,
    val cover: File?,
    val video: File?,
) {
    /** Identificador estável: sistema + nome do arquivo. */
    val id: String get() = "${system.id}/${file.name}"
    val baseName: String get() = file.nameWithoutExtension
}

data class Library(val bySystem: Map<String, List<Game>>) {
    val all: List<Game> get() = bySystem.values.flatten()
    val isEmpty: Boolean get() = bySystem.values.all { it.isEmpty() }
    fun games(systemId: String): List<Game> = bySystem[systemId].orEmpty()
    fun find(id: String): Game? = all.firstOrNull { it.id == id }

    companion object {
        val EMPTY = Library(emptyMap())
    }
}

/** Pastas do Arcadia na memória do aparelho (ou do pen drive configurado no futuro). */
object ArcadiaPaths {
    val root: File get() = File(Environment.getExternalStorageDirectory(), "Arcadia")
    fun roms(system: GameSystem) = File(root, "roms/${system.id}")
    fun media(system: GameSystem) = File(root, "media/${system.id}")
    val bios: File get() = File(root, "bios")
    fun saves(system: GameSystem) = File(root, "saves/${system.id}")
}

object LibraryScanner {

    private val imageExt = listOf("png", "jpg", "jpeg", "webp")
    private val coverFolders = listOf("covers", "box2dfront", "images", "screenshots")

    /** Cria a estrutura de pastas na primeira execução. Retorna false se não puder escrever. */
    fun ensureFolders(): Boolean = runCatching {
        val root = ArcadiaPaths.root
        root.mkdirs()
        ArcadiaPaths.bios.mkdirs()
        Systems.all.forEach { system ->
            ArcadiaPaths.roms(system).mkdirs()
            File(ArcadiaPaths.media(system), "covers").mkdirs()
            File(ArcadiaPaths.media(system), "videos").mkdirs()
        }
        val readme = File(root, "LEIA-ME.txt")
        if (!readme.exists()) {
            readme.writeText(
                """
                ARCADIA GAMES
                =============

                Copie seus jogos para a pasta do sistema correspondente:
                  Arcadia/roms/snes        -> Super Nintendo (.sfc .smc .zip)
                  Arcadia/roms/megadrive   -> Mega Drive (.md .bin .gen .zip)
                  Arcadia/roms/psx         -> PlayStation (.chd .cue .pbp)
                  ... e assim por diante (uma pasta para cada sistema).

                Capas e vídeos (opcional):
                  Arcadia/media/<sistema>/covers/<mesmo nome do jogo>.png
                  Arcadia/media/<sistema>/videos/<mesmo nome do jogo>.mp4
                Também é lido o arquivo gamelist.xml (padrão EmulationStation/Skraper)
                dentro de cada pasta de roms, com nome, sinopse, ano, gênero e mídias.

                BIOS (só para alguns sistemas): Arcadia/bios

                O Arcadia Games não vem com jogos. Use apenas jogos que você possui.
                """.trimIndent()
            )
        }
        root.canWrite()
    }.getOrDefault(false)

    fun scan(): Library {
        val result = linkedMapOf<String, List<Game>>()
        for (system in Systems.all) {
            result[system.id] = scanSystem(system)
        }
        return Library(result)
    }

    private fun scanSystem(system: GameSystem): List<Game> {
        val dir = ArcadiaPaths.roms(system)
        val files = dir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") } ?: return emptyList()
        val gamelist = GamelistParser.parse(File(dir, "gamelist.xml"))

        var candidates = files.filter { it.extension.lowercase() in system.extensions }

        // Jogos de vários discos: se existe um .m3u, esconde os discos que ele lista.
        val m3uChildren = candidates.filter { it.extension.equals("m3u", true) }
            .flatMap { m3u -> runCatching { m3u.readLines() }.getOrDefault(emptyList()) }
            .map { it.trim().substringAfterLast('/').lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        if (m3uChildren.isNotEmpty()) {
            candidates = candidates.filter { it.name.lowercase() !in m3uChildren }
        }
        // Neo Geo: o arquivo da BIOS não é um jogo.
        candidates = candidates.filter { it.nameWithoutExtension.lowercase() != "neogeo" }

        return candidates.map { file -> buildGame(system, file, gamelist[file.name.lowercase()]) }
            .sortedBy { it.title.lowercase() }
    }

    private fun buildGame(system: GameSystem, file: File, entry: GamelistEntry?): Game {
        val romDir = file.parentFile ?: ArcadiaPaths.roms(system)
        val media = ArcadiaPaths.media(system)
        val base = file.nameWithoutExtension

        val cover = entry?.image?.let { resolve(romDir, it) }?.takeIf { it.exists() }
            ?: entry?.thumbnail?.let { resolve(romDir, it) }?.takeIf { it.exists() }
            ?: coverFolders.firstNotNullOfOrNull { folder ->
                imageExt.map { File(media, "$folder/$base.$it") }.firstOrNull { it.exists() }
            }

        val video = entry?.video?.let { resolve(romDir, it) }?.takeIf { it.exists() }
            ?: File(media, "videos/$base.mp4").takeIf { it.exists() }

        return Game(
            system = system,
            file = file,
            title = entry?.name?.takeIf { it.isNotBlank() } ?: cleanTitle(base),
            description = entry?.desc?.trim()?.takeIf { it.isNotEmpty() },
            year = entry?.releaseDate?.take(4)?.takeIf { it.length == 4 },
            genre = entry?.genre,
            players = entry?.players,
            developer = entry?.developer,
            cover = cover,
            video = video,
        )
    }

    private fun resolve(romDir: File, path: String): File {
        val clean = path.trim()
        val f = File(clean)
        return if (f.isAbsolute) f else File(romDir, clean.removePrefix("./"))
    }

    /** "Super Jogo (USA) [!]" -> "Super Jogo" */
    fun cleanTitle(base: String): String =
        base.replace(Regex("\\s*[\\(\\[][^)\\]]*[\\)\\]]"), "").replace('_', ' ').trim().ifEmpty { base }
}
