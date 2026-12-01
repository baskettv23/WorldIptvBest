package com.worldiptvbest.app.data.addons

import com.worldiptvbest.app.core.net.ErrorMapper
import com.worldiptvbest.app.data.db.ContentType
import com.worldiptvbest.app.data.iptv.Playable
import com.worldiptvbest.app.data.realdebrid.RealDebridRepository
import com.worldiptvbest.app.data.torbox.TorBoxRepository

/** Qué hacer con una fuente elegida. */
sealed interface StreamAction {
    data class Play(val playable: Playable) : StreamAction
    data class OpenExternal(val url: String) : StreamAction
    data class Message(val text: String) : StreamAction
}

/** Resuelve una fuente de add-on en algo reproducible (directo o a través de Real-Debrid / TorBox). */
class AddonPlayback(private val rd: RealDebridRepository, private val tb: TorBoxRepository) {

    suspend fun resolve(s: AddonStream, title: String, type: String): StreamAction {
        val contentType = if (type == "series") ContentType.SERIES else ContentType.MOVIE
        s.url?.let { url ->
            val headers = s.behaviorHints?.getAsJsonObject("proxyHeaders")?.getAsJsonObject("request")
            val ua = headers?.get("User-Agent")?.asString
            val ref = headers?.get("Referer")?.asString
            return if (url.startsWith("http", true)) StreamAction.Play(Playable(url, title, type = contentType, userAgent = ua, referrer = ref))
            else StreamAction.OpenExternal(url)
        }
        s.ytId?.let { return StreamAction.OpenExternal("https://www.youtube.com/watch?v=$it") }
        s.externalUrl?.let { return StreamAction.OpenExternal(it) }
        val hash = s.infoHash ?: return StreamAction.Message("Esta fuente no tiene un enlace reproducible.")
        val magnet = "magnet:?xt=urn:btih:$hash"
        return when {
            rd.isConnected -> viaRealDebrid(magnet, title, contentType)
            tb.isConnected -> viaTorBox(magnet, hash, s.fileIdx, title, contentType)
            else -> StreamAction.Message("Esta fuente es un torrent: conecta Real-Debrid o TorBox en Servicios Premium.")
        }
    }

    private suspend fun viaRealDebrid(magnet: String, title: String, type: String): StreamAction {
        val added = rd.addMagnet(magnet).getOrElse { return StreamAction.Message(ErrorMapper.message(it)) }
        val info = rd.torrentInfo(added.id).getOrElse { return StreamAction.Message(ErrorMapper.message(it)) }
        val links = info.links.orEmpty()
        if (info.status != "downloaded" || links.isEmpty()) {
            return StreamAction.Message("Añadido a Real-Debrid. Aún no está listo (${info.progress.toInt()}%); revisa Torrents → Tareas.")
        }
        for (link in links) {
            val u = rd.unrestrict(link).getOrNull() ?: continue
            val url = u.download ?: continue
            if (u.streamable == 1 || u.mimeType?.startsWith("video/") == true) {
                return StreamAction.Play(Playable(url, u.filename ?: title, type = type))
            }
        }
        return StreamAction.Message("Real-Debrid no devolvió ningún vídeo reproducible.")
    }

    private suspend fun viaTorBox(magnet: String, hash: String, fileIdx: Int?, title: String, type: String): StreamAction {
        val created = tb.addMagnet(magnet).getOrElse { return StreamAction.Message(ErrorMapper.message(it)) }
        val list = tb.torrents().getOrElse { return StreamAction.Message(ErrorMapper.message(it)) }
        val t = list.firstOrNull { it.id == created.torrentId } ?: list.firstOrNull { it.hash.equals(hash, true) }
            ?: return StreamAction.Message("Añadido a TorBox (en cola). Revisa Torrents → Tareas.")
        val ready = t.downloadFinished == true || t.downloadPresent == true
        if (!ready) return StreamAction.Message("Añadido a TorBox. Aún no está listo (${(t.progress * 100).toInt()}%); revisa Torrents → Tareas.")
        val videos = t.files.orEmpty().filter { it.isVideo }
        val file = fileIdx?.let { idx -> t.files.orEmpty().getOrNull(idx)?.takeIf { it.isVideo } } ?: videos.maxByOrNull { it.size }
            ?: return StreamAction.Message("El torrent no contiene vídeos.")
        val link = tb.downloadLink(t.id, file.id).getOrElse { return StreamAction.Message(ErrorMapper.message(it)) }
        return StreamAction.Play(Playable(link, file.shortName ?: file.name ?: title, type = type))
    }
}
