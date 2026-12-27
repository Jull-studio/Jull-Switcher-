package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "web_apps")
data class WebAppEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "accounts",
    foreignKeys = [
        ForeignKey(
            entity = WebAppEntity::class,
            parentColumns = ["id"],
            childColumns = ["app_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["app_id"]),
        Index(value = ["profile_name"], unique = true),
    ],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "app_id") val appId: Long,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "profile_name") val profileName: String,
    val label: String = "",
    @ColumnInfo(name = "color_hex") val colorHex: String = "#7DA2FF",
    @ColumnInfo(name = "last_url") val lastUrl: String? = null,
    @ColumnInfo(name = "last_opened_at") val lastOpenedAt: Long = 0L,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "usage_percent") val usagePercent: Int? = null,
    @ColumnInfo(name = "usage_reset_text") val usageResetText: String? = null,
    @ColumnInfo(name = "usage_reset_epoch_ms") val usageResetEpochMs: Long? = null,
    @ColumnInfo(name = "usage_remaining_tokens") val usageRemainingTokens: String? = null,
    @ColumnInfo(name = "usage_last_checked_at") val usageLastCheckedAt: Long = 0L,
    @ColumnInfo(name = "usage_reminder_scheduled") val usageReminderScheduled: Boolean = false,
    @ColumnInfo(name = "desktop_mode") val desktopMode: Boolean = false,
)

data class AppWithAccounts(
    @Embedded val app: WebAppEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "app_id",
    )
    val accounts: List<AccountEntity>,
)

/**
 * Joined view used by the top tab strip and active session switcher.
 */
data class AccountSessionItem(
    val account: AccountEntity,
    val app: WebAppEntity,
)
