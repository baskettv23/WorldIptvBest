package com.worldiptvbest.app.data.addons

import com.google.gson.Gson
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.data.db.AddonEntity
import com.worldiptvbest.app.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Add-on instalado con su manifiesto ya interpretado. */
data class InstalledAddon(val entity: AddonEntity, val manifest: AddonManifest) {
    val baseUrl: String get() = entity.url.removeSuffix("/manifest.json").trimEnd('/')
    val name: String get() = manifest.name ?: entity.name
}

class AddonRepository(base: OkHttpClient, private val db: AppDatabase) {
    private val gson = Gson()
    private val http = base.newBuilder().readTimeout(20, TimeUnit.SECONDS).build()

    val addons: Flow<List<AddonEntity>> = db.addons().observeAll()

    fun parse(e: AddonEntity): InstalledAddon? =
        runCatching { InstalledAddon(e, gson.fromJson(e.manifestJson, AddonManifest::class.java)) }.getOrNull()

    suspend fun enabled(): List<InstalledAddon> = db.addons().getAll().filter { it.enabled }.mapNotNull { parse(it) }

    /** Convierte stremio://, URLs sin manifest.json, etc. en la URL del manifiesto. */
    fun normalize(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("stremio://", true)) s = "https://" + s.substring("stremio://".length)
        if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "https://$s"
        s = s.substringBefore('#')
        if (!s.substringBefore('?').endsWith("/manifest.json")) s = s.trimEnd('/') + "/manifest.json"
        return s
    }

    suspend fun install(raw: String): Result<AddonManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val url = normalize(raw)
            val uri = runCatching { URI(url) }.getOrNull()
            if (uri?.host.isNullOrBlank()) throw ApiException("La dirección del add-on no es válida.")
            val text = get(url)
            val manifest = runCatching { gson.fromJson(text, AddonManifest::class.java) }.getOrNull()
            if (manifest?.id.isNullOrBlank() || manifest?.name.isNullOrBlank() || manifest?.resources.isNullOrEmpty()) {
                throw ApiException("No es un manifiesto de add-on válido (manifest.json).")
            }
            db.addons().upsert(
                AddonEntity(
                    url = url,
                    manifestId = manifest!!.id!!,
                    name = manifest.name!!,
                    manifestJson = text,
                    enabled = true,
                    installedAt = System.currentTimeMillis()
                )
            )
            manifest
        }.recoverCatching { throw if (it is ApiException) it else ApiException("Add-on: ${ErrorMapper.message(it)}") }
    }

    suspend fun refresh(e: AddonEntity): Result<AddonManifest> = install(e.url).onSuccess {
        db.addons().getAll().firstOrNull { it.url == e.url }?.let { cur -> db.addons().upsert(cur.copy(enabled = e.enabled, installedAt = e.installedAt)) }
    }

    suspend fun setEnabled(e: AddonEntity, enabled: Boolean) = db.addons().upsert(e.copy(enabled = enabled))
    suspend fun remove(e: AddonEntity) = db.addons().delete(e.url)

    // ---------------------------------------------------------------- Recursos

    private fun get(url: String): String {
        http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiException(ErrorMapper.httpMessage(r.code), r.code)
            return r.body?.string() ?: throw ApiException("Respuesta vacía.")
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("%3A", ":")

    /** Pide fuentes a todos los add-ons activos que las ofrezcan. tipo: movie | series. */
    suspend fun streams(type: String, id: String): Pair<List<AddonStreamResult>, List<String>> = withContext(Dispatchers.IO) {
        val candidates = enabled().filter { it.manifest.supports("stream", type, id) }
        if (candidates.isEmpty()) return@withContext emptyList<AddonStreamResult>() to listOf("Ningún add-on activo ofrece fuentes para este contenido.")
        val errors = mutableListOf<String>()
        val results = coroutineScope {
            candidates.map { a ->
                async {
                    val r = withTimeoutOrNull(20_000) {
                        runCatching {
                            val text = get("${a.baseUrl}/stream/$type/${enc(id)}.json")
                            gson.fromJson(text, StreamsResponse::class.java)?.streams.orEmpty().map { AddonStreamResult(a.name, it) }
                        }
                    }
                    when {
                        r == null -> { synchronized(errors) { errors += "${a.name}: tardó demasiado" }; emptyList() }
                        r.isFailure -> { synchronized(errors) { errors += "${a.name}: ${ErrorMapper.message(r.exceptionOrNull()!!)}" }; emptyList() }
                        else -> r.getOrThrow()
                    }
                }
            }.awaitAll().flatten()
        }
        results to errors
    }

    suspend fun catalog(a: InstalledAddon, c: AddonCatalog): Result<List<AddonMeta>> = withContext(Dispatchers.IO) {
        runCatching {
            val text = get("${a.baseUrl}/catalog/${c.type}/${enc(c.id)}.json")
            gson.fromJson(text, CatalogResponse::class.java)?.metas.orEmpty()
        }.recoverCatching { throw ApiException("${a.name}: ${ErrorMapper.message(it)}") }
    }

    /** Ficha de un elemento: primero el add-on indicado, luego cualquiera que ofrezca «meta». */
    suspend fun meta(type: String, id: String, preferredUrl: String?): Result<AddonMeta> = withContext(Dispatchers.IO) {
        val all = enabled()
        val ordered = all.sortedBy { if (it.entity.url == preferredUrl) 0 else 1 }.filter { it.manifest.supports("meta", type, id) }
        var lastError: Throwable? = null
        for (a in ordered) {
            try {
                val m = gson.fromJson(get("${a.baseUrl}/meta/$type/${enc(id)}.json"), MetaResponse::class.java)?.meta
                if (m != null) return@withContext Result.success(m)
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(ApiException(lastError?.let { ErrorMapper.message(it) } ?: "Ningún add-on ofrece la ficha de este contenido."))
    }
}
