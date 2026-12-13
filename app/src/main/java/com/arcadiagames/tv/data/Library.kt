package com.arcadiagames.tv.data

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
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
    /** Logo do jogo (wheel do HyperSpin), mostrado no destaque no lugar do nome. */
    val logo: File? = null,
    /** Tema do HyperSpin (.zip) deste jogo, ou o tema padrão do sistema. */
    val theme: File? = null,
    /** Emulador separado (app instalado) que abre este jogo, como no HyperSpin para Android. */
    val launcher: ExternalLauncher? = null,
    /** Pasta Media/<Sistema> do HyperSpin no HD (onde salvar capa e vídeo baixados). */
    val hsMedia: File? = null,
) {
    /** Identificador estável: sistema + caminho do arquivo (único entre memória interna e USB). */
    val id: String get() = "${system.id}:${file.absolutePath}"
    val onUsb: Boolean get() = !file.absolutePath.startsWith(ArcadiaPaths.root.absolutePath)
    val baseName: String get() = file.nameWithoutExtension
}

data class Library(
    val bySystem: Map<String, List<Game>>,
    /** Logos dos sistemas (vindos do HyperSpin, quando houver). */
    val systemLogos: Map<String, File> = emptyMap(),
    /** Temas do menu principal do HyperSpin, por sistema. */
    val systemThemes: Map<String, File> = emptyMap(),
    /** Sistemas do HyperSpin com jogos que o Arcadia ainda não roda. */
    val unsupported: Set<String> = emptySet(),
) {
    val all: List<Game> get() = bySystem.values.flatten()
    val isEmpty: Boolean get() = bySystem.values.all { it.isEmpty() }
    fun games(systemId: String): List<Game> = bySystem[systemId].orEmpty()
    fun find(id: String): Game? = all.firstOrNull { it.id == id }

    companion object {
        val EMPTY = Library(emptyMap())
    }
}

/**
 * Pasta do Arcadia (capas, vídeos, temas, saves, bios). Fica no HD externo, ao lado do HyperSpin,
 * para não usar a memória do Shield. Só usa a memória interna se não houver HD/pendrive ligado.
 */
object ArcadiaPaths {
    /** Pasta antiga, na memória interna. */
    val internal: File get() = File(Environment.getExternalStorageDirectory(), "Arcadia")

    @Volatile private var resolved: File? = null
    val root: File get() = resolved ?: resolve().also { resolved = it }

    /** true = está no HD externo. */
    val onExternal: Boolean get() = root.absolutePath != internal.absolutePath

    private fun writable(d: File): Boolean = runCatching {
        d.mkdirs(); val t = File(d, ".arcadia_teste"); t.writeText("ok"); t.delete(); d.isDirectory
    }.getOrDefault(false)

    private fun resolve(): File {
        val vols = (File("/storage").listFiles() ?: emptyArray()).filter {
            it.isDirectory && it.canRead() && it.name != "emulated" && it.name != "self"
        }
        // primeiro o HD que tem o HyperSpin
        val sorted = vols.sortedByDescending { v -> v.list()?.any { it.contains("hyperspin", true) } == true }
        for (v in sorted) {
            val candidates = listOf(File(v, "Arcadia"), File(v, "Android/data/com.arcadiagames.tv/files/Arcadia"))
            candidates.firstOrNull { writable(it) }?.let { return it }
        }
        return internal
    }

    /** Leva para o HD o que ficou na pasta Arcadia da memória interna (uma vez) e libera a memória. */
    fun moveInternalToExternal() {
        val src = internal; val dst = root
        if (!onExternal || !src.isDirectory) return
        fun move(from: File, to: File) {
            if (from.isDirectory) {
                to.mkdirs()
                from.listFiles()?.forEach { move(it, File(to, it.name)) }
                runCatching { from.delete() }
            } else {
                runCatching {
                    if (!to.exists()) { to.parentFile?.mkdirs(); from.copyTo(to) }
                    if (to.exists() && to.length() == from.length()) from.delete()
                }
            }
        }
        src.listFiles()?.forEach { child ->
            if (child.name == "esthemes") child.deleteRecursively()   // temas antigos (pela metade): baixa de novo no HD
            else move(child, File(dst, child.name))
        }
        runCatching { src.delete() }
    }
    /** Pasta do HyperSpin no HD (onde o usuário quer que fique tudo o que é baixado). */
    val hyperspin: File? get() = if (!onExternal) null else
        root.parentFile?.listFiles()?.firstOrNull { it.isDirectory && it.name.contains("hyperspin", true) }

    fun roms(system: GameSystem) = File(root, "roms/${system.id}")
    fun media(system: GameSystem) = File(root, "media/${system.id}")
    val bios: File get() = File(root, "bios")
    fun saves(system: GameSystem) = File(root, "saves/${system.id}")

