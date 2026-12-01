package com.worldiptvbest.app.data.torbox

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

data class TbResponse<T>(
    @SerializedName("success") val success: Boolean = false,
    @SerializedName("error") val error: String? = null,
    @SerializedName("detail") val detail: String? = null,
    @SerializedName("data") val data: T? = null
)

data class TbUser(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("email") val email: String? = null,
    @SerializedName("plan") val plan: Int? = null,
    @SerializedName("total_downloaded") val totalDownloaded: Long? = null,
    @SerializedName("premium_expires_at") val premiumExpiresAt: String? = null,
    @SerializedName("cooldown_until") val cooldownUntil: String? = null,
    @SerializedName("created_at") val createdAt: String? = null
) {
    val planName: String
        get() = when (plan) {
            0 -> "Gratuito"
            1 -> "Essential"
            2 -> "Pro"
            3 -> "Standard"
            else -> "Desconocido"
        }
}

data class TbFile(
    @SerializedName("id") val id: Long,
    @SerializedName("name") val name: String? = null,
    @SerializedName("short_name") val shortName: String? = null,
    @SerializedName("size") val size: Long = 0,
    @SerializedName("mimetype") val mimetype: String? = null
) {
    val isVideo: Boolean
        get() = mimetype?.startsWith("video/") == true ||
            listOf(".mkv", ".mp4", ".avi", ".mov", ".m4v", ".webm", ".ts").any { (name ?: "").lowercase().endsWith(it) }
}

data class TbTorrent(
    @SerializedName("id") val id: Long,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("size") val size: Long = 0,
    @SerializedName("download_state") val downloadState: String? = null,
    @SerializedName("progress") val progress: Double = 0.0,
    @SerializedName("download_speed") val downloadSpeed: Long = 0,
    @SerializedName("seeds") val seeds: Int? = null,
    @SerializedName("eta") val eta: Long? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("download_finished") val downloadFinished: Boolean? = null,
    @SerializedName("download_present") val downloadPresent: Boolean? = null,
    @SerializedName("files") val files: List<TbFile>? = null
)

data class TbCreated(
    @SerializedName("torrent_id") val torrentId: Long? = null,
    @SerializedName("queued_id") val queuedId: Long? = null,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("name") val name: String? = null
)

data class TbControl(
    @SerializedName("torrent_id") val torrentId: Long,
    @SerializedName("operation") val operation: String
)

typealias TbAny = TbResponse<JsonElement>

fun tbStateLabel(state: String?): String = when (state?.lowercase()) {
    "downloading" -> "Descargando"
    "uploading" -> "Subiendo"
    "stalled (no seeds)", "stalled" -> "Detenido (sin fuentes)"
    "paused" -> "En pausa"
    "completed", "cached" -> "Listo"
    "metadl" -> "Obteniendo metadatos"
    "checkingresumedata" -> "Comprobando"
    "queued" -> "En cola"
    "error" -> "Error"
    null -> "Desconocido"
    else -> state
}
