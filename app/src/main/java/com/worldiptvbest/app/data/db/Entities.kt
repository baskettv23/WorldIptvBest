package com.worldiptvbest.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object ContentType {
    const val LIVE = "LIVE"
    const val MOVIE = "MOVIE"
    const val SERIES = "SERIES"
}

object SourceType {
    const val URL = "URL"
    const val FILE = "FILE"
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sourceType: String,
    /** URL remota o ruta del archivo copiado en el almacenamiento interno. */
    val source: String,
    val epgUrl: String? = null,
    val userAgent: String? = null,
    val enabled: Boolean = true,
    val itemCount: Int = 0,
    val lastUpdated: Long = 0,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "channels",
    foreignKeys = [ForeignKey(
        entity = PlaylistEntity::class,
        parentColumns = ["id"],
        childColumns = ["playlistId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("playlistId"), Index("type"), Index("groupTitle"), Index("tvgId"), Index("seriesName")]
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val name: String,
    val url: String,
    val logo: String?,
    val groupTitle: String,
    val tvgId: String?,
    val tvgName: String?,
    val type: String,
    val seriesName: String?,
    val season: Int?,
    val episode: Int?,
    val year: Int?,
    val userAgent: String?,
    val referrer: String?,
    val position: Int
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    /** Color ARGB del fondo del avatar. */
    val color: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "favorites", primaryKeys = ["profileId", "url"])
data class FavoriteEntity(
    val profileId: Long,
    val url: String,
    val name: String,
    val logo: String?,
    val type: String,
    val groupTitle: String?,
    val tvgId: String?,
    val userAgent: String?,
    val referrer: String?,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history", primaryKeys = ["profileId", "url"])
data class HistoryEntity(
    val profileId: Long,
    val url: String,
    val title: String,
    val logo: String?,
    val type: String,
    val tvgId: String?,
    val userAgent: String?,
    val referrer: String?,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "epg_programs", indices = [Index(value = ["channelId", "start"])])
data class EpgProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelId: String,
    val start: Long,
    val stop: Long,
    val title: String,
    val description: String?
)

@Entity(tableName = "addons")
data class AddonEntity(
    /** URL del manifest.json */
    @PrimaryKey val url: String,
    val manifestId: String,
    val name: String,
    val manifestJson: String,
    val enabled: Boolean,
    val installedAt: Long
)

/** Resultado agregado para la vista de series. */
data class SeriesSummary(
    val seriesName: String,
    val logo: String?,
    val episodes: Int
)
