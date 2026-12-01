package com.worldiptvbest.app.data.tmdb

import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.net.MissingConfigException
import com.worldiptvbest.app.core.security.SecureStore
import com.worldiptvbest.app.data.iptv.ContentClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class TmdbRepository(base: OkHttpClient, private val secure: SecureStore) {

    private val authInterceptor = Interceptor { chain ->
        val key = secure.get(SecureStore.TMDB_KEY)
        val original = chain.request()
        if (key.isNullOrBlank()) return@Interceptor chain.proceed(original)
        val request = if (isBearer(key)) {
            // Token de lectura v4 (JWT)
            original.newBuilder().header("Authorization", "Bearer $key").build()
        } else {
            // Clave API v3
            original.newBuilder().url(original.url.newBuilder().addQueryParameter("api_key", key).build()).build()
        }
        chain.proceed(request)
    }

    private val api: TmdbApi = Retrofit.Builder()
        .baseUrl("https://api.themoviedb.org/3/")
        .client(base.newBuilder().addInterceptor(authInterceptor).build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(TmdbApi::class.java)

    private val matchCache = ConcurrentHashMap<String, TmdbItem?>()

    val isConfigured: Boolean get() = !secure.get(SecureStore.TMDB_KEY).isNullOrBlank()

    fun saveKey(key: String?) {
        secure.put(SecureStore.TMDB_KEY, key)
        matchCache.clear()
    }

    fun hasKey() = isConfigured

    /** Idioma de las fichas según el idioma de la app. */
    val language: String
        get() {
            val l = Locale.getDefault()
            return when (l.language) {
                "es" -> if (l.country.isNullOrBlank()) "es-ES" else "es-${l.country}"
                "en" -> "en-US"
                else -> l.toLanguageTag()
            }
        }

    private suspend fun <T> call(block: suspend TmdbApi.() -> T): Result<T> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(MissingConfigException("Configura tu clave de TMDB en Ajustes → TMDB."))
        try {
            Result.success(api.block())
        } catch (e: HttpException) {
            val msg = when (e.code()) {
                401 -> "La clave de TMDB no es válida o fue revocada."
                404 -> "TMDB no tiene este título."
                else -> "TMDB: ${ErrorMapper.httpMessage(e.code())}"
            }
            Result.failure(ApiException(msg, e.code()))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(ApiException("TMDB: ${ErrorMapper.message(e)}"))
        }
    }

    suspend fun verifyKey(): Result<Boolean> = call { this.authentication().success }

    suspend fun trending(type: String = "all") = call { this.trending(type, language).results.orEmpty() }
    suspend fun popular(type: String) = call { this.popular(type, language).results.orEmpty().map { it.copy(mediaType = type) } }
    suspend fun topRated(type: String) = call { this.topRated(type, language).results.orEmpty().map { it.copy(mediaType = type) } }
    suspend fun genres(type: String) = call { this.genres(type, language).genres.orEmpty() }

    suspend fun search(query: String, page: Int = 1) = call {
        searchMulti(query, language, page).results.orEmpty().filter { it.mediaType == "movie" || it.mediaType == "tv" }
    }

    /** Búsqueda avanzada: tipo, género, año, puntuación mínima y orden. */
    suspend fun discover(
        type: String,
        genreId: Int?,
        year: Int?,
        minRating: Double?,
        sortBy: String,
        page: Int = 1
    ) = call {
        val votes = if (sortBy.startsWith("vote_average")) 200 else null
        val res = if (type == "tv") {
            discoverTv(language, genreId?.toString(), year, minRating, sortBy, votes, page)
        } else {
            discoverMovies(language, genreId?.toString(), year, minRating, sortBy, votes, page)
        }
        res.results.orEmpty().map { it.copy(mediaType = type) }
    }

    suspend fun details(type: String, id: Int) = call { if (type == "tv") this.tv(id, language) else this.movie(id, language) }

    suspend fun season(tvId: Int, seasonNumber: Int) = call { this.season(tvId, seasonNumber, language) }

    /**
     * Busca la mejor coincidencia en TMDB para un título de una lista IPTV.
     * Devuelve null si no hay clave configurada o no hay resultados.
     */
    suspend fun match(rawTitle: String, type: String, year: Int?): TmdbItem? {
        if (!isConfigured) return null
        val clean = ContentClassifier.cleanTitle(rawTitle)
        if (clean.length < 2) return null
        val cacheKey = "$type|$clean|$year"
        if (matchCache.containsKey(cacheKey)) return matchCache[cacheKey]
        val result = call {
            val r = if (type == "tv") this.search("tv", clean, language, firstAirDateYear = year) else this.search("movie", clean, language, year = year)
            val list = r.results.orEmpty()
            if (list.isEmpty() && year != null) {
                (if (type == "tv") this.search("tv", clean, language) else this.search("movie", clean, language)).results.orEmpty()
            } else list
        }.getOrNull()?.firstOrNull()?.copy(mediaType = type)
        if (result != null) matchCache[cacheKey] = result
        return result
    }

    companion object {
        fun isBearer(key: String) = key.startsWith("eyJ") && key.length > 60
    }
}
