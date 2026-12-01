package com.worldiptvbest.app.data.realdebrid

import com.google.gson.Gson
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.AuthExpiredException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.core.net.MissingConfigException
import com.worldiptvbest.app.core.security.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Integración oficial con Real-Debrid:
 *  - OAuth2 "device flow" con el client_id público para apps de código abierto.
 *  - Alternativa: token privado de https://real-debrid.com/apitoken
 *  - Renovación automática del token cuando caduca.
 */
class RealDebridRepository(base: OkHttpClient, private val secure: SecureStore) {

    sealed interface DeviceAuthState {
        data class WaitingUser(val userCode: String, val verificationUrl: String, val expiresAt: Long) : DeviceAuthState
        data object Authorized : DeviceAuthState
    }

    private val gson = Gson()

    private val oauth: RealDebridOAuthApi = Retrofit.Builder()
        .baseUrl("https://api.real-debrid.com/oauth/v2/")
        .client(base)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(RealDebridOAuthApi::class.java)

    private val authInterceptor = Interceptor { chain ->
        val token = secure.get(SecureStore.RD_ACCESS)
        val req = chain.request()
        if (token == null) chain.proceed(req)
        else chain.proceed(req.newBuilder().header("Authorization", "Bearer $token").build())
    }

    /** Si la API responde 401 y estamos en modo OAuth, renueva el token una vez y reintenta. */
    private val refreshAuthenticator = Authenticator { _, response ->
        if (secure.get(SecureStore.RD_MODE) != MODE_OAUTH) return@Authenticator null
        if (response.request.header("X-Rd-Retry") != null) return@Authenticator null
        val newToken = synchronized(this) { refreshTokenBlocking() } ?: return@Authenticator null
        response.request.newBuilder()
            .header("Authorization", "Bearer $newToken")
            .header("X-Rd-Retry", "1")
            .build()
    }

    private val api: RealDebridApi = Retrofit.Builder()
        .baseUrl("https://api.real-debrid.com/rest/1.0/")
        .client(base.newBuilder().addInterceptor(authInterceptor).authenticator(refreshAuthenticator).build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(RealDebridApi::class.java)

    val isConnected: Boolean get() = secure.get(SecureStore.RD_ACCESS) != null
    val mode: String? get() = secure.get(SecureStore.RD_MODE)

    // ---------- Autorización ----------

    /**
     * Inicia el flujo de dispositivo y emite el código que el usuario debe introducir en
     * real-debrid.com/device. Termina con Authorized cuando el usuario lo aprueba.
     */
    fun deviceAuthorization(): Flow<DeviceAuthState> = flow {
        val code = try {
            oauth.deviceCode(OPEN_SOURCE_CLIENT_ID)
        } catch (e: Exception) {
            throw ApiException("No se pudo iniciar la autorización: ${ErrorMapper.message(e)}")
        }
        val expiresAt = System.currentTimeMillis() + code.expiresIn * 1000L
        emit(DeviceAuthState.WaitingUser(code.userCode, code.directVerificationUrl ?: code.verificationUrl, expiresAt))

        var creds: RdCredentials? = null
        while (System.currentTimeMillis() < expiresAt) {
            delay(code.interval.coerceAtLeast(2) * 1000L)
            val resp = try {
                oauth.credentials(OPEN_SOURCE_CLIENT_ID, code.deviceCode)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null // fallo de red puntual: se reintenta
            }
            val body = resp?.body()
            if (resp != null && resp.isSuccessful && body?.clientId != null && body.clientSecret != null) {
                creds = body
                break
            }
        }
        val c = creds ?: throw ApiException("El código ha caducado. Vuelve a intentarlo.")
        val token = try {
            oauth.token(c.clientId!!, c.clientSecret!!, code.deviceCode)
        } catch (e: Exception) {
            throw ApiException("No se pudo obtener el token: ${ErrorMapper.message(e)}")
        }
        secure.put(SecureStore.RD_MODE, MODE_OAUTH)
        secure.put(SecureStore.RD_CLIENT_ID, c.clientId)
        secure.put(SecureStore.RD_CLIENT_SECRET, c.clientSecret)
        saveToken(token)
        emit(DeviceAuthState.Authorized)
    }

    /** Conecta con un token privado de la cuenta (sin renovación automática). */
    suspend fun connectWithApiToken(token: String): Result<RdUser> {
        val t = token.trim()
        if (t.length < 20) return Result.failure(IllegalArgumentException("El token no parece válido."))
        secure.put(SecureStore.RD_MODE, MODE_TOKEN)
        secure.put(SecureStore.RD_ACCESS, t)
        val result = user()
        if (result.isFailure) disconnect()
        return result
    }

    fun disconnect() {
        secure.remove(
            SecureStore.RD_MODE, SecureStore.RD_ACCESS, SecureStore.RD_REFRESH,
            SecureStore.RD_CLIENT_ID, SecureStore.RD_CLIENT_SECRET, SecureStore.RD_EXPIRES_AT
        )
    }

    private fun saveToken(token: RdToken) {
        secure.put(SecureStore.RD_ACCESS, token.accessToken)
        token.refreshToken?.let { secure.put(SecureStore.RD_REFRESH, it) }
        secure.putLong(SecureStore.RD_EXPIRES_AT, System.currentTimeMillis() + token.expiresIn * 1000L)
    }

    private fun refreshTokenBlocking(): String? {
        val id = secure.get(SecureStore.RD_CLIENT_ID) ?: return null
        val secret = secure.get(SecureStore.RD_CLIENT_SECRET) ?: return null
        val refresh = secure.get(SecureStore.RD_REFRESH) ?: return null
        return try {
            val resp = oauth.refreshCall(id, secret, refresh).execute()
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                saveToken(body); body.accessToken
            } else null
        } catch (e: Exception) {
            null
        }
    }

