package com.example.data

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionDatabaseMigrationTest {

    @Test
    fun migrate1To2To3_preservesExistingRowsAndAppliesDefaults() {
        val dbName = "migration_test_${System.nanoTime()}.db"
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS web_apps (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                url TEXT NOT NULL,
                                sort_order INTEGER NOT NULL,
                                created_at INTEGER NOT NULL
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS accounts (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                app_id INTEGER NOT NULL,
                                display_name TEXT NOT NULL,
                                profile_name TEXT NOT NULL,
                                label TEXT NOT NULL,
                                color_hex TEXT NOT NULL,
                                last_url TEXT,
                                last_opened_at INTEGER NOT NULL,
                                created_at INTEGER NOT NULL,
                                FOREIGN KEY(app_id) REFERENCES web_apps(id) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent(),
                        )
                        db.execSQL("INSERT INTO web_apps (id, name, url, sort_order, created_at) VALUES (1, 'Muse', 'https://muse.ai', 0, 100)")
                        db.execSQL(
                            "INSERT INTO accounts (id, app_id, display_name, profile_name, label, color_hex, last_url, last_opened_at, created_at) " +
                                "VALUES (10, 1, 'Akun Lama', 'acct_legacy_1', 'Kuliah', '#7DA2FF', 'https://muse.ai/home', 200, 150)",
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )

        val db = helper.writableDatabase
        try {
            SessionDatabase.MIGRATION_1_2.migrate(db)
            SessionDatabase.MIGRATION_2_3.migrate(db)

            db.query("SELECT display_name, profile_name, usage_percent, usage_last_checked_at, usage_reminder_scheduled, desktop_mode FROM accounts WHERE id = 10").use { c ->
                assertEquals(true, c.moveToFirst())
                assertEquals("Akun Lama", c.getString(0))
                assertEquals("acct_legacy_1", c.getString(1))
                assertEquals(true, c.isNull(2))
                assertEquals(0L, c.getLong(3))
                assertEquals(0, c.getInt(4))
                assertEquals(0, c.getInt(5))
            }

            // Confirm desktop_mode column is writable after migration.
            db.execSQL("UPDATE accounts SET desktop_mode = 1 WHERE id = 10")
            db.query("SELECT desktop_mode FROM accounts WHERE id = 10").use { c ->
                assertEquals(true, c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        } finally {
            db.close()
            helper.close()
            context.deleteDatabase(dbName)
        }
    }
}
