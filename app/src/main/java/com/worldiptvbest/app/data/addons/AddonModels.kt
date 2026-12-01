package com.worldiptvbest.app.data.addons

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

/** Protocolo de add-ons compatible con Stremio: https://github.com/Stremio/stremio-addon-sdk */
data class AddonManifest(
    @SerializedName("id") val id: String? = null,
    @SerializedName("version") val version: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("logo") val logo: String? = null,
    @SerializedName("types") val types: List<String>? = null,
    @SerializedName("resources") val resources: List<JsonElement>? = null,
    @SerializedName("catalogs") val catalogs: List<AddonCatalog>? = null,
    @SerializedName("idPrefixes") val idPrefixes: List<String>? = null
) {
    /** ¿El add-on ofrece [resource] para este tipo e id? */
    fun supports(resource: String, type: String, id: String? = null): Boolean {
        for (r in resources.orEmpty()) {
            val (name, rTypes, rPrefixes) = when {
                r.isJsonPrimitive -> Triple(r.asString, types, idPrefixes)
                r.isJsonObject -> {
                    val o = r.asJsonObject
                    Triple(
                        o.get("name")?.asString,
                        o.getAsJsonArray("types")?.map { it.asString } ?: types,
                        o.getAsJsonArray("idPrefixes")?.map { it.asString } ?: idPrefixes
                    )
                }
                else -> Triple(null, null, null)
            }
            if (name != resource) continue
            if (rTypes != null && type !in rTypes) continue
            if (id != null && rPrefixes != null && rPrefixes.none { id.startsWith(it) }) continue
            return true
        }
        return false
    }

    val resourceNames: List<String>
        get() = resources.orEmpty().mapNotNull {
            when {
                it.isJsonPrimitive -> it.asString
                it.isJsonObject -> it.asJsonObject.get("name")?.asString
                else -> null
            }
        }
}

data class AddonCatalog(
    @SerializedName("type") val type: String,
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("extra") val extra: List<JsonElement>? = null
) {
    /** Catálogos que exigen un parámetro (p. ej. búsqueda) no se pueden listar sin él. */
    val requiresExtra: Boolean
        get() = extra.orEmpty().any { it.isJsonObject && it.asJsonObject.get("isRequired")?.asBoolean == true }
}

data class AddonStream(
    @SerializedName("name") val name: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("infoHash") val infoHash: String? = null,
    @SerializedName("fileIdx") val fileIdx: Int? = null,
    @SerializedName("externalUrl") val externalUrl: String? = null,
    @SerializedName("ytId") val ytId: String? = null,
    @SerializedName("behaviorHints") val behaviorHints: JsonObject? = null
) {
    val label: String get() = listOfNotNull(name, title ?: description).joinToString("\n").ifBlank { "Fuente" }
    val kind: String
        get() = when {
            url != null -> "Directo"
            infoHash != null -> "Torrent (necesita Real-Debrid o TorBox)"
            ytId != null -> "YouTube"
            externalUrl != null -> "Enlace externo"
            else -> "Desconocido"
        }
}

data class StreamsResponse(@SerializedName("streams") val streams: List<AddonStream>? = null)

data class AddonVideo(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("season") val season: Int? = null,
    @SerializedName("episode") val episode: Int? = null,
    @SerializedName("released") val released: String? = null,
    @SerializedName("thumbnail") val thumbnail: String? = null,
    @SerializedName("overview") val overview: String? = null
)

data class AddonMeta(
    @SerializedName("id") val id: String,
    @SerializedName("type") val type: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("poster") val poster: String? = null,
    @SerializedName("background") val background: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("releaseInfo") val releaseInfo: String? = null,
    @SerializedName("imdbRating") val imdbRating: String? = null,
    @SerializedName("genres") val genres: List<String>? = null,
    @SerializedName("videos") val videos: List<AddonVideo>? = null
)

data class MetaResponse(@SerializedName("meta") val meta: AddonMeta? = null)
data class CatalogResponse(@SerializedName("metas") val metas: List<AddonMeta>? = null)

/** Una fuente con el add-on que la ofreció. */
data class AddonStreamResult(val addonName: String, val stream: AddonStream)
