package com.worldiptvbest.app.data.backup

import android.content.Context
import android.net.Uri
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.worldiptvbest.app.BuildConfig
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.db.FavoriteEntity
import com.worldiptvbest.app.data.db.SourceType
import com.worldiptvbest.app.data.iptv.PlaylistRepository
import com.worldiptvbest.app.data.settings.AppSettings
import com.worldiptvbest.app.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copias de seguridad en JSON: listas, favoritos y ajustes.
 * Por seguridad NO se exportan claves API ni tokens (deben volver a configurarse).
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val playlists: PlaylistRepository,
    private val settings: SettingsRepository
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    data class BackupPlaylist(
        val name: String,
        val sourceType: String,
        val url: String?,
        val content: String?,
        val epgUrl: String?,
        val userAgent: String?,
        val enabled: Boolean
    )

    data class RestoreReport(val playlistsAdded: Int, val playlistsSkipped: Int, val errors: List<String>, val favorites: Int)

    suspend fun export(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val lists = playlists.getAll().map { p ->
                BackupPlaylist(
                    name = p.name,
                    sourceType = p.sourceType,
                    url = if (p.sourceType == SourceType.URL) p.source else null,
                    content = playlists.readLocalContent(p),
                    epgUrl = p.epgUrl,
                    userAgent = p.userAgent,
                    enabled = p.enabled
                )
            }
            val root = JsonObject().apply {
                addProperty("app", "WorldIptvBest")
                addProperty("format", FORMAT)
                addProperty("appVersion", BuildConfig.VERSION_NAME)
                addProperty("createdAt", System.currentTimeMillis())
                add("playlists", gson.toJsonTree(lists))
                add("favorites", gson.toJsonTree(db.favorites().getAll()))
                add("settings", gson.toJsonTree(settings.current()))
            }
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw ApiException("No se pudo crear el archivo de copia.")
            out.bufferedWriter().use { it.write(gson.toJson(root)) }
            lists.size
        }
    }

    suspend fun restore(uri: Uri): Result<RestoreReport> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw ApiException("No se pudo leer el archivo.")
            val root = try {
                JsonParser.parseString(text).asJsonObject
            } catch (e: Exception) {
                throw ApiException("El archivo no es una copia de seguridad válida.")
            }
            if (root.get("app")?.asString != "WorldIptvBest") {
                throw ApiException("El archivo no pertenece a World IptvBest.")
            }

            // Ajustes: se mezclan sobre los valores por defecto para tolerar campos nuevos o ausentes.
            root.getAsJsonObject("settings")?.let { saved ->
                val base = gson.toJsonTree(AppSettings()).asJsonObject
                saved.entrySet().forEach { (k, v) -> if (base.has(k) && !v.isJsonNull) base.add(k, v) }
                settings.restore(gson.fromJson(base, AppSettings::class.java))
            }

            var favCount = 0
            root.getAsJsonArray("favorites")?.forEach { el ->
                runCatching {
                    val o = el.asJsonObject
                    val fav = FavoriteEntity(
                        url = o.get("url").asString,
                        name = o.get("name")?.asString ?: "Sin nombre",
                        logo = o.get("logo")?.takeIf { !it.isJsonNull }?.asString,
                        type = o.get("type")?.asString ?: "LIVE",
                        groupTitle = o.get("groupTitle")?.takeIf { !it.isJsonNull }?.asString,
                        tvgId = o.get("tvgId")?.takeIf { !it.isJsonNull }?.asString,
                        userAgent = o.get("userAgent")?.takeIf { !it.isJsonNull }?.asString,
                        referrer = o.get("referrer")?.takeIf { !it.isJsonNull }?.asString
                    )
                    db.favorites().upsert(fav); favCount++
                }
            }

            val existing = playlists.getAll().map { it.source }.toSet()
            var added = 0
            var skipped = 0
            val errors = mutableListOf<String>()
            root.getAsJsonArray("playlists")?.forEach { el ->
                val p = runCatching { gson.fromJson(el, BackupPlaylist::class.java) }.getOrNull() ?: return@forEach
                val name = p.name ?: "Lista"
                when {
                    p.sourceType == SourceType.URL && !p.url.isNullOrBlank() -> {
                        if (p.url in existing) {
                            skipped++
                        } else {
                            playlists.addFromUrl(name, p.url, p.epgUrl, p.userAgent)
                                .onSuccess { added++ }
                                .onFailure { errors += "$name: ${it.message}"; added++ }
                        }
                    }
                    !p.content.isNullOrBlank() -> {
                        playlists.addFromContent(name, p.content, p.epgUrl)
                            .onSuccess { added++ }
                            .onFailure { errors += "$name: ${it.message}" }
                    }
                    else -> skipped++
                }
            }
            RestoreReport(added, skipped, errors, favCount)
        }
    }

    companion object {
        const val FORMAT = 1
    }
}
