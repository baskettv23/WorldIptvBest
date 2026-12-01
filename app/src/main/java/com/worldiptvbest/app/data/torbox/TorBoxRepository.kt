package com.worldiptvbest.app.data.torbox

import com.google.gson.Gson
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.AuthExpiredException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.net.MissingConfigException
import com.worldiptvbest.app.core.security.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class TorBoxRepository(base: OkHttpClient, private val secure: SecureStore) {

    private val gson = Gson()

    private val auth = Interceptor { chain ->
        val key = secure.get(SecureStore.TORBOX_KEY)
        val req = chain.request()
        if (key == null) chain.proceed(req)
        else chain.proceed(req.newBuilder().header("Authorization", "Bearer $key").build())
    }

    private val api: TorBoxApi = Retrofit.Builder()
        .baseUrl("https://api.torbox.app/v1/api/")
        .client(base.newBuilder().addInterceptor(auth).build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(TorBoxApi::class.java)

    val isConnected: Boolean get() = secure.get(SecureStore.TORBOX_KEY) != null

    /** Guarda la API key y la valida contra /user/me. Si no es válida, no se conserva. */
    suspend fun connect(apiKey: String): Result<TbUser> {
        val k = apiKey.trim()
        if (k.length < 20) return Result.failure(IllegalArgumentException("La API key de TorBox no parece válida."))
        secure.put(SecureStore.TORBOX_KEY, k)
        val r = user()
        if (r.isFailure) secure.remove(SecureStore.TORBOX_KEY)
        return r
    }

    fun disconnect() = secure.remove(SecureStore.TORBOX_KEY)

    private suspend fun <T> call(block: suspend TorBoxApi.() -> TbResponse<T>): Result<T?> = withContext(Dispatchers.IO) {
        if (!isConnected) return@withContext Result.failure(MissingConfigException("Configura tu API key de TorBox en Servicios Premium."))
        try {
            val r = api.block()
            if (!r.success) {
                Result.failure(ApiException("TorBox: ${r.detail ?: r.error ?: "error desconocido"}"))
            } else {
                Result.success(r.data)
            }
        } catch (e: HttpException) {
            val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
            val parsed = runCatching { gson.fromJson(body, TbResponse::class.java) }.getOrNull()
            val detail = parsed?.detail ?: parsed?.error
            Result.failure(
                when (e.code()) {
                    401, 403 -> if (parsed?.error == "BAD_TOKEN" || e.code() == 401)
                        AuthExpiredException("La API key de TorBox no es válida o fue revocada.")
                    else ApiException("TorBox: ${detail ?: "acceso denegado"}", e.code())
                    429 -> ApiException("TorBox: límite de solicitudes alcanzado; espera un momento.", 429)
                    else -> ApiException("TorBox: ${detail ?: ErrorMapper.httpMessage(e.code())}", e.code())
                }
            )
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(ApiException("TorBox: ${ErrorMapper.message(e)}"))
        }
    }

    suspend fun user(): Result<TbUser> = call { this.me() }.mapCatching { it ?: throw ApiException("TorBox devolvió una respuesta vacía.") }

    suspend fun torrents(): Result<List<TbTorrent>> = call { this.torrents() }.map { it.orEmpty() }

    suspend fun addMagnet(magnet: String): Result<TbCreated> {
        val m = magnet.trim()
        if (!m.startsWith("magnet:?", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("El enlace debe empezar por magnet:?"))
        }
        return call { this.createTorrent(m.toRequestBody("text/plain".toMediaType()), null) }.map { it ?: TbCreated() }
    }

    suspend fun addTorrentFile(fileName: String, bytes: ByteArray): Result<TbCreated> = call {
        val part = MultipartBody.Part.createFormData(
            "file", fileName, bytes.toRequestBody("application/x-bittorrent".toMediaType())
        )
        this.createTorrent(null, part)
    }.map { it ?: TbCreated() }

    suspend fun delete(torrentId: Long): Result<Unit> = call { this.control(TbControl(torrentId, "delete")) }.map { }

    /** Pide un enlace directo de descarga/reproducción para un archivo. */
    suspend fun downloadLink(torrentId: Long, fileId: Long): Result<String> {
        val key = secure.get(SecureStore.TORBOX_KEY) ?: return Result.failure(MissingConfigException("Configura tu API key de TorBox."))
        return call { this.requestDownload(key, torrentId, fileId) }.mapCatching { it ?: throw ApiException("TorBox no devolvió el enlace.") }
    }
}
