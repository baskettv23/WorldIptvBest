package com.worldiptvbest.app.core.net

import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Error devuelto por un servicio con un mensaje ya legible para el usuario. */
class ApiException(message: String, val code: Int? = null) : Exception(message)

/** Falta configurar algo (clave API, cuenta…) antes de usar una función. */
class MissingConfigException(message: String) : Exception(message)

/** Sesión caducada o credenciales revocadas. */
class AuthExpiredException(message: String) : Exception(message)

object ErrorMapper {
    fun message(t: Throwable): String = when (t) {
        is MissingConfigException -> t.message ?: "Falta configuración."
        is AuthExpiredException -> t.message ?: "La sesión ha caducado. Vuelve a conectar la cuenta."
        is ApiException -> t.message ?: "Error del servicio."
        is UnknownHostException -> "Sin conexión a Internet o el servidor no existe."
        is ConnectException -> "No se pudo conectar con el servidor."
        is SocketTimeoutException -> "El servidor tardó demasiado en responder."
        is SSLException -> "Error de seguridad (SSL) al conectar."
        is HttpException -> httpMessage(t.code())
        is IOException -> "Error de conexión: ${t.message ?: "desconocido"}"
        is IllegalArgumentException -> t.message ?: "Dato no válido."
        else -> t.message ?: "Error inesperado."
    }

    fun httpMessage(code: Int): String = when (code) {
        400 -> "Solicitud no válida (400)."
        401 -> "Credenciales no válidas o sesión caducada (401)."
        403 -> "Acceso denegado (403)."
        404 -> "No encontrado (404)."
        429 -> "Demasiadas solicitudes; espera un momento (429)."
        in 500..599 -> "El servicio no está disponible ahora mismo ($code)."
        else -> "Error HTTP $code."
    }
}
