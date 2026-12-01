package com.worldiptvbest.app.data.iptv

import java.io.BufferedReader

data class M3uEntry(
    val name: String,
    val url: String,
    val logo: String?,
    val group: String,
    val tvgId: String?,
    val tvgName: String?,
    val userAgent: String?,
    val referrer: String?
)

class M3uFormatException(message: String) : Exception(message)

/**
 * Parser en streaming de listas M3U / M3U8 extendidas.
 * Soporta atributos tvg-*, group-title, #EXTGRP, #EXTVLCOPT (user-agent/referrer)
 * y cabeceras estilo Kodi en la URL (url|User-Agent=...&Referer=...).
 */
object M3uParser {
    private val attrRegex = Regex("""([A-Za-z0-9_-]+)\s*=\s*"([^"]*)"""")

    class Result(val epgUrl: String?, val accepted: Int, val skipped: Int)

    suspend fun parse(reader: BufferedReader, onEntry: suspend (M3uEntry) -> Unit): Result {
        var epgUrl: String? = null
        var accepted = 0
        var skipped = 0
        var sawHeader = false
        var sawAnyExtinf = false

        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingName: String? = null
        var pendingGroup: String? = null
        var pendingUa: String? = null
        var pendingRef: String? = null

        var lineNo = 0
        while (true) {
            val raw = reader.readLine() ?: break
            lineNo++
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    sawHeader = true
                    val attrs = parseAttributes(line)
                    epgUrl = (attrs["url-tvg"] ?: attrs["x-tvg-url"] ?: attrs["tvg-url"])
                        ?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                }
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    sawAnyExtinf = true
                    val afterColon = line.substringAfter(':', "")
                    val commaIdx = findNameSeparator(afterColon)
                    val attrPart = if (commaIdx >= 0) afterColon.substring(0, commaIdx) else afterColon
                    pendingAttrs = parseAttributes(attrPart)
                    pendingName = if (commaIdx >= 0) afterColon.substring(commaIdx + 1).trim() else null
                }
                line.startsWith("#EXTGRP:", ignoreCase = true) -> pendingGroup = line.substringAfter(':').trim()
                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':')
                    val key = opt.substringBefore('=').trim().lowercase()
                    val value = opt.substringAfter('=', "").trim()
                    when (key) {
                        "http-user-agent" -> pendingUa = value
                        "http-referrer", "http-referer" -> pendingRef = value
                    }
                }
                line.startsWith("#") -> Unit // otras directivas (#KODIPROP, comentarios…)
                else -> {
                    var url = line
                    var ua = pendingUa
                    var ref = pendingRef
                    val pipe = url.indexOf('|')
                    if (pipe > 0) {
                        val headers = url.substring(pipe + 1)
                        url = url.substring(0, pipe)
                        headers.split('&').forEach { h ->
                            val k = h.substringBefore('=').trim().lowercase()
                            val v = java.net.URLDecoder.decode(h.substringAfter('=', ""), "UTF-8")
                            when (k) {
                                "user-agent" -> ua = v
                                "referer", "referrer" -> ref = v
                            }
                        }
                    }
                    val lower = url.lowercase()
                    if (lower.startsWith("http://") || lower.startsWith("https://")) {
                        val name = pendingName?.takeIf { it.isNotBlank() }
                            ?: pendingAttrs["tvg-name"]?.takeIf { it.isNotBlank() }
                            ?: url.substringAfterLast('/').substringBefore('?')
                        onEntry(
                            M3uEntry(
                                name = name.take(300),
                                url = url,
                                logo = pendingAttrs["tvg-logo"]?.takeIf { it.isNotBlank() },
                                group = (pendingAttrs["group-title"] ?: pendingGroup)?.takeIf { it.isNotBlank() } ?: "Sin categoría",
                                tvgId = pendingAttrs["tvg-id"]?.takeIf { it.isNotBlank() },
                                tvgName = pendingAttrs["tvg-name"]?.takeIf { it.isNotBlank() },
                                userAgent = ua?.takeIf { it.isNotBlank() } ?: pendingAttrs["user-agent"],
                                referrer = ref?.takeIf { it.isNotBlank() }
                            )
                        )
                        accepted++
                    } else {
                        skipped++
                    }
                    pendingAttrs = emptyMap(); pendingName = null; pendingGroup = null; pendingUa = null; pendingRef = null
                }
            }
            if (lineNo == 50 && !sawHeader && !sawAnyExtinf && accepted == 0) {
                throw M3uFormatException("El contenido no parece una lista M3U/M3U8 válida.")
            }
        }
        if (accepted == 0) {
            throw M3uFormatException(
                if (!sawHeader && !sawAnyExtinf) "El contenido no parece una lista M3U/M3U8 válida."
                else "La lista no contiene enlaces http/https reproducibles."
            )
        }
        return Result(epgUrl, accepted, skipped)
    }

    /** Busca la coma que separa atributos y nombre, ignorando comas dentro de comillas. */
    private fun findNameSeparator(s: String): Int {
        var inQuotes = false
        for (i in s.indices) {
            when (s[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun parseAttributes(s: String): Map<String, String> =
        attrRegex.findAll(s).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
}
