package com.example.catatan.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [NoticeItem::class, NoticeActivityLog::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noticeDao(): NoticeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notices ADD COLUMN notificationKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notices ADD COLUMN senderKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notices ADD COLUMN possiblyDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notices ADD COLUMN deletedDetectedAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notices ADD COLUMN deletedReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notices ADD COLUMN originalDescription TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "catatnotice_local.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
