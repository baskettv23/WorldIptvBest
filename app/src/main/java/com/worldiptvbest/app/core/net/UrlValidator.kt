package com.worldiptvbest.app.core.net

import java.net.URI

object UrlValidator {
    private val allowedSchemes = setOf("http", "https")

    /** Valida una URL de lista M3U/M3U8 o de guía XMLTV. Devuelve la URL limpia o un error legible. */
    fun validate(raw: String, what: String = "La URL"): Result<String> {
        val s = raw.trim()
        if (s.isEmpty()) return Result.failure(IllegalArgumentException("$what está vacía."))
        if (s.length > 4096) return Result.failure(IllegalArgumentException("$what es demasiado larga."))
        if (s.any { it.isWhitespace() }) return Result.failure(IllegalArgumentException("$what no puede contener espacios."))
        val uri = try {
            URI(s)
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("$what no tiene un formato válido."))
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme !in allowedSchemes) {
            return Result.failure(IllegalArgumentException("$what debe empezar por http:// o https://."))
        }
        if (uri.host.isNullOrBlank()) return Result.failure(IllegalArgumentException("$what no tiene un servidor válido."))
        return Result.success(s)
    }

    fun isPlayable(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }
}
