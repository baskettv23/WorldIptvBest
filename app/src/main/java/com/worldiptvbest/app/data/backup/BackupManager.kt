package com.worldiptvbest.app.data.backup

import android.content.Context
import android.net.Uri
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.worldiptvbest.app.BuildConfig
import com.worldiptvbest.app.core.net.ApiException
import com.worldiptvbest.app.core.security.SecureStore
import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.db.FavoriteEntity
import com.worldiptvbest.app.data.db.SourceType
import com.worldiptvbest.app.data.iptv.PlaylistRepository
import com.worldiptvbest.app.data.profiles.ProfileRepository
import com.worldiptvbest.app.data.settings.AppSettings
import com.worldiptvbest.app.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copias de seguridad y transferencia de configuración en JSON: listas, favoritos, ajustes y,
 * solo si se pide expresamente (transferencia por QR), las claves de los servicios.
 * Los archivos de copia de seguridad nunca incluyen claves ni tokens.
 */
class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val playlists: PlaylistRepository,
    private val settings: SettingsRepository,
    private val secure: SecureStore,
    private val profiles: ProfileRepository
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

    data class RestoreReport(
        val playlistsAdded: Int,
        val playlistsSkipped: Int,
        val errors: List<String>,
        val favorites: Int,
        val secretsImported: Int = 0,
        val settingsImported: Boolean = false,
        /** Listas insertadas cuya descarga quedó pendiente (transferencia por QR). */
        val pendingRefresh: List<Long> = emptyList()
    )

    private val secretKeys = listOf(
        SecureStore.TMDB_KEY, SecureStore.TORBOX_KEY,
        SecureStore.RD_MODE, SecureStore.RD_ACCESS, SecureStore.RD_REFRESH,
        SecureStore.RD_CLIENT_ID, SecureStore.RD_CLIENT_SECRET
    )

    /** Genera el JSON de configuración. [includeSecrets] solo se usa para la transferencia directa por QR. */
    suspend fun buildJson(includeSecrets: Boolean): String = withContext(Dispatchers.IO) {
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
            add("profiles", gson.toJsonTree(profiles.getAll()))
            add("favorites", gson.toJsonTree(db.favorites().getAll()))
            add("settings", gson.toJsonTree(settings.current()))
            if (includeSecrets) {
                add("secrets", JsonObject().apply {
                    secretKeys.forEach { k -> secure.get(k)?.let { addProperty(k, it) } }
                    val exp = secure.getLong(SecureStore.RD_EXPIRES_AT)
                    if (exp > 0) addProperty(SecureStore.RD_EXPIRES_AT, exp)
                })
            }
        }
        gson.toJson(root)
    }

    suspend fun export(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val json = buildJson(includeSecrets = false)
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw ApiException("No se pudo crear el archivo de copia.")
            out.bufferedWriter().use { it.write(json) }
            playlists.getAll().size
        }
    }

    suspend fun restore(uri: Uri): Result<RestoreReport> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw ApiException("No se pudo leer el archivo.")
            applyJson(text, deferRefresh = false)
        }
    }

    /**
     * Aplica un JSON de configuración. Con [deferRefresh] las listas remotas se guardan sin
     * descargarlas y sus ids se devuelven en [RestoreReport.pendingRefresh].
     */
    suspend fun applyJson(text: String, deferRefresh: Boolean): RestoreReport = withContext(Dispatchers.IO) {
        val root = try {
            JsonParser.parseString(text).asJsonObject
        } catch (e: Exception) {
            throw ApiException("Los datos recibidos no son una configuración válida.")
        }
        if (root.get("app")?.asString != "WorldIptvBest") {
            throw ApiException("Los datos no pertenecen a World IptvBest.")
        }

        // Ajustes: se mezclan sobre los actuales, así solo cambia lo que venga en los datos.
        var settingsImported = false
        root.getAsJsonObject("settings")?.let { saved ->
            val base = gson.toJsonTree(settings.current()).asJsonObject
            saved.entrySet().forEach { (k, v) -> if (base.has(k) && !v.isJsonNull) base.add(k, v) }
            settings.restore(gson.fromJson(base, AppSettings::class.java))
            settingsImported = saved.size() > 0
        }

        var secrets = 0
        root.getAsJsonObject("secrets")?.let { s ->
            secretKeys.forEach { k ->
                s.get(k)?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }?.let { secure.put(k, it); secrets++ }
            }
            s.get(SecureStore.RD_EXPIRES_AT)?.takeIf { !it.isJsonNull }?.asLong?.let { secure.putLong(SecureStore.RD_EXPIRES_AT, it) }
        }

        // Perfiles: se reutilizan los que coinciden por nombre y emoji; el resto se crean.
        val profileMap = mutableMapOf<Long, Long>()
        val existingProfiles = profiles.getAll()
        root.getAsJsonArray("profiles")?.forEach { el ->
            runCatching {
                val o = el.asJsonObject
                val oldId = o.get("id").asLong
                val name = o.get("name")?.asString ?: "Perfil"
                val emoji = o.get("emoji")?.asString ?: "😎"
                val color = o.get("color")?.asLong ?: com.worldiptvbest.app.data.db.AppDatabase.DEFAULT_PROFILE_COLOR
                val match = existingProfiles.firstOrNull { it.name == name && it.emoji == emoji }
                profileMap[oldId] = match?.id ?: profiles.create(name, emoji, color)
            }
        }
        val activeProfile = profiles.currentId()

        var favCount = 0
        root.getAsJsonArray("favorites")?.forEach { el ->
            runCatching {
                val o = el.asJsonObject
                val oldProfile = o.get("profileId")?.takeIf { !it.isJsonNull }?.asLong
                val fav = FavoriteEntity(
                    profileId = oldProfile?.let { profileMap[it] } ?: activeProfile,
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
        val pending = mutableListOf<Long>()
        root.getAsJsonArray("playlists")?.forEach { el ->
            val p = runCatching { gson.fromJson(el, BackupPlaylist::class.java) }.getOrNull() ?: return@forEach
            val name = p.name ?: "Lista"
            val url = p.url
            val content = p.content
            when {
                p.sourceType == SourceType.URL && !url.isNullOrBlank() -> {
                    if (url in existing) {
                        skipped++
                    } else if (deferRefresh) {
                        playlists.insertUrl(name, url, p.epgUrl, p.userAgent)
                            .onSuccess { pending += it; added++ }
                            .onFailure { errors += "$name: ${it.message}" }
                    } else {
                        playlists.addFromUrl(name, url, p.epgUrl, p.userAgent)
                            .onSuccess { added++ }
                            .onFailure { errors += "$name: ${it.message}"; added++ }
                    }
                }
                !content.isNullOrBlank() -> {
                    playlists.addFromContent(name, content, p.epgUrl)
                        .onSuccess { added++ }
                        .onFailure { errors += "$name: ${it.message}" }
                }
                else -> skipped++
            }
        }
        RestoreReport(added, skipped, errors, favCount, secrets, settingsImported, pending)
    }

    companion object {
        const val FORMAT = 1
    }
}
