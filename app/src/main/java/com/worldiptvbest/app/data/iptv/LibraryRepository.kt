package com.worldiptvbest.app.data.iptv

import com.worldiptvbest.app.data.db.AppDatabase
import com.worldiptvbest.app.data.db.ChannelEntity
import com.worldiptvbest.app.data.db.FavoriteEntity
import com.worldiptvbest.app.data.db.HistoryEntity
import kotlinx.coroutines.flow.Flow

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

class LibraryRepository(private val db: AppDatabase) {
    val favorites: Flow<List<FavoriteEntity>> = db.favorites().observeAll()
    val favoriteUrls: Flow<List<String>> = db.favorites().observeUrls()
    val history: Flow<List<HistoryEntity>> = db.history().observeAll()
    val continueWatching: Flow<List<HistoryEntity>> = db.history().observeContinueWatching()

    suspend fun toggleFavorite(p: Playable): Boolean {
        return if (db.favorites().exists(p.url)) {
            db.favorites().delete(p.url); false
        } else {
            db.favorites().upsert(
                FavoriteEntity(
                    url = p.url, name = p.title, logo = p.logo, type = p.type,
                    groupTitle = p.groupTitle, tvgId = p.tvgId, userAgent = p.userAgent, referrer = p.referrer
                )
            ); true
        }
    }

    suspend fun removeFavorite(url: String) = db.favorites().delete(url)

    suspend fun recordProgress(p: Playable, positionMs: Long, durationMs: Long) {
        db.history().upsert(
            HistoryEntity(
                url = p.url, title = p.title, logo = p.logo, type = p.type, tvgId = p.tvgId,
                userAgent = p.userAgent, referrer = p.referrer,
                positionMs = positionMs.coerceAtLeast(0), durationMs = durationMs.coerceAtLeast(0)
            )
        )
    }

    suspend fun resumePosition(url: String): Long {
        val h = db.history().get(url) ?: return 0
        return if (h.durationMs > 0 && h.positionMs < h.durationMs - 30_000) h.positionMs else 0
    }

    suspend fun deleteHistory(url: String) = db.history().delete(url)
    suspend fun clearHistory() = db.history().clear()
    suspend fun deleteHistoryOlderThan(days: Int) =
        db.history().deleteOlderThan(System.currentTimeMillis() - days * 24L * 3600 * 1000)
}
