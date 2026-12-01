package com.worldiptvbest.app.data.torrents

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/** Resultado de una fuente torrent legal. */
data class LegalTorrent(
    val id: String,
    val title: String,
    val sizeBytes: Long,
    val year: String?,
    val downloads: Long,
    val license: String?,
    val torrentUrl: String,
    val pageUrl: String,
    val availability: String,
    val source: String
)

internal data class IaSearch(@SerializedName("response") val response: IaResponse? = null)
internal data class IaResponse(
    @SerializedName("numFound") val numFound: Int = 0,
    @SerializedName("docs") val docs: List<IaDoc>? = null
)
internal data class IaDoc(
    @SerializedName("identifier") val identifier: String? = null,
    @SerializedName("title") val title: JsonElement? = null,
    @SerializedName("item_size") val itemSize: JsonElement? = null,
    @SerializedName("downloads") val downloads: JsonElement? = null,
    @SerializedName("year") val year: JsonElement? = null,
    @SerializedName("licenseurl") val licenseUrl: JsonElement? = null
)

internal interface ArchiveApi {
    @GET("advancedsearch.php")
    suspend fun search(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String>,
        @Query("rows") rows: Int,
        @Query("page") page: Int,
        @Query("sort[]") sort: String,
        @Query("output") output: String = "json"
    ): IaSearch
}

/**
 * Fuente torrent pública y legal: Internet Archive (archive.org).
 * Solo consulta colecciones de dominio público o con licencias Creative Commons.
 * Cada elemento ofrece un .torrent oficial con semilla web de archive.org.
 */
class ArchiveTorrentSource(private val http: OkHttpClient) {

    private val api: ArchiveApi = Retrofit.Builder()
        .baseUrl("https://archive.org/")
        .client(http)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ArchiveApi::class.java)

    enum class Category(val label: String, val mediatype: String) {
        MOVIES("Películas y vídeo", "movies"),
        AUDIO("Audio y música", "audio"),
        SOFTWARE("Software libre", "software")
    }

    suspend fun search(text: String, category: Category, page: Int = 1): Result<List<LegalTorrent>> =
        withContext(Dispatchers.IO) {
            val clean = text.trim().replace(Regex("""[\\"():^\[\]{}~*?]"""), " ").trim()
            val legal = "(licenseurl:*creativecommons* OR licenseurl:*publicdomain* OR collection:(feature_films OR prelinger OR classic_tv OR classic_cartoons OR silent_films OR publicdomainmovies OR opensource_audio OR librivoxaudio))"
            val q = buildString {
                if (clean.isNotEmpty()) append("($clean) AND ")
                append("mediatype:(${category.mediatype}) AND $legal")
            }
            try {
                val res = api.search(
                    query = q,
                    fields = listOf("identifier", "title", "item_size", "downloads", "year", "licenseurl"),
                    rows = 40,
                    page = page,
                    sort = "downloads desc"
                )
                val list = res.response?.docs.orEmpty().mapNotNull { d ->
                    val id = d.identifier ?: return@mapNotNull null
                    LegalTorrent(
                        id = id,
                        title = d.title.asText() ?: id,
                        sizeBytes = d.itemSize.asText()?.toLongOrNull() ?: 0L,
                        year = d.year.asText()?.take(4),
                        downloads = d.downloads.asText()?.toLongOrNull() ?: 0L,
                        license = d.licenseUrl.asText(),
                        torrentUrl = "https://archive.org/download/$id/${id}_archive.torrent",
                        pageUrl = "https://archive.org/details/$id",
                        availability = "Disponible · semilla web de Internet Archive",
                        source = "Internet Archive"
                    )
                }
                Result.success(list)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Result.failure(ApiException("Internet Archive: ${ErrorMapper.message(e)}"))
            }
        }

    /** Descarga el archivo .torrent oficial (no el contenido) para enviarlo a un servicio compatible. */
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

    private fun JsonElement?.asText(): String? = when {
        this == null || isJsonNull -> null
        isJsonArray -> asJsonArray.firstOrNull()?.takeIf { !it.isJsonNull }?.asString
        isJsonPrimitive -> asString
        else -> null
    }
}
