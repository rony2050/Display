package com.display.signage.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MediaAssetEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        DisplaySettingsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SignageDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        private const val DB_NAME = "display_signage.db"

        fun create(context: Context): SignageDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                SignageDatabase::class.java,
                DB_NAME
            ).build()
    }
}
