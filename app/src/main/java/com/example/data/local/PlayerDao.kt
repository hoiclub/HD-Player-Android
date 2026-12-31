package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos ORDER BY title COLLATE NOCASE ASC, addedAt DESC")
    fun observeAllVideos(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM videos WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC, addedAt DESC")
    fun observeFavoriteVideos(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM videos WHERE lastPositionMs > 1000 ORDER BY lastPlayedAt DESC LIMIT 10")
    fun observeRecentVideos(): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM videos WHERE id = :id")
    suspend fun getVideoById(id: Long): VideoItemEntity?

    @Query("SELECT * FROM videos WHERE uri = :uri LIMIT 1")
    suspend fun getVideoByUri(uri: String): VideoItemEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(video: VideoItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(video: VideoItemEntity): Long

    @Update
    suspend fun update(video: VideoItemEntity)

    @Query("UPDATE videos SET lastPositionMs = :positionMs, lastPlayedAt = :playedAt WHERE id = :videoId")
    suspend fun updateProgress(videoId: Long, positionMs: Long, playedAt: Long)

    @Query("UPDATE videos SET isFavorite = :favorite WHERE id = :videoId")
    suspend fun setFavorite(videoId: Long, favorite: Boolean)

    @Query("UPDATE videos SET title = :title WHERE id = :videoId")
    suspend fun updateTitle(videoId: Long, title: String)

    @Query("UPDATE videos SET subtitleUri = :subtitleUri WHERE id = :videoId")
    suspend fun updateSubtitleUri(videoId: Long, subtitleUri: String?)

    @Query("DELETE FROM videos WHERE id = :videoId")
    suspend fun deleteById(videoId: Long)

    @Query("DELETE FROM videos WHERE folderTreeUri = :treeUri AND uri NOT IN (:activeUris)")
    suspend fun deleteMissingInFolder(treeUri: String, activeUris: List<String>)
}

@Dao
interface FolderSourceDao {
    @Query("SELECT * FROM folder_sources ORDER BY addedAt DESC")
    fun observeFolders(): Flow<List<FolderSourceEntity>>

    @Query("SELECT * FROM folder_sources")
    suspend fun getAllFolders(): List<FolderSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderSourceEntity)

    @Query("DELETE FROM folder_sources WHERE treeUri = :treeUri")
    suspend fun delete(treeUri: String)
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.description, p.createdAt, COUNT(pe.videoId) AS videoCount
        FROM playlists p
        LEFT JOIN playlist_entries pe ON p.id = pe.playlistId
        GROUP BY p.id
        ORDER BY p.createdAt DESC
        """
    )
    fun observePlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Query(
        """
        SELECT v.* FROM videos v
        INNER JOIN playlist_entries pe ON v.id = pe.videoId
        WHERE pe.playlistId = :playlistId
        ORDER BY pe.sortOrder ASC, pe.addedAt ASC
        """
    )
    fun observeVideosInPlaylist(playlistId: Long): Flow<List<VideoItemEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, description = :description WHERE id = :id")
    suspend fun updatePlaylist(id: Long, name: String, description: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun nextSortOrder(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addVideoToPlaylist(entry: PlaylistEntryEntity)

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: Long)
}

@Dao
interface LanServerDao {
    @Query("SELECT * FROM lan_servers ORDER BY lastConnectedAt DESC")
    fun observeServers(): Flow<List<LanServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(server: LanServerEntity): Long

    @Query("UPDATE lan_servers SET lastConnectedAt = :timestamp WHERE id = :id")
    suspend fun touchServer(id: Long, timestamp: Long)

    @Query("DELETE FROM lan_servers WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CachedSubtitleDao {
    @Query("SELECT * FROM cached_subtitles WHERE videoUri = :videoUri ORDER BY startMs ASC")
    suspend fun getCuesForVideo(videoUri: String): List<CachedSubtitleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCue(cue: CachedSubtitleEntity)

    @Query("DELETE FROM cached_subtitles WHERE videoUri = :videoUri")
    suspend fun deleteCuesForVideo(videoUri: String)
}

