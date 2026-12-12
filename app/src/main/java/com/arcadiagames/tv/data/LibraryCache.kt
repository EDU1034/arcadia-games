package com.arcadiagames.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Biblioteca salva no aparelho. Na abertura o Arcadia mostra os jogos na hora a partir daqui
 * (como o HyperSpin, que não varre o HD toda vez) e confere o HD em segundo plano.
 */
object LibraryCache {
    private const val VERSION = 4
    private fun file(context: Context) = File(context.filesDir, "library_cache.json")

    fun save(context: Context, lib: Library) = runCatching {
        val root = JSONObject().put("v", VERSION)
        root.put("extra", JSONArray().apply { Systems.extra.forEach { put(sysToJson(it)) } })
        val games = JSONArray()
        lib.bySystem.forEach { (sid, list) ->
            list.forEach { g ->
                games.put(JSONObject().apply {
                    put("s", sid); put("f", g.file.absolutePath); put("t", g.title)
                    g.description?.let { put("d", it) }; g.year?.let { put("y", it) }
                    g.genre?.let { put("g", it) }; g.players?.let { put("p", it) }
                    g.developer?.let { put("dv", it) }; g.cover?.let { put("c", it.absolutePath) }
                    g.video?.let { put("vd", it.absolutePath) }; g.logo?.let { put("l", it.absolutePath) }
                    g.theme?.let { put("th", it.absolutePath) }
                    g.hsMedia?.let { put("hm", it.absolutePath) }
                    g.launcher?.let { put("lp", it.packageName); it.activity?.let { a -> put("la", a) }; it.retroArchCore?.let { c -> put("lc", c) } }
                })
            }
        }
        root.put("games", games)
        root.put("logos", JSONObject(lib.systemLogos.mapValues { it.value.absolutePath }))
        root.put("themes", JSONObject(lib.systemThemes.mapValues { it.value.absolutePath }))
        root.put("unsupported", JSONArray(lib.unsupported.toList()))
        val tmp = File(file(context).path + ".tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(file(context))
    }

    fun load(context: Context): Library? = runCatching {
        val f = file(context)
        if (!f.exists()) return null
        val root = JSONObject(f.readText())
        if (root.optInt("v") != VERSION) return null
        val extra = root.optJSONArray("extra")?.let { a -> (0 until a.length()).map { sysFromJson(a.getJSONObject(it)) } }.orEmpty()
        Systems.extra = extra
        val by = linkedMapOf<String, MutableList<Game>>()
        Systems.all.forEach { by[it.id] = mutableListOf() }
        val arr = root.getJSONArray("games")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val sys = Systems.byId(o.getString("s")) ?: continue
            fun s(k: String) = if (o.has(k)) o.getString(k) else null
            fun file(k: String) = s(k)?.let { File(it) }
            by.getOrPut(sys.id) { mutableListOf() }.add(
                Game(
                    system = sys, file = File(o.getString("f")), title = o.getString("t"),
                    description = s("d"), year = s("y"), genre = s("g"), players = s("p"), developer = s("dv"),
                    cover = file("c"), video = file("vd"), logo = file("l"), theme = file("th"),
                    launcher = s("lp")?.let { ExternalLauncher(it, s("la"), s("lc")) },
                    hsMedia = file("hm"),
                )
            )
        }
        fun map(k: String): Map<String, File> = root.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { File(m.getString(it)) } }.orEmpty()
        val uns = root.optJSONArray("unsupported")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
        Library(by, map("logos"), map("themes"), uns)
    }.getOrNull()

    /** Assinatura para saber se a varredura nova mudou alguma coisa. */
    fun signature(lib: Library): Int {
        var h = lib.systemLogos.size * 31 + lib.systemThemes.size
        lib.bySystem.forEach { (sid, list) ->
            h = h * 31 + sid.hashCode()
            list.forEach { g ->
                h = h * 31 + g.file.absolutePath.hashCode()
                h = h * 31 + (g.cover?.path?.hashCode() ?: 0) + (g.video?.path?.hashCode() ?: 0) * 7 + (g.description?.length ?: 0) * 13 + g.title.hashCode()
            }
        }
        return h
    }

    private fun sysToJson(s: GameSystem) = JSONObject().apply {
        put("id", s.id); put("name", s.name); put("maker", s.manufacturer); put("year", s.year); put("bits", s.bits)
        put("ext", JSONArray(s.extensions.toList())); put("core", s.core); put("color", s.color)
        put("zip", s.extractZip); put("ext_only", s.externalOnly); put("bb", s.buildbot); put("heavy", s.heavy)
        s.biosNote?.let { put("bios", it) }
    }

    private fun sysFromJson(o: JSONObject): GameSystem {
        val ext = o.getJSONArray("ext").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        return GameSystem(
            id = o.getString("id"), name = o.getString("name"), manufacturer = o.getString("maker"), year = o.getInt("year"),
            bits = o.getString("bits"), extensions = ext, core = o.getString("core"), color = o.getLong("color"),
            extractZip = o.getBoolean("zip"), biosNote = if (o.has("bios")) o.getString("bios") else null,
            heavy = o.getBoolean("heavy"), externalOnly = o.getBoolean("ext_only"), buildbot = o.getBoolean("bb"),
        )
    }
}
