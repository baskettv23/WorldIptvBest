package com.worldiptvbest.app.data.transfer

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.data.backup.BackupManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Servidor HTTP mínimo en la red local para recibir la configuración desde el móvil (QR).
 * Solo funciona mientras la pantalla «Recibir configuración» está abierta y exige el código
 * aleatorio incluido en el QR.
 */
class LocalTransferServer(private val backup: BackupManager) {

    data class Session(val url: String, val ip: String, val port: Int, val token: String)

    sealed interface Event {
        data class Received(val from: String, val report: BackupManager.RestoreReport) : Event
        data class Failed(val from: String, val message: String) : Event
    }

    private var server: ServerSocket? = null
    private var job: Job? = null

    fun start(scope: CoroutineScope, onEvent: (Event) -> Unit): Session {
        stop()
        val ip = localIpv4() ?: throw IllegalStateException(
            "Este dispositivo no está conectado a una red Wi-Fi o Ethernet. Conéctalo a la misma red que tu móvil."
        )
        val socket = ServerSocket().apply {
            reuseAddress = true
            try {
                bind(InetSocketAddress(PREFERRED_PORT))
            } catch (e: Exception) {
                bind(InetSocketAddress(0))
            }
        }
        server = socket
        val token = newToken()
        val session = Session("http://$ip:${socket.localPort}/?t=$token", ip, socket.localPort, token)
        job = scope.launch(Dispatchers.IO) {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (e: Exception) {
                    break
                }
                launch(Dispatchers.IO) { handle(client, token, onEvent) }
            }
        }
        return session
    }

    fun stop() {
        job?.cancel()
        runCatching { server?.close() }
        server = null
    }

    // ------------------------------------------------------------------ HTTP

    private class Request(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>, val body: ByteArray)

    private suspend fun handle(client: Socket, token: String, onEvent: (Event) -> Unit) {
        client.use { s ->
            s.soTimeout = 30_000
            val from = s.inetAddress?.hostAddress ?: "desconocido"
            val req = try {
                readRequest(s.getInputStream())
            } catch (e: Exception) {
                respond(s, 400, "text/plain", "Solicitud no válida"); return
            }
            val authorized = constantEquals(req.query["t"].orEmpty(), token)
            when {
                req.method == "GET" && req.path == "/" -> {
                    if (authorized) respond(s, 200, "text/html; charset=utf-8", formPage(token))
                    else respond(s, 403, "text/html; charset=utf-8", page("Código no válido", "<p>Escanea de nuevo el código QR que aparece en la TV.</p>"))
                }
                req.method == "POST" && req.path == "/import" -> {
                    if (!authorized) {
                        respond(s, 403, "application/json", """{"ok":false,"message":"Código no válido. Vuelve a escanear el QR."}"""); return
                    }
                    val result = apply(req.body.toString(Charsets.UTF_8), from, onEvent)
                    val json = JsonObject().apply { addProperty("ok", result.first); addProperty("message", result.second) }
                    respond(s, if (result.first) 200 else 422, "application/json; charset=utf-8", json.toString())
                }
                req.method == "POST" && req.path == "/form" -> {
                    if (!authorized) {
                        respond(s, 403, "text/html; charset=utf-8", page("Código no válido", "<p>Escanea de nuevo el código QR de la TV.</p>")); return
                    }
                    val fields = parseForm(req.body.toString(Charsets.UTF_8))
                    val result = apply(formToJson(fields), from, onEvent)
                    respond(
                        s, 200, "text/html; charset=utf-8",
                        page(if (result.first) "¡Listo!" else "No se pudo aplicar", "<p>${escape(result.second)}</p><p><a href=\"/?t=$token\">Enviar algo más</a></p>")
                    )
                }
                else -> respond(s, 404, "text/plain", "No encontrado")
            }
        }
    }

    private suspend fun apply(json: String, from: String, onEvent: (Event) -> Unit): Pair<Boolean, String> = try {
        val report = backup.applyJson(json, deferRefresh = true)
        onEvent(Event.Received(from, report))
        val parts = buildList {
            add("${report.playlistsAdded} lista(s)")
            add("${report.favorites} favorito(s)")
            if (report.secretsImported > 0) add("${report.secretsImported} clave(s)")
            if (report.settingsImported) add("ajustes")
        }
        true to ("Recibido en la TV: " + parts.joinToString(", ") + ".")
    } catch (e: Exception) {
        val msg = ErrorMapper.message(e)
        onEvent(Event.Failed(from, msg))
        false to msg
    }

    private fun readRequest(input: InputStream): Request {
        val head = ByteArrayOutputStream()
        var last4 = 0
        while (true) {
            val b = input.read()
            if (b < 0) throw IllegalStateException("Conexión cerrada")
            head.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
            if (head.size() > 16 * 1024) throw IllegalStateException("Cabeceras demasiado grandes")
        }
        val lines = head.toString(Charsets.ISO_8859_1.name()).split("\r\n").filter { it.isNotEmpty() }
        val (method, target) = lines.first().split(" ").let { it[0] to it.getOrElse(1) { "/" } }
        val headers = lines.drop(1).mapNotNull { l ->
            val i = l.indexOf(':'); if (i <= 0) null else l.substring(0, i).trim().lowercase() to l.substring(i + 1).trim()
        }.toMap()
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        if (length > MAX_BODY) throw IllegalStateException("Cuerpo demasiado grande")
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) break
            read += n
        }
        val path = target.substringBefore('?')
        val query = parseForm(target.substringAfter('?', ""))
        return Request(method.uppercase(), path, query, headers, body)
    }

    private fun respond(s: Socket, code: Int, type: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = when (code) { 200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"; else -> "Error" }
        val header = "HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        runCatching {
            s.getOutputStream().apply { write(header.toByteArray(Charsets.ISO_8859_1)); write(bytes); flush() }
        }
    }

    private fun parseForm(s: String): Map<String, String> = s.split('&').filter { it.contains('=') }.associate {
        URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
    }

    /** Convierte los campos del formulario web en el formato de configuración de la app. */
    private fun formToJson(f: Map<String, String>): String {
        val root = JsonObject().apply { addProperty("app", "WorldIptvBest"); addProperty("format", BackupManager.FORMAT) }
        val m3u = f["m3u"].orEmpty().trim()
        if (m3u.isNotEmpty()) {
            root.add("playlists", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("name", f["name"].orEmpty().trim())
                    addProperty("sourceType", "URL")
                    addProperty("url", m3u)
                    f["epg"]?.trim()?.takeIf { it.isNotEmpty() }?.let { addProperty("epgUrl", it) }
                    addProperty("enabled", true)
                })
            })
        }
        val secrets = JsonObject()
        f["tmdb"]?.trim()?.takeIf { it.isNotEmpty() }?.let { secrets.addProperty("tmdb_key", it) }
        f["torbox"]?.trim()?.takeIf { it.isNotEmpty() }?.let { secrets.addProperty("torbox_key", it) }
        f["rd"]?.trim()?.takeIf { it.isNotEmpty() }?.let { secrets.addProperty("rd_access_token", it); secrets.addProperty("rd_mode", "token") }
        if (secrets.size() > 0) root.add("secrets", secrets)
        return root.toString()
    }

    private fun formPage(token: String) = page(
        "Enviar a World IptvBest",
        """
        <p>Rellena solo lo que quieras pasar a la TV. Todo viaja por tu red local.</p>
        <form method="post" action="/form?t=$token">
          <label>Nombre de la lista</label><input name="name" placeholder="Mi lista">
          <label>URL de la lista M3U/M3U8</label><input name="m3u" type="url" placeholder="http://...">
          <label>URL EPG XMLTV (opcional)</label><input name="epg" type="url">
          <label>Clave TMDB (opcional)</label><input name="tmdb" autocomplete="off">
          <label>API key de TorBox (opcional)</label><input name="torbox" autocomplete="off">
          <label>Token privado de Real-Debrid (opcional)</label><input name="rd" autocomplete="off">
          <button type="submit">Enviar a la TV</button>
        </form>
        <p class="tip">¿Tienes World IptvBest en el móvil? Mejor usa <b>Ajustes → Enviar configuración a la TV (QR)</b> para pasar todas tus listas, favoritos y ajustes de una vez.</p>
        """.trimIndent()
    )

    private fun page(title: String, content: String) = """
        <!DOCTYPE html><html lang="es"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <title>${escape(title)}</title>
        <style>
          body{margin:0;font-family:system-ui,sans-serif;background:#05060A;color:#fff;padding:20px}
          h1{font-size:22px;background:linear-gradient(90deg,#1E90FF,#7B2FF7);-webkit-background-clip:text;color:transparent}
          label{display:block;margin-top:14px;font-size:14px;color:#9AA3B5}
          input{width:100%;box-sizing:border-box;padding:12px;margin-top:6px;border-radius:12px;border:1px solid #2A3142;background:#0D1018;color:#fff;font-size:16px}
          button{margin-top:20px;width:100%;padding:14px;border:0;border-radius:14px;font-size:16px;font-weight:700;color:#fff;background:linear-gradient(90deg,#1E90FF,#7B2FF7)}
          a{color:#5CB3FF}.tip{margin-top:24px;font-size:13px;color:#9AA3B5}
        </style></head><body><h1>WORLD IPTVBEST</h1><h2>${escape(title)}</h2>$content</body></html>
    """.trimIndent()

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun constantEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun newToken(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        return (1..8).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
    }

    companion object {
        const val PREFERRED_PORT = 8765
        private const val MAX_BODY = 20 * 1024 * 1024

        /** IPv4 privada del dispositivo en la red local (Wi-Fi o Ethernet). */
        fun localIpv4(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }
}
