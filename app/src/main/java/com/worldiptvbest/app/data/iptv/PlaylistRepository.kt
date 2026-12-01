package com.worldiptvbest.app.data.iptv

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.net.HttpClients
import com.worldiptvbest.app.core.net.UrlValidator
import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.db.ChannelEntity
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.db.PlaylistEntity
import com.worldiptvbest.app.data.db.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.util.UUID

class PlaylistRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val http: OkHttpClient
) {
    private val playlistDir = File(context.filesDir, "playlists").apply { mkdirs() }

    val playlists: Flow<List<PlaylistEntity>> = db.playlists().observeAll()

    suspend fun getAll(): List<PlaylistEntity> = db.playlists().getAll()

    /** Añade una lista remota y la descarga. Si la descarga falla, la lista queda guardada con el error. */
    suspend fun addFromUrl(name: String, url: String, epgUrl: String?, userAgent: String?): Result<Int> =
        withContext(Dispatchers.IO) {
            val cleanUrl = UrlValidator.validate(url, "La URL de la lista").getOrElse { return@withContext Result.failure(it) }
            val cleanEpg = epgUrl?.takeIf { it.isNotBlank() }?.let {
                UrlValidator.validate(it, "La URL EPG").getOrElse { e -> return@withContext Result.failure(e) }
            }
            val id = db.playlists().insert(
                PlaylistEntity(
                    name = name.trim().ifBlank { Uri.parse(cleanUrl).host ?: "Lista IPTV" },
                    sourceType = SourceType.URL,
                    source = cleanUrl,
                    epgUrl = cleanEpg,
                    userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            refresh(id)
        }

    /** Guarda una lista remota sin descargarla todavía (se actualiza después). */
    suspend fun insertUrl(name: String, url: String, epgUrl: String?, userAgent: String?): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = UrlValidator.validate(url, "La URL de la lista").getOrThrow()
                val cleanEpg = epgUrl?.takeIf { it.isNotBlank() }?.let { UrlValidator.validate(it, "La URL EPG").getOrNull() }
                db.playlists().insert(
                    PlaylistEntity(
                        name = name.trim().ifBlank { Uri.parse(cleanUrl).host ?: "Lista IPTV" },
                        sourceType = SourceType.URL,
                        source = cleanUrl,
                        epgUrl = cleanEpg,
                        userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() }
                    )
                )
            }
        }

    /** Importa un archivo local (copiado al almacenamiento privado de la app para poder recargarlo). */
    suspend fun addFromFile(name: String, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri)
            val target = File(playlistDir, "${UUID.randomUUID()}.m3u")
            val input = context.contentResolver.openInputStream(uri)
                ?: throw ApiException("No se pudo abrir el archivo seleccionado.")
            input.use { copyLimited(it, target) }
            db.playlists().insert(
                PlaylistEntity(
                    name = name.trim().ifBlank { displayName?.substringBeforeLast('.') ?: "Lista local" },
                    sourceType = SourceType.FILE,
                    source = target.absolutePath
                )
            )
        }.fold(onSuccess = { refresh(it) }, onFailure = { Result.failure(it) })
    }

    /** Importa una lista local guardada en una copia de seguridad. */
    suspend fun addFromContent(name: String, content: String, epgUrl: String?): Result<Int> = withContext(Dispatchers.IO) {
        val target = File(playlistDir, "${UUID.randomUUID()}.m3u")
        target.writeText(content)
        val id = db.playlists().insert(
            PlaylistEntity(name = name, sourceType = SourceType.FILE, source = target.absolutePath, epgUrl = epgUrl)
        )
        refresh(id)
    }

    suspend fun update(
        id: Long,
        name: String,
        url: String?,
        epgUrl: String?,
        userAgent: String?,
        enabled: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val p = db.playlists().getById(id) ?: throw ApiException("La lista ya no existe.")
            val newSource = if (p.sourceType == SourceType.URL && url != null) {
                UrlValidator.validate(url, "La URL de la lista").getOrThrow()
            } else p.source
            val newEpg = epgUrl?.takeIf { it.isNotBlank() }?.let { UrlValidator.validate(it, "La URL EPG").getOrThrow() }
            db.playlists().update(
                p.copy(
                    name = name.trim().ifBlank { p.name },
                    source = newSource,
                    epgUrl = newEpg,
                    userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
                    enabled = enabled
                )
            )
        }
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        db.playlists().getById(id)?.let { db.playlists().update(it.copy(enabled = enabled)) }
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        val p = db.playlists().getById(id) ?: return@withContext
        if (p.sourceType == SourceType.FILE) File(p.source).takeIf { it.parentFile == playlistDir }?.delete()
        db.playlists().delete(id) // los canales se borran en cascada
    }

    suspend fun refreshAll(): List<Pair<PlaylistEntity, Result<Int>>> = withContext(Dispatchers.IO) {
        db.playlists().getAll().filter { it.enabled }.map { it to refresh(it.id) }
    }

    /** Descarga (o lee) la lista, la analiza y reemplaza su contenido de forma atómica. */
    suspend fun refresh(id: Long): Result<Int> = withContext(Dispatchers.IO) {
        val p = db.playlists().getById(id) ?: return@withContext Result.failure(ApiException("La lista ya no existe."))
        val tmp = File(context.cacheDir, "playlist_$id.tmp")
        try {
            val file = when (p.sourceType) {
                SourceType.URL -> {
                    download(p.source, p.userAgent, tmp); tmp
                }
                else -> File(p.source).also {
                    if (!it.exists()) throw ApiException("El archivo local de la lista ya no existe. Vuelve a importarlo.")
                }
            }
            var position = 0
            val batch = ArrayList<ChannelEntity>(BATCH)
            var parsed: M3uParser.Result? = null
            db.withTransaction {
                db.channels().deleteForPlaylist(id)
                BufferedReader(InputStreamReader(file.inputStream(), Charsets.UTF_8), 64 * 1024).use { reader ->
                    parsed = M3uParser.parse(reader) { e ->
                        val c = ContentClassifier.classify(e)
                        batch.add(
                            ChannelEntity(
                                playlistId = id,
                                name = e.name,
                                url = e.url,
                                logo = e.logo,
                                groupTitle = e.group,
                                tvgId = e.tvgId,
                                tvgName = e.tvgName,
                                type = c.type,
                                seriesName = if (c.type == ContentType.SERIES) c.seriesName else null,
                                season = c.season,
                                episode = c.episode,
                                year = c.year,
                                userAgent = e.userAgent ?: p.userAgent,
                                referrer = e.referrer,
                                position = position++
                            )
                        )
                        if (batch.size >= BATCH) {
                            db.channels().insertAll(batch.toList())
                            batch.clear()
                        }
                    }
                    if (batch.isNotEmpty()) db.channels().insertAll(batch.toList())
                }
                db.playlists().update(
                    p.copy(
                        itemCount = position,
                        lastUpdated = System.currentTimeMillis(),
                        lastError = null,
                        epgUrl = p.epgUrl ?: parsed?.epgUrl?.let { UrlValidator.validate(it).getOrNull() }
                    )
                )
            }
            Result.success(position)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val msg = if (e is M3uFormatException) e.message ?: "Formato no válido." else ErrorMapper.message(e)
            db.playlists().getById(id)?.let { db.playlists().update(it.copy(lastError = msg)) }
            Result.failure(ApiException(msg))
        } finally {
            tmp.delete()
        }
    }

    private fun download(url: String, userAgent: String?, target: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: HttpClients.userAgent)
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException("No se pudo descargar la lista: ${ErrorMapper.httpMessage(resp.code)}", resp.code)
            val body = resp.body ?: throw ApiException("El servidor devolvió una respuesta vacía.")
            body.byteStream().use { copyLimited(it, target) }
        }
    }

    private fun copyLimited(input: InputStream, target: File) {
        target.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_BYTES) throw ApiException("La lista supera el tamaño máximo permitido (300 MB).")
                out.write(buffer, 0, n)
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }

    /** Lee el contenido de una lista local (para copias de seguridad). */
    fun readLocalContent(p: PlaylistEntity, maxBytes: Long = 5L * 1024 * 1024): String? {
        if (p.sourceType != SourceType.FILE) return null
        val f = File(p.source)
        return if (f.exists() && f.length() <= maxBytes) f.readText() else null
    }

    companion object {
        private const val BATCH = 500
        private const val MAX_BYTES = 300L * 1024 * 1024
    }
}
