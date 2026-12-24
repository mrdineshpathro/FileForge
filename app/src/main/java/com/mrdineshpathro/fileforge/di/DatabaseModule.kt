package com.mrdineshpathro.fileforge.di

import android.content.Context
import androidx.room.Room
import com.mrdineshpathro.fileforge.core.database.FavoritesDao
import com.mrdineshpathro.fileforge.core.database.FileForgeDatabase
import com.mrdineshpathro.fileforge.core.database.OperationsDao
import com.mrdineshpathro.fileforge.core.database.RecentFilesDao
import com.mrdineshpathro.fileforge.core.database.SavedSearchesDao
import com.mrdineshpathro.fileforge.core.database.SearchHistoryDao
import com.mrdineshpathro.fileforge.core.database.StorageDao
import com.mrdineshpathro.fileforge.core.database.TrashDao
import com.mrdineshpathro.fileforge.core.database.UpdateDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FileForgeDatabase =
        Room.databaseBuilder(context, FileForgeDatabase::class.java, FileForgeDatabase.NAME)
            // No destructive migrations: production data is never dropped (see DATABASE section).
            .build()

    @Provides fun provideFavoritesDao(db: FileForgeDatabase): FavoritesDao = db.favoritesDao()
    @Provides fun provideRecentsDao(db: FileForgeDatabase): RecentFilesDao = db.recentFilesDao()
    @Provides fun provideSearchHistoryDao(db: FileForgeDatabase): SearchHistoryDao = db.searchHistoryDao()
    @Provides fun provideSavedSearchesDao(db: FileForgeDatabase): SavedSearchesDao = db.savedSearchesDao()
    @Provides fun provideTrashDao(db: FileForgeDatabase): TrashDao = db.trashDao()
    @Provides fun provideOperationsDao(db: FileForgeDatabase): OperationsDao = db.operationsDao()
    @Provides fun provideStorageDao(db: FileForgeDatabase): StorageDao = db.storageDao()
    @Provides fun provideUpdateDao(db: FileForgeDatabase): UpdateDao = db.updateDao()
}
