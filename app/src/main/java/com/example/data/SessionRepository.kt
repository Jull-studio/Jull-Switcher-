package com.example.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

class SessionRepository(private val dao: SessionDao) {

    val appsWithAccounts: Flow<List<AppWithAccounts>> = dao.observeAppsWithAccounts()

    val apps: Flow<List<WebAppEntity>> = dao.observeApps()

    val sessionItems: Flow<List<AccountSessionItem>> = combine(
        dao.observeApps(),
        dao.observeAllAccounts(),
    ) { apps, accounts ->
        val appMap = apps.associateBy { it.id }
        accounts.mapNotNull { account ->
            val app = appMap[account.appId] ?: return@mapNotNull null
            AccountSessionItem(account = account, app = app)
        }
    }

    suspend fun ensureStarterApps() {
        if (dao.getAppCount() == 0) {
            val now = System.currentTimeMillis()
            dao.insertApps(
                listOf(
                    WebAppEntity(
                        name = "Muse",
                        url = "https://muse.ai",
                        sortOrder = 0,
                        createdAt = now,
                    ),
                    WebAppEntity(
                        name = "Claude",
                        url = "https://claude.ai",
                        sortOrder = 1,
                        createdAt = now + 1,
                    ),
                ),
            )
        }
    }

    suspend fun addApp(name: String, normalizedUrl: String): Long {
        val order = dao.getAppCount()
        return dao.insertApp(
            WebAppEntity(
                name = name.trim(),
                url = normalizedUrl,
                sortOrder = order,
            ),
        )
    }

    suspend fun updateApp(app: WebAppEntity, newName: String, normalizedUrl: String) {
        dao.updateApp(app.copy(name = newName.trim(), url = normalizedUrl))
    }

    suspend fun getAccountsForApp(appId: Long): List<AccountEntity> {
        return dao.getAccountsForApp(appId)
    }

    suspend fun deleteApp(appId: Long) {
        dao.deleteAppById(appId)
    }

    suspend fun addAccount(
        appId: Long,
        displayName: String,
        label: String = "",
        colorHex: String = "#7DA2FF",
    ): AccountEntity {
        val uniqueProfile = "acct_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = AccountEntity(
            appId = appId,
            displayName = displayName.trim(),
            profileName = uniqueProfile,
            label = label.trim(),
            colorHex = colorHex,
        )
        val id = dao.insertAccount(entity)
        return entity.copy(id = id)
    }

    suspend fun updateAccountDetails(
        account: AccountEntity,
        newName: String,
        newLabel: String,
        newColorHex: String,
    ) {
        dao.updateAccount(
            account.copy(
                displayName = newName.trim(),
                label = newLabel.trim(),
                colorHex = newColorHex,
            ),
        )
    }

    suspend fun touchAccountOpened(accountId: Long) {
        dao.updateLastOpened(accountId, System.currentTimeMillis())
    }

    suspend fun updateAccountLastUrl(accountId: Long, url: String?) {
        dao.updateLastUrl(accountId, url)
    }

    suspend fun deleteAccount(accountId: Long) {
        dao.deleteAccountById(accountId)
    }

    suspend fun updateAccountUsage(
        accountId: Long,
        usedPercent: Int?,
        resetText: String?,
        resetEpochMs: Long?,
        remainingTokens: String?,
        checkedAtMs: Long,
        reminderScheduled: Boolean,
    ) {
        dao.updateAccountUsage(
            accountId = accountId,
            usedPercent = usedPercent,
            resetText = resetText,
            resetEpochMs = resetEpochMs,
            remainingTokens = remainingTokens,
            checkedAtMs = checkedAtMs,
            reminderScheduled = reminderScheduled,
        )
    }

    suspend fun updateAccountDesktopMode(accountId: Long, enabled: Boolean) {
        dao.updateDesktopMode(accountId, enabled)
    }

    suspend fun importBackup(document: BackupDocument): BackupImportSummary {
        var addedApps = 0
        var addedAccounts = 0
        var skippedCount = 0

        val currentApps = dao.observeApps().first().toMutableList()

        for (backupApp in document.apps) {
            val existingApp = currentApps.firstOrNull {
                it.url.trimEnd('/').equals(backupApp.url.trimEnd('/'), ignoreCase = true)
            }
            val appId = if (existingApp != null) {
                existingApp.id
            } else {
                val newId = addApp(backupApp.name, backupApp.url)
                currentApps.add(
                    WebAppEntity(
                        id = newId,
                        name = backupApp.name,
                        url = backupApp.url,
                        sortOrder = currentApps.size,
                    ),
                )
                addedApps++
                newId
            }

            val existingAccountNames = dao.getAccountsForApp(appId)
                .map { it.displayName.lowercase() }
                .toMutableSet()

            for (backupAccount in backupApp.accounts) {
                if (existingAccountNames.contains(backupAccount.displayName.lowercase())) {
                    skippedCount++
                    continue
                }
                addAccount(
                    appId = appId,
                    displayName = backupAccount.displayName,
                    label = backupAccount.label,
                    colorHex = backupAccount.colorHex,
                )
                existingAccountNames.add(backupAccount.displayName.lowercase())
                addedAccounts++
            }
        }

        return BackupImportSummary(
            addedApps = addedApps,
            addedAccounts = addedAccounts,
            skippedCount = skippedCount,
        )
    }
}
