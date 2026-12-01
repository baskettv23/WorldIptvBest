package com.worldiptvbest.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        ProfileEntity::class,
        AddonEntity::class,
        ChannelEntity::class,
        FavoriteEntity::class,
        HistoryEntity::class,
        EpgProgramEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao
    abstract fun channels(): ChannelDao
    abstract fun profiles(): ProfileDao
    abstract fun addons(): AddonDao
    abstract fun favorites(): FavoriteDao
    abstract fun history(): HistoryDao
    abstract fun epg(): EpgDao

    companion object {
        /** Color del perfil creado por defecto. */
        const val DEFAULT_PROFILE_COLOR = 0xFF1E90FFL

        /** v3: add-ons instalados. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `addons` (`url` TEXT NOT NULL, `manifestId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`manifestJson` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `installedAt` INTEGER NOT NULL, PRIMARY KEY(`url`))"
                )
            }
        }

        /** v2: perfiles; favoritos e historial pasan a ser por perfil (lo existente va al perfil 1). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `emoji` TEXT NOT NULL, `color` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `profiles` (`id`, `name`, `emoji`, `color`, `createdAt`) VALUES (1, 'Principal', '😎', " +
                        "$DEFAULT_PROFILE_COLOR, ${System.currentTimeMillis()})"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorites_new` (`profileId` INTEGER NOT NULL, `url` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `logo` TEXT, `type` TEXT NOT NULL, `groupTitle` TEXT, `tvgId` TEXT, " +
                        "`userAgent` TEXT, `referrer` TEXT, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `url`))"
                )
                db.execSQL(
                    "INSERT INTO `favorites_new` (`profileId`, `url`, `name`, `logo`, `type`, `groupTitle`, `tvgId`, `userAgent`, `referrer`, `addedAt`) " +
                        "SELECT 1, `url`, `name`, `logo`, `type`, `groupTitle`, `tvgId`, `userAgent`, `referrer`, `addedAt` FROM `favorites`"
                )
                db.execSQL("DROP TABLE `favorites`")
                db.execSQL("ALTER TABLE `favorites_new` RENAME TO `favorites`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `history_new` (`profileId` INTEGER NOT NULL, `url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `logo` TEXT, `type` TEXT NOT NULL, `tvgId` TEXT, `userAgent` TEXT, " +
                        "`referrer` TEXT, `positionMs` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, " +
                        "`watchedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `url`))"
                )
                db.execSQL(
                    "INSERT INTO `history_new` (`profileId`, `url`, `title`, `logo`, `type`, `tvgId`, `userAgent`, `referrer`, `positionMs`, `durationMs`, `watchedAt`) " +
                        "SELECT 1, `url`, `title`, `logo`, `type`, `tvgId`, `userAgent`, `referrer`, `positionMs`, `durationMs`, `watchedAt` FROM `history`"
                )
                db.execSQL("DROP TABLE `history`")
                db.execSQL("ALTER TABLE `history_new` RENAME TO `history`")
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "world_iptvbest.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
    }
}
