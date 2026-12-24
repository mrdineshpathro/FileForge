package com.mrdineshpathro.fileforge.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteFile::class,
        RecentFile::class,
        SearchHistory::class,
        SavedSearch::class,
        TrashItem::class,
        FileOperation::class,
        StorageSnapshot::class,
        UpdateHistory::class,
        DownloadState::class
    ],
    version = 1,
    exportSchema = true
)
abstract class FileForgeDatabase : RoomDatabase() {
    abstract fun favoritesDao(): FavoritesDao
    abstract fun recentFilesDao(): RecentFilesDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun savedSearchesDao(): SavedSearchesDao
    abstract fun trashDao(): TrashDao
    abstract fun operationsDao(): OperationsDao
    abstract fun storageDao(): StorageDao
    abstract fun updateDao(): UpdateDao

    companion object {
        const val NAME = "fileforge.db"
    }
}
