package com.mrdineshpathro.fileforge.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoritesDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteFile>>

    @Query("SELECT * FROM favorites WHERE path = :path LIMIT 1")
    suspend fun get(path: String): FavoriteFile?

    @Query("SELECT COUNT(*) FROM favorites")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: FavoriteFile)

    @Query("DELETE FROM favorites WHERE path = :path")
    suspend fun remove(path: String)

    @Query("DELETE FROM favorites")
    suspend fun clear()
}

@Dao
interface RecentFilesDao {
    @Query("SELECT * FROM recent_files ORDER BY accessedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<RecentFile>>

    @Query("SELECT COUNT(*) FROM recent_files")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RecentFile)

    @Query("DELETE FROM recent_files WHERE path = :path")
    suspend fun remove(path: String)

    @Query("DELETE FROM recent_files WHERE accessedAt < :cutoff")
    suspend fun removeOlderThan(cutoff: Long)

    @Query("DELETE FROM recent_files")
    suspend fun clear()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY usedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 15): Flow<List<SearchHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SearchHistory)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun remove(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface SavedSearchesDao {
    @Query("SELECT * FROM saved_searches ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedSearch>>

    @Insert
    suspend fun insert(item: SavedSearch): Long

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface TrashDao {
    @Query("SELECT * FROM trash_items ORDER BY deletedAt DESC")
    fun observeAll(): Flow<List<TrashItem>>

    @Query("SELECT COUNT(*) FROM trash_items")
    fun observeCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM trash_items")
    fun observeTotalSize(): Flow<Long>

    @Query("SELECT * FROM trash_items WHERE originalPath = :originalPath LIMIT 1")
    suspend fun findByOriginalPath(originalPath: String): TrashItem?

    @Query("SELECT * FROM trash_items WHERE deletedAt < :cutoff")
    suspend fun findExpired(cutoff: Long): List<TrashItem>

    @Query("SELECT * FROM trash_items")
    suspend fun getAll(): List<TrashItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TrashItem)

    @Query("DELETE FROM trash_items WHERE trashPath = :trashPath")
    suspend fun remove(trashPath: String)

    @Query("DELETE FROM trash_items")
    suspend fun clear()
}

@Dao
interface OperationsDao {
    @Query("SELECT * FROM file_operations ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<FileOperation>>

    @Query("SELECT * FROM file_operations WHERE status = 'RUNNING'")
    suspend fun findRunning(): List<FileOperation>

    @Query("SELECT * FROM file_operations WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FileOperation?

    @Insert
    suspend fun insert(op: FileOperation): Long

    @Update
    suspend fun update(op: FileOperation)

    @Query("DELETE FROM file_operations WHERE status != 'RUNNING' AND startedAt < :cutoff")
    suspend fun pruneFinishedBefore(cutoff: Long)
}

@Dao
interface StorageDao {
    @Query("SELECT * FROM storage_snapshots WHERE volumePath = :path LIMIT 1")
    suspend fun get(path: String): StorageSnapshot?

    @Query("SELECT * FROM storage_snapshots")
    fun observeAll(): Flow<List<StorageSnapshot>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: StorageSnapshot)

    @Query("DELETE FROM storage_snapshots")
    suspend fun clear()
}

@Dao
interface UpdateDao {
    @Insert
    suspend fun insert(entry: UpdateHistory)

    @Query("SELECT * FROM update_history ORDER BY checkedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 30): Flow<List<UpdateHistory>>

    @Query("SELECT * FROM download_state WHERE id = 1 LIMIT 1")
    suspend fun getDownloadState(): DownloadState?

    @Query("SELECT * FROM download_state WHERE id = 1 LIMIT 1")
    fun observeDownloadState(): Flow<DownloadState?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownloadState(state: DownloadState)

    @Query("DELETE FROM download_state")
    suspend fun clearDownloadState()
}
