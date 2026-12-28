package com.itexpert120.yomu.app.di

import android.content.Context
import androidx.room.Room
import com.itexpert120.yomu.core.database.BookDao
import com.itexpert120.yomu.core.database.BookDeletionRecovery
import com.itexpert120.yomu.core.database.BookmarkDao
import com.itexpert120.yomu.core.database.CollectionDao
import com.itexpert120.yomu.core.database.HighlightDao
import com.itexpert120.yomu.core.database.SyncDao
import com.itexpert120.yomu.core.database.YomuDatabase
import com.itexpert120.yomu.core.storage.BookFiles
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
    fun provideDatabase(@ApplicationContext context: Context, bookFiles: BookFiles): YomuDatabase = Room.databaseBuilder(context, YomuDatabase::class.java, "yomu.db")
        .addMigrations(
            YomuDatabase.MIGRATION_1_2,
            YomuDatabase.MIGRATION_2_3,
            YomuDatabase.MIGRATION_3_4,
            YomuDatabase.MIGRATION_4_5,
            YomuDatabase.MIGRATION_5_6,
            YomuDatabase.MIGRATION_6_7,
            YomuDatabase.MIGRATION_7_8,
            YomuDatabase.MIGRATION_8_9,
            YomuDatabase.MIGRATION_9_10,
            YomuDatabase.MIGRATION_10_11,
            YomuDatabase.MIGRATION_11_12,
            YomuDatabase.MIGRATION_12_13,
            YomuDatabase.MIGRATION_13_14,
            YomuDatabase.MIGRATION_14_15,
            YomuDatabase.MIGRATION_15_16,
            YomuDatabase.MIGRATION_16_17,
            YomuDatabase.MIGRATION_17_18,
            YomuDatabase.MIGRATION_18_19,
            YomuDatabase.MIGRATION_19_20,
            YomuDatabase.MIGRATION_20_21,
        )
        .addCallback(BookDeletionRecovery(bookFiles))
        .build()

    @Provides
    fun provideBookDao(database: YomuDatabase): BookDao = database.bookDao()

    @Provides
    fun provideHighlightDao(database: YomuDatabase): HighlightDao = database.highlightDao()

    @Provides
    fun provideBookmarkDao(database: YomuDatabase): BookmarkDao = database.bookmarkDao()

    @Provides
    fun provideSyncDao(database: YomuDatabase): SyncDao = database.syncDao()

    @Provides
    fun provideCollectionDao(database: YomuDatabase): CollectionDao = database.collectionDao()
}
