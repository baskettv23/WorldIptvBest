package com.worldiptvbest.app.data.epg

import android.util.Xml
import com.worldiptvbest.app.data.db.EpgProgramEntity
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Parser en streaming de guías XMLTV (<programme start stop channel><title/><desc/></programme>). */
object XmltvParser {

    suspend fun parse(
        input: InputStream,
        accept: (channelId: String, start: Long, stop: Long) -> Boolean,
        onProgram: suspend (EpgProgramEntity) -> Unit
    ): Int {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)

        var count = 0
        var channel: String? = null
        var start = 0L
        var stop = 0L
        var title: String? = null
        var desc: String? = null
        var inProgramme = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "programme" -> {
                        inProgramme = true
                        channel = parser.getAttributeValue(null, "channel")
                        start = parseDate(parser.getAttributeValue(null, "start"))
                        stop = parseDate(parser.getAttributeValue(null, "stop"))
                        title = null; desc = null
                    }
                    "title" -> if (inProgramme && title == null) title = parser.nextText()?.trim()
                    "desc" -> if (inProgramme && desc == null) desc = parser.nextText()?.trim()
                }
                XmlPullParser.END_TAG -> if (parser.name == "programme") {
                    inProgramme = false
                    val ch = channel
                    if (ch != null && start > 0 && stop > start && accept(ch, start, stop)) {
                        onProgram(EpgProgramEntity(channelId = ch, start = start, stop = stop, title = title ?: "—", description = desc))
                        count++
                    }
                }
            }
            event = parser.next()
        }
        return count
    }

    private val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmssZ", "yyyyMMddHHmmss", "yyyyMMddHHmm")

    fun parseDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0
        val s = raw.trim()
        for (f in formats) {
            val sdf = SimpleDateFormat(f, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val pos = ParsePosition(0)
            val d = sdf.parse(s, pos)
            if (d != null && pos.index > 0) return d.time
        }
        return 0
    }
}