    /** Pen drives, HDs externos e cartões SD montados no aparelho. */
    fun externalVolumes(context: Context): List<File> {
        val found = linkedSetOf<File>()
        val internal = Environment.getExternalStorageDirectory().absoluteFile
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val sm = context.getSystemService(StorageManager::class.java)
                sm.storageVolumes.forEach { v ->
                    val dir = v.directory
                    if (dir != null && !v.isPrimary && v.state == Environment.MEDIA_MOUNTED) found.add(dir.absoluteFile)
                }
            }
        }
        // Alguns TV boxes montam o USB em caminhos próprios.
        listOf("/storage", "/mnt/usb", "/mnt/usb_storage", "/mnt/media_rw").forEach { base ->
            File(base).listFiles()?.forEach { dir ->
                val name = dir.name.lowercase()
                if (dir.isDirectory && dir.canRead() && name != "emulated" && name != "self" && dir.absoluteFile != internal) {
                    found.add(dir.absoluteFile)
                }
            }
        }
        // O mesmo HD aparece em /storage/XXXX e /mnt/media_rw/XXXX: lê só uma vez.
        return found.filter { it.absolutePath != internal.absolutePath }
            .sortedBy { if (it.absolutePath.startsWith("/storage/")) 0 else 1 }
            .distinctBy { it.name }
    }

    /**
     * Pastas "roms" onde procurar jogos. Aceita, em cada unidade:
     *   <unidade>/Arcadia/roms/<sistema>   (padrão do Arcadia)
     *   <unidade>/roms/<sistema>           (padrão Batocera / ES-DE)
     */
    fun romRoots(context: Context): List<File> {
        val roots = mutableListOf(File(root, "roms"))
        externalVolumes(context).forEach { vol ->
            listOf(File(vol, "Arcadia/roms"), File(vol, "arcadia/roms"), File(vol, "roms"), File(vol, "ROMS"))
                .filter { it.isDirectory }
                .forEach { roots.add(it) }
        }
        return roots.distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
    }
}

object LibraryScanner {

    private val imageExt = listOf("png", "jpg", "jpeg", "webp")
    private val coverFolders = listOf("covers", "box2dfront", "images", "screenshots")

    /** Cria a estrutura de pastas na primeira execução. Retorna false se não puder escrever. */
    fun ensureFolders(): Boolean = runCatching {
        val root = ArcadiaPaths.root
        root.mkdirs()
        ArcadiaPaths.bios.mkdirs()
        Systems.builtIn.forEach { system ->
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

                Também funciona com pen drive / HD externo: crie no USB a pasta
                Arcadia/roms/<sistema> (ou só roms/<sistema>, padrão Batocera)
                e conecte na TV. O Arcadia encontra os jogos sozinho.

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

    fun scan(context: Context, onProgress: (String) -> Unit = {}): Library {
        onProgress("Procurando a pasta do HyperSpin…")
        val roots = ArcadiaPaths.romRoots(context)
        val found = HashMap<String, MutableList<Game>>()
        val extraSystems = linkedMapOf<String, GameSystem>()
        for (system in Systems.builtIn) {
            val dirs = roots.flatMap { root -> system.folders.map { File(root, it) } }.filter { it.isDirectory }
            found.getOrPut(system.id) { mutableListOf() }.addAll(dirs.flatMap { scanFolder(system, it) })
        }
        val systemLogos = HashMap<String, File>()
        val systemThemes = HashMap<String, File>()
        val unsupported = linkedSetOf<String>()
        // HyperSpin (memória interna ou USB): usa jogos, base de dados, vídeos, capas e logos dele.
        val internal = Environment.getExternalStorageDirectory()
        val volumes = ArcadiaPaths.externalVolumes(context)
        val hyperSpinRoots = mutableListOf<File>()
        val volumesWithHyperSpin = mutableSetOf<String>()
        (listOf(internal) + volumes).forEach { volume ->
            runCatching { HyperSpinScanner.scan(volume, onProgress) }.getOrNull()?.let { hs ->
                if (hs.roots.isNotEmpty()) volumesWithHyperSpin.add(volume.absolutePath)
                hs.games.forEach { (id, games) -> found.getOrPut(id) { mutableListOf() }.addAll(games) }
                hs.systemLogos.forEach { (id, f) -> if (!systemLogos.containsKey(id)) systemLogos[id] = f }
                hs.systemThemes.forEach { (id, f) -> if (!systemThemes.containsKey(id)) systemThemes[id] = f }
                unsupported.addAll(hs.unsupported)
                hyperSpinRoots.addAll(hs.roots)
                hs.extraSystems.forEach { if (!extraSystems.containsKey(it.id)) extraSystems[it.id] = it }
            }
        }
        // Pen drive / HD sem HyperSpin: varre o USB, em qualquer pasta, e descobre o sistema sozinho.
        // Com HyperSpin, lê só a pasta dele (como o HyperSpin para Android) — varrer o HD inteiro é lento.
        // Sem varredura do disco inteiro: fora do HyperSpin, só a pasta Arcadia (Arcadia/roms/<sistema>) e "roms".
        emptyList<File>().forEach { volume ->
            onProgress("Procurando jogos em ${volume.name}…")
            runCatching { UsbScanner.scan(volume, roots + hyperSpinRoots) }.getOrNull()?.forEach { (id, games) ->
                found.getOrPut(id) { mutableListOf() }.addAll(games)
            }
        }
        Systems.extra = extraSystems.values.toList()
        val result = linkedMapOf<String, List<Game>>()
        for (system in Systems.all) {
            val list = found[system.id].orEmpty()
            if (list.isEmpty()) { result[system.id] = emptyList(); continue }
            val media = ScrapedMedia.index(system)
            result[system.id] = list
                .distinctBy { it.file.absolutePath }
                .map { ScrapedMedia.fill(it, media) }
                .sortedBy { it.title.lowercase() }
        }
        return Library(result, systemLogos, systemThemes, unsupported)
    }

    private fun scanFolder(system: GameSystem, dir: File): List<Game> {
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
    }

    private fun buildGame(system: GameSystem, file: File, entry: GamelistEntry?): Game {
        val romDir = file.parentFile ?: ArcadiaPaths.roms(system)
        // Mídia fica ao lado da pasta roms: <base>/media/<sistema> (vale para memória interna e USB).
        val base0 = romDir.parentFile?.parentFile
        val media = if (base0 != null) File(base0, "media/${system.id}") else ArcadiaPaths.media(system)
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
