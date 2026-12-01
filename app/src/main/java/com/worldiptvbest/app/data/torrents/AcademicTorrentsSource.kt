package com.worldiptvbest.app.data.torrents

import android.util.Xml
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * Fuente torrent legal: Academic Torrents (academictorrents.com), red sin ánimo de lucro para
 * distribuir datasets, cursos, clases y artículos compartidos legítimamente.
 * Usa el índice público oficial (database.xml), se guarda en caché y se busca en el dispositivo.
 */
class AcademicTorrentsSource(private val http: OkHttpClient, dir: File) {

    val categories = listOf(
        "" to "Todo",
        "course" to "Cursos y clases",
        "dataset" to "Datasets",
        "paper" to "Artículos"
    )

    private val dbFile = File(dir, "academictorrents_db.xml")
    private val mutex = Mutex()

    suspend fun search(text: String, category: String, max: Int = 60): Result<List<LegalTorrent>> = withContext(Dispatchers.IO) {
        try {
            ensureDatabase()
            val words = text.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
            Result.success(scan(words, category.lowercase(), max))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(ApiException("Academic Torrents: ${ErrorMapper.message(e)}"))
        }
    }

    /** Descarga el índice oficial si no existe o tiene más de 3 días. Si falla, usa la copia anterior. */
    private suspend fun ensureDatabase() = mutex.withLock {
        val fresh = dbFile.exists() && System.currentTimeMillis() - dbFile.lastModified() < 3 * 24 * 3600_000L
        if (fresh) return@withLock
        val tmp = File(dbFile.parentFile, "academictorrents_db.tmp")
        try {
            http.newCall(Request.Builder().url(DATABASE_URL).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw ApiException(ErrorMapper.httpMessage(resp.code))
                val body = resp.body ?: throw ApiException("Respuesta vacía.")
                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            if (tmp.length() < 1024) throw ApiException("El índice descargado no es válido.")
            dbFile.delete()
            tmp.renameTo(dbFile)
        } catch (e: Exception) {
            tmp.delete()
            if (!dbFile.exists()) throw e
        }
    }

    private fun scan(words: List<String>, category: String, max: Int): List<LegalTorrent> {
        val out = ArrayList<LegalTorrent>()
        dbFile.inputStream().buffered(64 * 1024).use { input ->
            val parser = Xml.newPullParser()
            runCatching { parser.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, null)

            var inItem = false
            var title: String? = null
            var cat: String? = null
            var hash: String? = null
            var size = 0L
            var link: String? = null

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && out.size < max) {
                val name = parser.name?.substringAfter(':')?.lowercase()
                if (event == XmlPullParser.START_TAG) {
                    when (name) {
                        "item" -> {
                            inItem = true; title = null; cat = null; hash = null; size = 0L; link = null
                        }
                        "title" -> if (inItem) title = parser.nextText()?.trim()
                        "category" -> if (inItem) cat = parser.nextText()?.trim()
                        "infohash" -> if (inItem) hash = parser.nextText()?.trim()?.lowercase()
                        "size" -> if (inItem) size = parser.nextText()?.trim()?.toLongOrNull() ?: 0L
                        "link" -> if (inItem) link = parser.nextText()?.trim()
                    }
                } else if (event == XmlPullParser.END_TAG && name == "item") {
                    inItem = false
                    val t = title
                    val h = hash
                    if (t != null && h != null && h.length >= 32) {
                        val haystack = "${t.lowercase()} ${cat.orEmpty().lowercase()}"
                        val catOk = category.isEmpty() || cat.orEmpty().lowercase().contains(category)
                        if (catOk && words.all { haystack.contains(it) }) {
                            out += LegalTorrent(
                                id = "at-$h",
                                title = t,
                                sizeBytes = size,
                                year = null,
                                downloads = -1,
                                license = cat,
                                torrentUrl = "https://academictorrents.com/download/$h.torrent",
                                pageUrl = link ?: "https://academictorrents.com/details/$h",
                                availability = "Disponible · tracker público de Academic Torrents",
                                source = "Academic Torrents"
                            )
                        }
                    }
                }
                event = try {
                    parser.next()
                } catch (e: Exception) {
                    // Entrada con XML defectuoso: se detiene el análisis con lo encontrado hasta ahora.
                    XmlPullParser.END_DOCUMENT
                }
            }
        }
        return out
    }

    companion object {
        const val DATABASE_URL = "https://academictorrents.com/database.xml"
    }
}
