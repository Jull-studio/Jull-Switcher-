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

    @Test
    fun ensureStarterApps_doesNotReseedAfterDeletionWhenAlreadySeeded() = runBlocking {
        repository.ensureStarterApps(alreadySeeded = false)
        assertEquals(true, repository.getAppCount() > 0)

        repository.apps.first().forEach { repository.deleteApp(it.id) }
        assertEquals(0, repository.getAppCount())

        repository.ensureStarterApps(alreadySeeded = true)
        assertEquals(0, repository.getAppCount())
    }

    @Test
    fun markUsageCheckFailed_preservesExistingUsageMetrics() = runBlocking {
        val museId = repository.addApp("Muse", "https://muse.ai")
        val account = repository.addAccount(museId, "Utama", "Pribadi", "#8EB0FF")
        repository.updateAccountUsage(
            accountId = account.id,
            usedPercent = 65,
            resetText = "Thu 9:00 AM",
            resetEpochMs = 999_000L,
            remainingTokens = "10,000",
            checkedAtMs = 500_000L,
            reminderScheduled = true,
            checkFailed = false,
        )

        repository.markUsageCheckFailed(account.id, true)
        val updated = repository.getAccountsForApp(museId).first()
        assertEquals(true, updated.usageLastCheckFailed)
        assertEquals(65, updated.usagePercent)
        assertEquals("Thu 9:00 AM", updated.usageResetText)
        assertEquals(999_000L, updated.usageResetEpochMs)
        assertEquals("10,000", updated.usageRemainingTokens)
        assertEquals(500_000L, updated.usageLastCheckedAt)
        assertEquals(true, updated.usageReminderScheduled)
    }

    @Test
    fun reorderAccounts_persistsCustomOrder() = runBlocking {
        val museId = repository.addApp("Muse", "https://muse.ai")
        val a1 = repository.addAccount(museId, "Satu", "", "#8EB0FF")
        val a2 = repository.addAccount(museId, "Dua", "", "#5CE1C6")
        val a3 = repository.addAccount(museId, "Tiga", "", "#FBBF24")

        assertEquals(listOf(a1.id, a2.id, a3.id), repository.getAccountsForApp(museId).map { it.id })

        repository.reorderAccounts(listOf(a3.id, a1.id, a2.id))
        val reordered = repository.getAccountsForApp(museId)
        assertEquals(listOf(a3.id, a1.id, a2.id), reordered.map { it.id })
        assertEquals(listOf(0, 1, 2), reordered.map { it.sortOrder })

        val groupAccounts = repository.appsWithAccounts.first().first { it.app.id == museId }.accounts
        assertEquals(listOf("Tiga", "Satu", "Dua"), groupAccounts.map { it.displayName })
    }

    @Test
    fun updateAccountLoginStatus_defaultsToUnknownAndUpdatesConservatively() = runBlocking {
        val appId = repository.addApp("Claude", "https://claude.ai")
        val acct = repository.addAccount(appId, "Utama", "Kerja", "#8EB0FF")
        assertEquals(AccountLoginStatus.UNKNOWN, acct.loginStatus)

        repository.updateAccountLoginStatus(acct.id, AccountLoginStatus.NEEDS_LOGIN)
        assertEquals(AccountLoginStatus.NEEDS_LOGIN, repository.getAccountsForApp(appId).first().loginStatus)

        repository.updateAccountLoginStatus(acct.id, AccountLoginStatus.UNKNOWN)
        assertEquals(AccountLoginStatus.UNKNOWN, repository.getAccountsForApp(appId).first().loginStatus)
    }

    @Test
    fun promptTemplateRepository_supportsAddEditAndDelete() = runBlocking {
        val tplRepo = PromptTemplateRepository(database.promptTemplateDao())
        assertEquals(emptyList<PromptTemplateEntity>(), tplRepo.templates.first())

        tplRepo.addTemplate("  Ringkas  ", "  Ringkas dalam 3 poin  ")
        val afterAdd = tplRepo.templates.first()
        assertEquals(1, afterAdd.size)
        assertEquals("Ringkas", afterAdd[0].title)
        assertEquals("Ringkas dalam 3 poin", afterAdd[0].content)

        tplRepo.updateTemplate(afterAdd[0], "Terjemah", "Terjemahkan ke bahasa Indonesia")
        val afterEdit = tplRepo.templates.first()
        assertEquals("Terjemah", afterEdit[0].title)
        assertEquals("Terjemahkan ke bahasa Indonesia", afterEdit[0].content)

        tplRepo.deleteTemplate(afterEdit[0].id)
        assertEquals(0, tplRepo.templates.first().size)
    }
}
