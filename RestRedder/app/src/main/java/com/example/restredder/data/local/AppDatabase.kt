package com.example.restredder.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ReservationEntity::class, CachedAddress::class, FavoriteStore::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reservationDao(): ReservationDao
    abstract fun cachedAddressDao(): CachedAddressDao
    abstract fun favoriteStoreDao(): FavoriteStoreDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        // v2 adds the pickup code; the saved orders stay, so My orders keeps working offline.
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reservations ADD COLUMN pickupCode TEXT")
            }
        }

        // v3 adds the address cache.
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cached_addresses` (`key` TEXT NOT NULL, " +
                        "`displayName` TEXT NOT NULL, `city` TEXT NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))"
                )
            }
        }

        // v4 adds favourite stores.
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorite_stores` (`customerId` TEXT NOT NULL, " +
                        "`storeId` TEXT NOT NULL, `name` TEXT NOT NULL, `address` TEXT NOT NULL, " +
                        "`city` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`customerId`, `storeId`))"
                )
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, AppDatabase::class.java, "restredder.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
            }
    }
}
