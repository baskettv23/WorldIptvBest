package com.worldiptvbest.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY createdAt ASC")
    suspend fun getAll(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getById(id: Long): PlaylistEntity?

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Update
    suspend fun update(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM playlists")
    fun observeCount(): Flow<Int>
}

@Dao
interface ChannelDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteForPlaylist(playlistId: Long)

    @Query(
        """
        SELECT c.* FROM channels c INNER JOIN playlists p ON p.id = c.playlistId
        WHERE p.enabled = 1 AND c.type = :type
          AND (:grp IS NULL OR c.groupTitle = :grp)
          AND (:query = '' OR c.name LIKE '%' || :query || '%')
        ORDER BY c.playlistId, c.position
        LIMIT :maxItems
        """
    )
    fun observe(type: String, grp: String?, query: String, maxItems: Int): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT DISTINCT c.groupTitle FROM channels c INNER JOIN playlists p ON p.id = c.playlistId
        WHERE p.enabled = 1 AND c.type = :type ORDER BY c.groupTitle COLLATE NOCASE
        """
    )
    fun observeGroups(type: String): Flow<List<String>>

    @Query(
        """
        SELECT c.seriesName AS seriesName, MAX(c.logo) AS logo, COUNT(*) AS episodes
        FROM channels c INNER JOIN playlists p ON p.id = c.playlistId
        WHERE p.enabled = 1 AND c.type = 'SERIES' AND c.seriesName IS NOT NULL
          AND (:grp IS NULL OR c.groupTitle = :grp)
          AND (:query = '' OR c.seriesName LIKE '%' || :query || '%')
        GROUP BY c.seriesName ORDER BY c.seriesName COLLATE NOCASE
        LIMIT :maxItems
        """
    )
    fun observeSeries(grp: String?, query: String, maxItems: Int): Flow<List<SeriesSummary>>

    @Query(
        """
        SELECT c.* FROM channels c INNER JOIN playlists p ON p.id = c.playlistId
        WHERE p.enabled = 1 AND c.type = 'SERIES' AND c.seriesName = :seriesName
        ORDER BY c.season, c.episode, c.position
        """
    )
    fun observeEpisodes(seriesName: String): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT c.* FROM channels c INNER JOIN playlists p ON p.id = c.playlistId
        WHERE p.enabled = 1 AND c.type = :type AND (c.name LIKE '%' || :query || '%' OR c.seriesName LIKE '%' || :query || '%')
        ORDER BY c.name LIMIT :maxItems
        """
    )
    suspend fun searchByType(type: String, query: String, maxItems: Int): List<ChannelEntity>

    @Query(
        """
        SELECT COUNT(*) FROM channels c INNER JOIN playlists p ON p.id = c.playlistId
        WHERE p.enabled = 1 AND c.type = :type
        """
    )
    fun observeCount(type: String): Flow<Int>

    @Query("SELECT DISTINCT tvgId FROM channels WHERE tvgId IS NOT NULL AND tvgId != ''")
    suspend fun allTvgIds(): List<String>

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun getById(id: Long): ChannelEntity?

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId AND type = 'LIVE' ORDER BY position")
    suspend fun liveForPlaylist(playlistId: Long): List<ChannelEntity>
}

@Dao
interface AddonDao {
    @Query("SELECT * FROM addons ORDER BY installedAt ASC")
    fun observeAll(): Flow<List<AddonEntity>>

    @Query("SELECT * FROM addons ORDER BY installedAt ASC")
    suspend fun getAll(): List<AddonEntity>

    @Upsert
    suspend fun upsert(addon: AddonEntity)

    @Query("DELETE FROM addons WHERE url = :url")
    suspend fun delete(url: String)
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY createdAt ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: Long): ProfileEntity?

    @Insert
    suspend fun insert(profile: ProfileEntity): Long

    @Update
    suspend fun update(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites WHERE profileId = :profileId ORDER BY addedAt DESC")
    fun observeAll(profileId: Long): Flow<List<FavoriteEntity>>

    @Query("SELECT url FROM favorites WHERE profileId = :profileId")
    fun observeUrls(profileId: Long): Flow<List<String>>

    @Query("SELECT * FROM favorites")
    suspend fun getAll(): List<FavoriteEntity>

    @Upsert
    suspend fun upsert(favorite: FavoriteEntity)

    @Upsert
    suspend fun upsertAll(favorites: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE profileId = :profileId AND url = :url")
    suspend fun delete(profileId: Long, url: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE profileId = :profileId AND url = :url)")
    suspend fun exists(profileId: Long, url: String): Boolean

    @Query("DELETE FROM favorites WHERE profileId = :profileId")
    suspend fun deleteForProfile(profileId: Long)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history WHERE profileId = :profileId ORDER BY watchedAt DESC LIMIT 300")
    fun observeAll(profileId: Long): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE profileId = :profileId AND type != 'LIVE' AND durationMs > 0 AND positionMs > 15000 AND positionMs < durationMs - 60000 ORDER BY watchedAt DESC LIMIT 20")
    fun observeContinueWatching(profileId: Long): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE profileId = :profileId AND url = :url")
    suspend fun get(profileId: Long, url: String): HistoryEntity?

    @Upsert
    suspend fun upsert(item: HistoryEntity)

    @Query("DELETE FROM history WHERE profileId = :profileId AND url = :url")
    suspend fun delete(profileId: Long, url: String)

    @Query("DELETE FROM history WHERE profileId = :profileId")
    suspend fun clear(profileId: Long)

    @Query("DELETE FROM history WHERE profileId = :profileId AND watchedAt < :cutoff")
    suspend fun deleteOlderThan(profileId: Long, cutoff: Long)
}

@Dao
interface EpgDao {
    @Insert
    suspend fun insertAll(programs: List<EpgProgramEntity>)

    @Query("DELETE FROM epg_programs")
    suspend fun clear()

    @Query("DELETE FROM epg_programs WHERE stop < :endTime")
    suspend fun deleteEndedBefore(endTime: Long)

    @Query("SELECT * FROM epg_programs WHERE channelId = :channelId AND stop > :now ORDER BY start LIMIT :maxItems")
    suspend fun upcoming(channelId: String, now: Long, maxItems: Int): List<EpgProgramEntity>

    @Query("SELECT * FROM epg_programs WHERE channelId IN (:channelIds) AND start <= :now AND stop > :now")
    suspend fun current(channelIds: List<String>, now: Long): List<EpgProgramEntity>

    @Query("SELECT COUNT(*) FROM epg_programs")
    fun observeCount(): Flow<Int>
}
