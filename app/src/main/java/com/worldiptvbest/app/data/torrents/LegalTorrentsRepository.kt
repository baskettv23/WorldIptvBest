package com.worldiptvbest.app.data.torrents

import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** Motores de búsqueda de torrents legales disponibles. */
enum class TorrentEngine(val label: String) {
    ARCHIVE("Internet Archive"),
    ACADEMIC("Academic Torrents")
}

/** Agrupa los motores legales y la descarga de archivos .torrent oficiales. */
class LegalTorrentsRepository(private val http: OkHttpClient, filesDir: File) {
    val archive = ArchiveTorrentSource(http)
    val academic = AcademicTorrentsSource(http, filesDir)

    fun categories(engine: TorrentEngine): List<Pair<String, String>> = when (engine) {
        TorrentEngine.ARCHIVE -> ArchiveTorrentSource.Category.entries.map { it.name to it.label }
        TorrentEngine.ACADEMIC -> academic.categories
    }

    fun defaultCategory(engine: TorrentEngine): String = categories(engine).first().first

    suspend fun search(engine: TorrentEngine, query: String, category: String): Result<List<LegalTorrent>> = when (engine) {
        TorrentEngine.ARCHIVE -> {
            val cat = ArchiveTorrentSource.Category.entries.firstOrNull { it.name == category } ?: ArchiveTorrentSource.Category.MOVIES
            archive.search(query, cat)
        }
        TorrentEngine.ACADEMIC -> academic.search(query, category)
    }

    /** Descarga el archivo .torrent (no el contenido) para enviarlo a Real-Debrid o TorBox. */
    suspend fun fetchTorrentFile(t: LegalTorrent): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(t.torrentUrl).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw ApiException("No se pudo obtener el .torrent: ${ErrorMapper.httpMessage(resp.code)}")
                val bytes = resp.body?.bytes() ?: throw ApiException("El .torrent está vacío.")
                if (bytes.isEmpty() || bytes[0] != 'd'.code.toByte()) throw ApiException("El archivo recibido no es un .torrent válido.")
                bytes
            }
        }
    }
}
