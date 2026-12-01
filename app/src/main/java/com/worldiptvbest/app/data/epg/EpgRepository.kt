package com.worldiptvbest.app.data.epg

import androidx.room.withTransaction
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.net.UrlValidator
import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.db.EpgProgramEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream

class EpgRepository(
    private val db: AppDatabase,
    private val http: OkHttpClient,
    private val cacheDir: File
) {
    val programCount: Flow<Int> = db.epg().observeCount()

    data class RefreshReport(val programs: Int, val sources: Int, val errors: List<String>)

    /**
     * Descarga todas las guías configuradas (global + por lista) y guarda solo los programas de
     * los canales presentes en las listas, en una ventana de -6 h a +3 días.
     */
    suspend fun refresh(globalUrl: String?): Result<RefreshReport> = withContext(Dispatchers.IO) {
        val urls = buildList {
            globalUrl?.takeIf { it.isNotBlank() }?.let { add(it.trim()) }
            db.playlists().getAll().filter { it.enabled }.mapNotNull { it.epgUrl }.forEach { add(it) }
        }.distinct()
        if (urls.isEmpty()) {
            return@withContext Result.failure(ApiException("No hay ninguna guía EPG configurada (ni global ni en tus listas)."))
        }
        val ids = db.channels().allTvgIds().toHashSet()
        if (ids.isEmpty()) {
            return@withContext Result.failure(ApiException("Tus listas no tienen canales con tvg-id; la guía no se puede asociar."))
        }
        val now = System.currentTimeMillis()
        val from = now - 6 * HOUR
        val to = now + 72 * HOUR
        val errors = mutableListOf<String>()
        var total = 0
        var okSources = 0
        val tmpFiles = mutableListOf<File>()
        try {
            // 1) Descargar fuera de la transacción
            urls.forEachIndexed { i, url ->
                val valid = UrlValidator.validate(url, "La URL EPG").getOrNull()
                if (valid == null) {
                    errors += "$url: URL no válida"; return@forEachIndexed
                }
                try {
                    val f = File(cacheDir, "epg_$i.tmp")
                    http.newCall(Request.Builder().url(valid).build()).execute().use { resp ->
                        if (!resp.isSuccessful) throw ApiException(ErrorMapper.httpMessage(resp.code))
                        val body = resp.body ?: throw ApiException("Respuesta vacía")
                        f.outputStream().use { out -> body.byteStream().copyTo(out) }
                    }
                    tmpFiles += f
                } catch (e: Exception) {
                    errors += "$url: ${ErrorMapper.message(e)}"
                }
            }
            if (tmpFiles.isEmpty()) {
                return@withContext Result.failure(ApiException("No se pudo descargar ninguna guía.\n" + errors.joinToString("\n")))
            }
            // 2) Sustituir los datos en una transacción
            db.withTransaction {
                db.epg().clear()
                val batch = ArrayList<EpgProgramEntity>(1000)
                for (f in tmpFiles) {
                    try {
                        openMaybeGzip(f.inputStream()).use { input ->
                            total += XmltvParser.parse(
                                input,
                                accept = { ch, start, stop -> ch in ids && stop >= from && start <= to }
                            ) { p ->
                                batch.add(p)
                                if (batch.size >= 1000) {
                                    db.epg().insertAll(batch.toList()); batch.clear()
                                }
                            }
                        }
                        okSources++
                    } catch (e: Exception) {
                        errors += "${f.name}: formato XMLTV no válido (${e.message})"
                    }
                }
                if (batch.isNotEmpty()) db.epg().insertAll(batch.toList())
            }
            Result.success(RefreshReport(total, okSources, errors))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(ApiException(ErrorMapper.message(e)))
        } finally {
            tmpFiles.forEach { it.delete() }
        }
    }

    suspend fun nowAndNext(channelId: String): List<EpgProgramEntity> = withContext(Dispatchers.IO) {
        db.epg().upcoming(channelId, System.currentTimeMillis(), 2)
    }

    suspend fun schedule(channelId: String, limit: Int = 12): List<EpgProgramEntity> = withContext(Dispatchers.IO) {
        db.epg().upcoming(channelId, System.currentTimeMillis(), limit)
    }

    suspend fun currentFor(channelIds: List<String>): Map<String, EpgProgramEntity> = withContext(Dispatchers.IO) {
        if (channelIds.isEmpty()) return@withContext emptyMap()
        channelIds.distinct().chunked(500).flatMap { db.epg().current(it, System.currentTimeMillis()) }
            .associateBy { it.channelId }
    }

    suspend fun clear() = withContext(Dispatchers.IO) { db.epg().clear() }

    private fun openMaybeGzip(raw: InputStream): InputStream {
        val buffered = BufferedInputStream(raw, 64 * 1024)
        buffered.mark(2)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered, 64 * 1024) else buffered
    }

    companion object {
        private const val HOUR = 3600_000L
    }
}
