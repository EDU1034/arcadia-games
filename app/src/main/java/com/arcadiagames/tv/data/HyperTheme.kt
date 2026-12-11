package com.arcadiagames.tv.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Tema do HyperSpin (arquivo .zip com Background.png, Artwork1..4.png e Theme.xml).
 * As posições do Theme.xml são em uma tela de 1024x768, com x/y no CENTRO de cada elemento.
 * Partes em Flash (.swf) não rodam no Android e são ignoradas.
 */
data class HyperTheme(
    val background: File?,
    val artworks: List<ThemeArt>,
    val video: ThemeVideo?,
) {
    companion object {
        const val WIDTH = 1024f
        const val HEIGHT = 768f
    }
}

data class ThemeAnim(val type: String, val start: String, val rest: String, val time: Float, val delay: Float)

data class ThemeArt(
    val index: Int,
    val file: File,
    val x: Float, val y: Float,
    val w: Float, val h: Float,
    val rotation: Float,
    val anim: ThemeAnim,
)

data class ThemeVideo(
    val x: Float, val y: Float,
    val w: Float, val h: Float,
    val rotation: Float,
    val below: Boolean,
    val border: Float,
    val borderColor: Long,
    val anim: ThemeAnim,
)

object HyperThemeLoader {

    private val memory = object : LinkedHashMap<String, HyperTheme?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HyperTheme?>?) = size > 40
    }

    /** Extrai (uma vez, com cache) e lê o tema. Retorna null se não houver nada desenhável. */
    suspend fun load(context: Context, zip: File): HyperTheme? = withContext(Dispatchers.IO) {
        val key = zip.absolutePath + ":" + zip.length() + ":" + zip.lastModified()
        synchronized(memory) { if (memory.containsKey(key)) return@withContext memory[key] }
        val theme = runCatching { extractAndParse(context, zip, key) }.getOrNull()
        synchronized(memory) { memory[key] = theme }
        theme
    }

    private fun extractAndParse(context: Context, zip: File, key: String): HyperTheme? {
        val dir = File(context.cacheDir, "themes/" + Integer.toHexString(key.hashCode()))
        val done = File(dir, ".ok")
        if (!done.exists()) {
            dir.deleteRecursively()
            dir.mkdirs()
            ZipInputStream(zip.inputStream().buffered()).use { input ->
                while (true) {
                    val e = input.nextEntry ?: break
                    if (e.isDirectory) continue
                    val name = e.name.substringAfterLast('/').substringAfterLast('\\')
                    if (name.startsWith(".")) continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in setOf("png", "jpg", "jpeg", "xml")) continue
                    File(dir, name.lowercase()).outputStream().use { input.copyTo(it) }
                }
            }
            done.writeText("ok")
        }

        fun find(base: String): File? = listOf("png", "jpg", "jpeg").map { File(dir, "$base.$it") }.firstOrNull { it.exists() }

        val xml = File(dir, "theme.xml")
        val attrs = if (xml.exists()) parseXml(xml) else emptyMap()

        val arts = (1..4).mapNotNull { i ->
            val file = find("artwork$i") ?: return@mapNotNull null
            val a = attrs["artwork$i"] ?: emptyMap()
            val (w, h) = imageSize(file) ?: return@mapNotNull null
            ThemeArt(
                index = i, file = file,
                x = a.f("x", HyperTheme.WIDTH / 2), y = a.f("y", HyperTheme.HEIGHT / 2),
                w = w, h = h,
                rotation = a.f("r", 0f),
                anim = a.anim(),
            )
        }

        val v = attrs["video"]
        val video = v?.let {
            ThemeVideo(
                x = it.f("x", 512f), y = it.f("y", 384f),
                w = it.f("w", 400f), h = it.f("h", 300f),
                rotation = it.f("r", 0f),
                below = it["below"].equals("yes", true) || it["below"].equals("true", true),
                border = it.f("bsize", 0f) + it.f("bsize2", 0f) + it.f("bsize3", 0f),
                borderColor = (it["bcolor"]?.toLongOrNull() ?: 0xFFFFFF) or 0xFF000000,
                anim = it.anim(),
            )
        }

        val background = find("background")
        if (background == null && arts.isEmpty()) return null
        return HyperTheme(background, arts, video)
    }

    private fun Map<String, String>.f(key: String, default: Float): Float =
        this[key]?.trim()?.toFloatOrNull() ?: default

    private fun Map<String, String>.anim() = ThemeAnim(
        type = (this["type"] ?: "none").trim().lowercase(),
        start = (this["start"] ?: "none").trim().lowercase(),
        rest = (this["rest"] ?: "none").trim().lowercase(),
        time = f("time", 1f).coerceIn(0f, 5f),
        delay = f("delay", 0f).coerceIn(0f, 5f),
    )

    private fun imageSize(file: File): Pair<Float, Float>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() to o.outHeight.toFloat() else null
    }

    private fun parseXml(file: File): Map<String, Map<String, String>> = runCatching {
        file.inputStream().use { input ->
            val p = Xml.newPullParser()
            p.setInput(input, null)
            val out = HashMap<String, Map<String, String>>()
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    val m = HashMap<String, String>()
                    for (i in 0 until p.attributeCount) m[p.getAttributeName(i).lowercase()] = p.getAttributeValue(i)
                    out[p.name.lowercase()] = m
                }
                ev = p.next()
            }
            out
        }
    }.getOrDefault(emptyMap())
}
