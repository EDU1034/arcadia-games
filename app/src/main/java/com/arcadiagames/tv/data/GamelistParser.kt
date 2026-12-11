package com.arcadiagames.tv.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File

data class GamelistEntry(
    val path: String,
    val name: String?,
    val desc: String?,
    val releaseDate: String?,
    val genre: String?,
    val players: String?,
    val developer: String?,
    val image: String?,
    val thumbnail: String?,
    val video: String?,
)

/**
 * Lê o gamelist.xml no padrão do EmulationStation / ES-DE / Skraper.
 * Retorna um mapa: nome do arquivo (minúsculo) -> dados do jogo.
 */
object GamelistParser {

    fun parse(file: File): Map<String, GamelistEntry> {
        if (!file.exists()) return emptyMap()
        return runCatching {
            file.inputStream().use { input ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(input, null)

                val result = HashMap<String, GamelistEntry>()
                var inGame = false
                var fields = HashMap<String, String>()
                var currentTag: String? = null

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "game") {
                                inGame = true
                                fields = HashMap()
                            } else if (inGame) {
                                currentTag = parser.name
                            }
                        }
                        XmlPullParser.TEXT -> {
                            val tag = currentTag
                            if (inGame && tag != null) {
                                fields[tag] = (fields[tag].orEmpty()) + parser.text
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "game") {
                                inGame = false
                                val path = fields["path"]?.trim()
                                if (!path.isNullOrEmpty()) {
                                    val key = path.substringAfterLast('/').lowercase()
                                    result[key] = GamelistEntry(
                                        path = path,
                                        name = fields["name"]?.trim(),
                                        desc = fields["desc"],
                                        releaseDate = fields["releasedate"]?.trim(),
                                        genre = fields["genre"]?.trim(),
                                        players = fields["players"]?.trim(),
                                        developer = fields["developer"]?.trim(),
                                        image = fields["image"]?.trim(),
                                        thumbnail = fields["thumbnail"]?.trim(),
                                        video = fields["video"]?.trim(),
                                    )
                                }
                            }
                            currentTag = null
                        }
                    }
                    event = parser.next()
                }
                result
            }
        }.getOrDefault(emptyMap())
    }
}
