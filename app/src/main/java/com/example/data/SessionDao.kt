package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM web_apps ORDER BY sort_order ASC, id ASC")
    fun observeApps(): Flow<List<WebAppEntity>>

    @Transaction
    @Query("SELECT * FROM web_apps ORDER BY sort_order ASC, id ASC")
    fun observeAppsWithAccounts(): Flow<List<AppWithAccounts>>

    @Query("SELECT * FROM accounts ORDER BY sort_order ASC, created_at ASC, id ASC")
    fun observeAllAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT COUNT(*) FROM web_apps")
    suspend fun getAppCount(): Int

    @Query("SELECT * FROM accounts WHERE app_id = :appId ORDER BY sort_order ASC, created_at ASC, id ASC")
    suspend fun getAccountsForApp(appId: Long): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: Long): AccountEntity?

    @Query("SELECT * FROM web_apps WHERE id = :appId LIMIT 1")
    suspend fun getAppById(appId: Long): WebAppEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertApp(app: WebAppEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertApps(apps: List<WebAppEntity>)

    @Update
    suspend fun updateApp(app: WebAppEntity)

    @Query("DELETE FROM web_apps WHERE id = :appId")
    suspend fun deleteAppById(appId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: AccountEntity): Long

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Query("UPDATE accounts SET last_opened_at = :timestamp WHERE id = :accountId")
    suspend fun updateLastOpened(accountId: Long, timestamp: Long)

    @Query("UPDATE accounts SET last_url = :url WHERE id = :accountId")
    suspend fun updateLastUrl(accountId: Long, url: String?)

    @Query("DELETE FROM accounts WHERE id = :accountId")
    suspend fun deleteAccountById(accountId: Long)

    @Query(
        """
        UPDATE accounts
        SET usage_percent = :usedPercent,
            usage_reset_text = :resetText,
            usage_reset_epoch_ms = :resetEpochMs,
            usage_remaining_tokens = :remainingTokens,
            usage_last_checked_at = :checkedAtMs,
            usage_reminder_scheduled = :reminderScheduled,
            usage_last_check_failed = :checkFailed
        WHERE id = :accountId
        """,
    )
    suspend fun updateAccountUsage(
        accountId: Long,
        usedPercent: Int?,
        resetText: String?,
        resetEpochMs: Long?,
        remainingTokens: String?,
        checkedAtMs: Long,
        reminderScheduled: Boolean,
        checkFailed: Boolean = false,
    )

    @Query("UPDATE accounts SET usage_last_check_failed = :failed WHERE id = :accountId")
    suspend fun markUsageCheckFailed(accountId: Long, failed: Boolean)

    @Query("UPDATE accounts SET desktop_mode = :enabled WHERE id = :accountId")
    suspend fun updateDesktopMode(accountId: Long, enabled: Boolean)

    @Query("UPDATE accounts SET sort_order = :sortOrder WHERE id = :accountId")
    suspend fun updateAccountSortOrder(accountId: Long, sortOrder: Int)

    @Transaction
    suspend fun updateAccountSortOrders(orderedAccountIds: List<Long>) {
        orderedAccountIds.forEachIndexed { index, accountId ->
            updateAccountSortOrder(accountId, index)
        }
    }

    @Query("UPDATE accounts SET login_status = :status WHERE id = :accountId")
    suspend fun updateLoginStatus(accountId: Long, status: String)
}
