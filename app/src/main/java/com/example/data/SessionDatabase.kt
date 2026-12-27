package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [WebAppEntity::class, AccountEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class SessionDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    companion object {
        @Volatile
        private var instance: SessionDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN usage_percent INTEGER")
                db.execSQL("ALTER TABLE accounts ADD COLUMN usage_reset_text TEXT")
                db.execSQL("ALTER TABLE accounts ADD COLUMN usage_reset_epoch_ms INTEGER")
                db.execSQL("ALTER TABLE accounts ADD COLUMN usage_remaining_tokens TEXT")
                db.execSQL("ALTER TABLE accounts ADD COLUMN usage_last_checked_at INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE accounts ADD COLUMN usage_reminder_scheduled INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN desktop_mode INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): SessionDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SessionDatabase::class.java,
                    "session_switcher.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
