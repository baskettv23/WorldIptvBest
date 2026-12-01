package com.worldiptvbest.app.data.transfer

import android.net.Uri
import com.google.gson.JsonParser
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.data.backup.BackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** Envía la configuración de este dispositivo a otro que muestre el QR de «Recibir configuración». */
class TransferClient(base: OkHttpClient, private val backup: BackupManager) {

    private val http = base.newBuilder()
        .cache(null)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    data class Target(val host: String, val port: Int, val token: String) {
        val label get() = "$host:$port"
    }

    /** Valida el contenido del QR: debe ser una dirección http de la red local con código. */
    fun parseQr(contents: String?): Result<Target> = runCatching {
        val uri = Uri.parse(contents?.trim().orEmpty())
        val host = uri.host
        val token = uri.getQueryParameter("t")
        if (uri.scheme != "http" || host.isNullOrBlank() || token.isNullOrBlank()) {
            throw ApiException("Este QR no es de World IptvBest. Abre «Recibir configuración» en la TV.")
        }
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
        if (addr == null || !(addr.isSiteLocalAddress || addr.isLinkLocalAddress)) {
            throw ApiException("El QR no apunta a un dispositivo de tu red local.")
        }
        Target(host, if (uri.port > 0) uri.port else LocalTransferServer.PREFERRED_PORT, token)
    }

    suspend fun send(target: Target, includeSecrets: Boolean): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = backup.buildJson(includeSecrets)
            val req = Request.Builder()
                .url("http://${target.host}:${target.port}/import?t=${Uri.encode(target.token)}")
                .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val msg = runCatching { JsonParser.parseString(text).asJsonObject.get("message")?.asString }.getOrNull()
                if (resp.isSuccessful) Result.success(msg ?: "Configuración enviada.")
                else Result.failure(ApiException(msg ?: ErrorMapper.httpMessage(resp.code)))
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(
                ApiException(
                    if (e is java.net.ConnectException || e is java.net.SocketTimeoutException)
                        "No se pudo conectar con la TV. Comprueba que ambos estén en la misma Wi-Fi y que la pantalla del QR siga abierta."
                    else ErrorMapper.message(e)
                )
            )
        }
    }
}
