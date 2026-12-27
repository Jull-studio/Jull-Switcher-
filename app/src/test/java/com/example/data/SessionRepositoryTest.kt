package com.example.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionRepositoryTest {

    private lateinit var database: SessionDatabase
    private lateinit var repository: SessionRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SessionDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        repository = SessionRepository(database.sessionDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun importBackup_mergesAppsByUrlIgnoringTrailingSlashAndSkipsDuplicateAccounts() = runBlocking {
        val museId = repository.addApp("Muse", "https://muse.ai")
        repository.addAccount(appId = museId, displayName = "Utama", label = "Pribadi", colorHex = "#7DA2FF")

        val backup = BackupDocument(
            apps = listOf(
                BackupAppRecord(
                    name = "Muse Alias",
                    url = "https://muse.ai/",
                    accounts = listOf(
                        // Duplicate (case-insensitive) -> skipped
                        BackupAccountRecord(displayName = "utama", label = "Dup", colorHex = "#FFFFFF"),
                        // New account under existing Muse app -> added
                        BackupAccountRecord(displayName = "Proyek", label = "Kerja", colorHex = "#5CE1C6"),
                        // Duplicate within same backup payload -> skipped
                        BackupAccountRecord(displayName = "PROYEK", label = "Kerja", colorHex = "#5CE1C6"),
                    ),
                ),
                BackupAppRecord(
                    name = "Claude",
                    url = "https://claude.ai",
                    accounts = listOf(
                        BackupAccountRecord(displayName = "Kuliah", label = "Kampus", colorHex = "#FBBF24"),
                    ),
                ),
            ),
            totalAccounts = 4,
        )

        val summary = repository.importBackup(backup)

        assertEquals(1, summary.addedApps)
        assertEquals(2, summary.addedAccounts)
        assertEquals(2, summary.skippedCount)

        val apps = repository.apps.first()
        assertEquals(2, apps.size)
        val museAccounts = repository.getAccountsForApp(museId)
        assertEquals(listOf("Utama", "Proyek"), museAccounts.map { it.displayName })

        val claudeApp = apps.first { it.url == "https://claude.ai" }
        val claudeAccounts = repository.getAccountsForApp(claudeApp.id)
        assertEquals(1, claudeAccounts.size)
        assertEquals("Kuliah", claudeAccounts[0].displayName)
    }
}
