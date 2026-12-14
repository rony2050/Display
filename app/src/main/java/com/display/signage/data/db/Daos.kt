package com.display.signage.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_assets ORDER BY created_at DESC")
    fun observeAll(): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_assets ORDER BY created_at DESC")
    suspend fun getAll(): List<MediaAssetEntity>

    @Query("SELECT * FROM media_assets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaAssetEntity?

    @Query("SELECT COUNT(*) FROM media_assets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MediaAssetEntity)

    @Query("DELETE FROM media_assets WHERE id = :id")
    suspend fun deleteById(id: String): Int
}

@Dao
interface PlaylistDao {
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY is_default_fallback ASC, priority DESC, updated_at DESC")
    fun observeAllWithItems(): Flow<List<PlaylistWithItems>>

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY is_default_fallback ASC, priority DESC, updated_at DESC")
    suspend fun getAllWithItems(): List<PlaylistWithItems>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getWithItemsById(id: String): PlaylistWithItems?

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(entity: PlaylistEntity)

    @Update
    suspend fun updatePlaylist(entity: PlaylistEntity)

    @Query("UPDATE playlists SET is_default_fallback = 0 WHERE id != :keepId")
    suspend fun clearOtherFallbacks(keepId: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylistById(id: String): Int

    @Query("SELECT * FROM playlist_items WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun getItemsByPlaylist(playlistId: String): List<PlaylistItemEntity>

    @Query("SELECT * FROM playlist_items WHERE id = :itemId LIMIT 1")
    suspend fun getItemById(itemId: String): PlaylistItemEntity?

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlist_id = :playlistId")
    suspend fun getMaxPosition(playlistId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: PlaylistItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<PlaylistItemEntity>)

    @Update
    suspend fun updateItem(item: PlaylistItemEntity)

    @Update
    suspend fun updateItems(items: List<PlaylistItemEntity>)

    @Query("DELETE FROM playlist_items WHERE id = :itemId")
    suspend fun deleteItemById(itemId: String): Int
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM display_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<DisplaySettingsEntity?>

    @Query("SELECT * FROM display_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): DisplaySettingsEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(settings: DisplaySettingsEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: DisplaySettingsEntity)
}
