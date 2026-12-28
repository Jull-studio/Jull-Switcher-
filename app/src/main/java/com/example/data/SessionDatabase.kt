package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [WebAppEntity::class, AccountEntity::class, PromptTemplateEntity::class],
    version = 7,
    exportSchema = false,
)
abstract class SessionDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun promptTemplateDao(): PromptTemplateDao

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

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN usage_last_check_failed INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE accounts ADD COLUMN login_status TEXT NOT NULL DEFAULT 'UNKNOWN'")
                // Seed sequential sort_order per app preserving creation order.
                val rowsByApp = LinkedHashMap<Long, MutableList<Long>>()
                db.query("SELECT id, app_id FROM accounts ORDER BY app_id ASC, created_at ASC, id ASC").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val appId = cursor.getLong(1)
                        rowsByApp.getOrPut(appId) { mutableListOf() }.add(id)
                    }
                }
                rowsByApp.values.forEach { accountIds ->
                    accountIds.forEachIndexed { index, accountId ->
                        db.execSQL("UPDATE accounts SET sort_order = $index WHERE id = $accountId")
                    }
                }
            }
        }

        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS prompt_templates (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE web_apps ADD COLUMN login_domains TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): SessionDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SessionDatabase::class.java,
                    "session_switcher.db",
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
