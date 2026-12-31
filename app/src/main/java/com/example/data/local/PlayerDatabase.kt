package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class PlayerTypeConverters {
    @TypeConverter
    fun fromSourceType(value: VideoSourceType): String = value.name

    @TypeConverter
    fun toSourceType(value: String): VideoSourceType =
        runCatching { VideoSourceType.valueOf(value) }.getOrDefault(VideoSourceType.LOCAL)

    @TypeConverter
    fun fromLanProtocol(value: LanProtocol): String = value.name

    @TypeConverter
    fun toLanProtocol(value: String): LanProtocol =
        runCatching { LanProtocol.valueOf(value) }.getOrDefault(LanProtocol.HTTP)
}

@Database(
    entities = [
        VideoItemEntity::class,
        FolderSourceEntity::class,
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
        LanServerEntity::class,
        CachedSubtitleEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(PlayerTypeConverters::class)
abstract class PlayerDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun folderSourceDao(): FolderSourceDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun lanServerDao(): LanServerDao
    abstract fun cachedSubtitleDao(): CachedSubtitleDao

    companion object {
        @Volatile
        private var INSTANCE: PlayerDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE videos ADD COLUMN isAudio INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE videos ADD COLUMN artist TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): PlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PlayerDatabase::class.java,
                    "player_cinema.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
