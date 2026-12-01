package com.worldiptvbest.app.data.realdebrid

import com.google.gson.annotations.SerializedName

data class RdDeviceCode(
    @SerializedName("device_code") val deviceCode: String,
    @SerializedName("user_code") val userCode: String,
    @SerializedName("interval") val interval: Int = 5,
    @SerializedName("expires_in") val expiresIn: Int = 600,
    @SerializedName("verification_url") val verificationUrl: String = "https://real-debrid.com/device",
    @SerializedName("direct_verification_url") val directVerificationUrl: String? = null
)

data class RdCredentials(
    @SerializedName("client_id") val clientId: String? = null,
    @SerializedName("client_secret") val clientSecret: String? = null
)

data class RdToken(
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("expires_in") val expiresIn: Long = 3600,
    @SerializedName("token_type") val tokenType: String? = null,
    @SerializedName("refresh_token") val refreshToken: String? = null
)

data class RdUser(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("username") val username: String? = null,
    @SerializedName("email") val email: String? = null,
    @SerializedName("points") val points: Int? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("premium") val premiumSeconds: Long? = null,
    @SerializedName("expiration") val expiration: String? = null,
    @SerializedName("avatar") val avatar: String? = null
)

data class RdTorrent(
    @SerializedName("id") val id: String,
    @SerializedName("filename") val filename: String? = null,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("bytes") val bytes: Long = 0,
    @SerializedName("host") val host: String? = null,
    @SerializedName("progress") val progress: Double = 0.0,
    @SerializedName("status") val status: String? = null,
    @SerializedName("added") val added: String? = null,
    @SerializedName("links") val links: List<String>? = null,
    @SerializedName("speed") val speed: Long? = null,
    @SerializedName("seeders") val seeders: Int? = null
)

data class RdFile(
    @SerializedName("id") val id: Int,
    @SerializedName("path") val path: String? = null,
    @SerializedName("bytes") val bytes: Long = 0,
    @SerializedName("selected") val selected: Int = 0
)

data class RdTorrentInfo(
    @SerializedName("id") val id: String,
    @SerializedName("filename") val filename: String? = null,
    @SerializedName("bytes") val bytes: Long = 0,
    @SerializedName("progress") val progress: Double = 0.0,
    @SerializedName("status") val status: String? = null,
    @SerializedName("files") val files: List<RdFile>? = null,
    @SerializedName("links") val links: List<String>? = null
)

data class RdAdded(
    @SerializedName("id") val id: String,
    @SerializedName("uri") val uri: String? = null
)

data class RdUnrestricted(
    @SerializedName("id") val id: String? = null,
    @SerializedName("filename") val filename: String? = null,
    @SerializedName("mimeType") val mimeType: String? = null,
    @SerializedName("filesize") val filesize: Long = 0,
    @SerializedName("link") val link: String? = null,
    @SerializedName("host") val host: String? = null,
    @SerializedName("download") val download: String? = null,
    @SerializedName("streamable") val streamable: Int = 0
)

data class RdDownload(
    @SerializedName("id") val id: String,
    @SerializedName("filename") val filename: String? = null,
    @SerializedName("mimeType") val mimeType: String? = null,
    @SerializedName("filesize") val filesize: Long = 0,
    @SerializedName("link") val link: String? = null,
    @SerializedName("host") val host: String? = null,
    @SerializedName("download") val download: String? = null,
    @SerializedName("streamable") val streamable: Int = 0,
    @SerializedName("generated") val generated: String? = null
)

data class RdError(
    @SerializedName("error") val error: String? = null,
    @SerializedName("error_code") val errorCode: Int? = null
)

/** Traducción del estado de un torrent de Real-Debrid. */
fun rdStatusLabel(status: String?): String = when (status) {
    "magnet_error" -> "Error en el magnet"
    "magnet_conversion" -> "Convirtiendo magnet"
    "waiting_files_selection" -> "Esperando selección de archivos"
    "queued" -> "En cola"
    "downloading" -> "Descargando en Real-Debrid"
    "downloaded" -> "Listo"
    "error" -> "Error"
    "virus" -> "Virus detectado"
    "compressing" -> "Comprimiendo"
    "uploading" -> "Subiendo"
    "dead" -> "Sin fuentes"
    else -> status ?: "Desconocido"
}