    // ---------- Llamadas ----------

    private suspend fun <T> call(block: suspend RealDebridApi.() -> T): Result<T> = withContext(Dispatchers.IO) {
        if (!isConnected) return@withContext Result.failure(MissingConfigException("Conecta tu cuenta de Real-Debrid en Servicios Premium."))
        // Renovación preventiva si el token está a punto de caducar
        if (mode == MODE_OAUTH) {
            val exp = secure.getLong(SecureStore.RD_EXPIRES_AT)
            if (exp > 0 && exp - System.currentTimeMillis() < 60_000) synchronized(refreshAuthenticator) { refreshTokenBlocking() }
        }
        try {
            Result.success(api.block())
        } catch (e: HttpException) {
            Result.failure(mapHttp(e.code(), e.response()?.errorBody()?.string()))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(ApiException("Real-Debrid: ${ErrorMapper.message(e)}"))
        }
    }

    private fun <T> Response<T>.orThrow(): Response<T> {
        if (!isSuccessful) throw HttpException(this)
        return this
    }

    private fun mapHttp(code: Int, body: String?): Exception {
        val err = runCatching { gson.fromJson(body, RdError::class.java) }.getOrNull()
        return when {
            code == 401 || err?.errorCode == 8 -> AuthExpiredException("La sesión de Real-Debrid ha caducado o fue revocada. Vuelve a conectar la cuenta.")
            code == 403 && err?.errorCode == 20 -> ApiException("Esta función requiere una cuenta Premium de Real-Debrid.", code)
            code == 403 -> ApiException("Real-Debrid denegó el acceso (${err?.error ?: "permiso denegado"}).", code)
            code == 503 -> ApiException("Real-Debrid no está disponible ahora mismo.", code)
            err?.error != null -> ApiException("Real-Debrid: ${err?.error} (código ${err?.errorCode})", code)
            else -> ApiException("Real-Debrid: ${ErrorMapper.httpMessage(code)}", code)
        }
    }

    suspend fun user() = call { this.user() }

    suspend fun torrents() = call { this.torrents().orThrow().body().orEmpty() }

    suspend fun torrentInfo(id: String) = call { this.torrentInfo(id) }

    suspend fun downloads() = call { this.downloads().orThrow().body().orEmpty() }

    /** Añade un magnet propio/autorizado y selecciona todos sus archivos. */
    suspend fun addMagnet(magnet: String): Result<RdAdded> {
        if (!magnet.trim().startsWith("magnet:?", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("El enlace debe empezar por magnet:?"))
        }
        return call {
            val added = this.addMagnet(magnet.trim())
            this.selectFiles(added.id)
            added
        }
    }

    /** Sube un archivo .torrent (p. ej. de Internet Archive) y selecciona todos sus archivos. */
    suspend fun addTorrentFile(bytes: ByteArray): Result<RdAdded> = call {
        val added = this.addTorrent(bytes.toRequestBody("application/x-bittorrent".toMediaType()))
        this.selectFiles(added.id)
        added
    }

    suspend fun delete(id: String) = call { this.deleteTorrent(id).orThrow(); Unit }

    /** Convierte un enlace del host en un enlace directo reproducible. */
    suspend fun unrestrict(link: String) = call { this.unrestrict(link) }

    companion object {
        /** Client ID público documentado por Real-Debrid para aplicaciones de código abierto. */
        const val OPEN_SOURCE_CLIENT_ID = "X245A4XAIBGVM"
        const val MODE_OAUTH = "oauth"
        const val MODE_TOKEN = "token"
    }
}
