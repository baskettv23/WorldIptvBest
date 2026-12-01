package com.worldiptvbest.app.data.iptv

import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.db.ChannelEntity
import com.worldiptvbest.app.data.db.FavoriteEntity
import com.worldiptvbest.app.data.db.HistoryEntity
import com.worldiptvbest.app.data.profiles.ProfileRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

/** Elemento reproducible común (canal, película, episodio, enlace de debrid…). */
data class Playable(
    val url: String,
    val title: String,
    val logo: String? = null,
    val type: String,
    val groupTitle: String? = null,
    val tvgId: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null
)

fun ChannelEntity.toPlayable() = Playable(url, name, logo, type, groupTitle, tvgId, userAgent, referrer)
fun FavoriteEntity.toPlayable() = Playable(url, name, logo, type, groupTitle, tvgId, userAgent, referrer)
fun HistoryEntity.toPlayable() = Playable(url, title, logo, type, null, tvgId, userAgent, referrer)

/** Favoritos e historial del perfil activo. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(private val db: AppDatabase, private val profiles: ProfileRepository) {
    val favorites: Flow<List<FavoriteEntity>> = profiles.activeId.flatMapLatest { db.favorites().observeAll(it) }
    val favoriteUrls: Flow<List<String>> = profiles.activeId.flatMapLatest { db.favorites().observeUrls(it) }
    val history: Flow<List<HistoryEntity>> = profiles.activeId.flatMapLatest { db.history().observeAll(it) }
    val continueWatching: Flow<List<HistoryEntity>> = profiles.activeId.flatMapLatest { db.history().observeContinueWatching(it) }

    private suspend fun pid() = profiles.currentId()

    suspend fun isFavorite(url: String): Boolean = db.favorites().exists(pid(), url)

    suspend fun toggleFavorite(p: Playable): Boolean {
        val id = pid()
        return if (db.favorites().exists(id, p.url)) {
            db.favorites().delete(id, p.url); false
        } else {
            db.favorites().upsert(
                FavoriteEntity(
                    profileId = id, url = p.url, name = p.title, logo = p.logo, type = p.type,
                    groupTitle = p.groupTitle, tvgId = p.tvgId, userAgent = p.userAgent, referrer = p.referrer
                )
            ); true
        }
    }

    suspend fun removeFavorite(url: String) = db.favorites().delete(pid(), url)

    suspend fun recordProgress(p: Playable, positionMs: Long, durationMs: Long) {
        db.history().upsert(
            HistoryEntity(
                profileId = pid(), url = p.url, title = p.title, logo = p.logo, type = p.type, tvgId = p.tvgId,
                userAgent = p.userAgent, referrer = p.referrer,
                positionMs = positionMs.coerceAtLeast(0), durationMs = durationMs.coerceAtLeast(0)
            )
        )
    }

    suspend fun resumePosition(url: String): Long {
        val h = db.history().get(pid(), url) ?: return 0
        return if (h.durationMs > 0 && h.positionMs < h.durationMs - 30_000) h.positionMs else 0
    }

    suspend fun deleteHistory(url: String) = db.history().delete(pid(), url)
    suspend fun clearHistory() = db.history().clear(pid())
    suspend fun deleteHistoryOlderThan(days: Int) =
        db.history().deleteOlderThan(pid(), System.currentTimeMillis() - days * 24L * 3600 * 1000)
}
