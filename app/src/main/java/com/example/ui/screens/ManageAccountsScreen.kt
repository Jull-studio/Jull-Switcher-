package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountEntity
import com.example.data.AccountSessionItem
import com.example.data.AppWithAccounts
import com.example.data.UrlValidator
import com.example.data.WebAppEntity
import com.example.ui.MainUiState
import com.example.ui.components.MultiProfileWarningCard
import com.example.ui.components.NeuPressable
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.components.parseAccountColor
import com.example.ui.theme.MonoCaptionStyle
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuShadow
import com.example.ui.theme.NeuSuccess
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary

@Composable
fun ManageAccountsScreen(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onAddApp: () -> Unit,
    onEditApp: (WebAppEntity) -> Unit,
    onDeleteApp: (AppWithAccounts) -> Unit,
    onAddAccount: (Long) -> Unit,
    onOpenAccount: (Long) -> Unit,
    onEditAccount: (AccountEntity) -> Unit,
    onLogoutAccount: (AccountSessionItem) -> Unit,
    onDeleteAccount: (AccountSessionItem) -> Unit,
    onHibernateAccount: (AccountSessionItem) -> Unit,
    onWakeAccount: (AccountSessionItem) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomDockPadding + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.manage_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = NeuTextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.manage_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeuTextSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onAddApp,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeuAccent,
                            contentColor = NeuOnAccent,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("manage_add_app_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_add))
                    }
                }

                if (uiState.isReady && !uiState.poolSnapshot.isMultiProfileSupported) {
                    MultiProfileWarningCard()
                }
            }
        }

        if (uiState.appsWithAccounts.isEmpty()) {
            item(key = "empty_apps") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuRaisedSurface(cornerRadius = 22.dp)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = stringResource(R.string.manage_no_apps_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = NeuTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.manage_no_apps_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onAddApp,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeuAccent,
                            contentColor = NeuOnAccent,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("empty_add_app_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.manage_add_app))
                    }
                }
            }
        } else {
            items(uiState.appsWithAccounts, key = { it.app.id }) { group ->
                WebAppGroupCard(
                    group = group,
                    activeInMemoryIds = uiState.poolSnapshot.activeAccountIds,
                    hibernatedIds = uiState.runtimeState.hibernatedAccountIds,
                    onEditApp = { onEditApp(group.app) },
                    onDeleteApp = { onDeleteApp(group) },
                    onAddAccount = { onAddAccount(group.app.id) },
                    onOpenAccount = onOpenAccount,
                    onEditAccount = onEditAccount,
                    onHibernateAccount = { account ->
                        onHibernateAccount(AccountSessionItem(account, group.app))
                    },
                    onWakeAccount = { account ->
                        onWakeAccount(AccountSessionItem(account, group.app))
                    },
                    onLogoutAccount = { account ->
                        onLogoutAccount(AccountSessionItem(account, group.app))
                    },
                    onDeleteAccount = { account ->
                        onDeleteAccount(AccountSessionItem(account, group.app))
                    },
                )
            }
        }

        item(key = "backup_restore_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.backup_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NeuTextPrimary,
                    )
                    Text(
                        text = stringResource(R.string.backup_section_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NeuPressable(
                        onClick = onExportBackup,
                        cornerRadius = 12.dp,
                        fillColor = NeuAccentContainer,
                        borderColor = NeuAccent.copy(alpha = 0.45f),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("backup_export_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileUpload,
                                contentDescription = null,
                                tint = NeuAccent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.backup_export_action),
                                style = MaterialTheme.typography.labelLarge,
                                color = NeuAccent,
                            )
                        }
                    }

                    NeuPressable(
                        onClick = onImportBackup,
                        cornerRadius = 12.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("backup_import_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = null,
                                tint = NeuTextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.backup_import_action),
                                style = MaterialTheme.typography.labelLarge,
                                color = NeuTextPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebAppGroupCard(
    group: AppWithAccounts,
    activeInMemoryIds: Set<Long>,
    hibernatedIds: Set<Long>,
    onEditApp: () -> Unit,
    onDeleteApp: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    onEditAccount: (AccountEntity) -> Unit,
    onHibernateAccount: (AccountEntity) -> Unit,
    onWakeAccount: (AccountEntity) -> Unit,
    onLogoutAccount: (AccountEntity) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuRaisedSurface(cornerRadius = 20.dp)
            .padding(16.dp)
            .testTag("app_card_${group.app.id}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // App header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .neuSunkenSurface(cornerRadius = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = NeuAccent,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.app.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = NeuTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = UrlValidator.extractHost(group.app.url).ifBlank { group.app.url },
                    style = MonoCaptionStyle,
                    color = NeuTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onEditApp,
                modifier = Modifier.testTag("edit_app_${group.app.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.action_edit),
                    tint = NeuTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onDeleteApp,
                modifier = Modifier.testTag("delete_app_${group.app.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = NeuDanger,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Accounts list
        if (group.accounts.isEmpty()) {
            Text(
                text = stringResource(R.string.manage_no_accounts_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .neuSunkenSurface(cornerRadius = 12.dp)
                    .padding(14.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                group.accounts.forEach { account ->
                    AccountRowItem(
                        account = account,
                        isActiveInMemory = activeInMemoryIds.contains(account.id),
                        isHibernated = hibernatedIds.contains(account.id),
                        onOpen = { onOpenAccount(account.id) },
                        onEdit = { onEditAccount(account) },
                        onHibernate = { onHibernateAccount(account) },
                        onWake = { onWakeAccount(account) },
                        onLogout = { onLogoutAccount(account) },
                        onDelete = { onDeleteAccount(account) },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(NeuShadow.copy(alpha = 0.7f)),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.manage_account_count_format, group.accounts.size),
                style = MaterialTheme.typography.labelMedium,
                color = NeuTextSecondary,
            )
            NeuPressable(
                onClick = onAddAccount,
                cornerRadius = 12.dp,
                fillColor = NeuAccentContainer,
                borderColor = NeuAccent.copy(alpha = 0.45f),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add_account_for_app_${group.app.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.manage_add_account),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountRowItem(
    account: AccountEntity,
    isActiveInMemory: Boolean,
    isHibernated: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onHibernate: () -> Unit,
    onWake: () -> Unit,
    onLogout: () -> Unit,
    onDelete: () -> Unit,
) {
    val accountColor = parseAccountColor(account.colorHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuSunkenSurface(cornerRadius = 14.dp)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)
            .testTag("account_row_${account.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(accountColor),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = account.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = NeuTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (account.label.isNotBlank()) {
                        Text(
                            text = account.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = accountColor,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(accountColor.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(
                            when {
                                isHibernated -> R.string.status_hibernated
                                isActiveInMemory -> R.string.manage_account_active_now
                                else -> R.string.manage_account_saved
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isHibernated -> NeuTextMuted
                            isActiveInMemory -> NeuSuccess
                            else -> NeuTextMuted
                        },
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeuTextMuted,
                    )
                    Text(
                        text = account.profileName.takeLast(8),
                        style = MonoCaptionStyle,
                        color = NeuTextMuted,
                        maxLines = 1,
                    )
                }
            }
            NeuPressable(
                onClick = onOpen,
                cornerRadius = 10.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(end = 6.dp)
                    .testTag("open_account_${account.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_open),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeuAccent,
                    )
                }
            }
        }

        // Secondary action row with generous 48dp touch targets
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isHibernated) {
                IconButton(
                    onClick = onWake,
                    modifier = Modifier.testTag("wake_account_${account.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.action_wake),
                        tint = NeuSuccess,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = onHibernate,
                    modifier = Modifier.testTag("hibernate_account_${account.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bedtime,
                        contentDescription = stringResource(R.string.action_hibernate),
                        tint = NeuTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_account_${account.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.action_edit),
                    tint = NeuTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onLogout,
                modifier = Modifier.testTag("logout_account_${account.id}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = stringResource(R.string.action_logout),
                    tint = NeuTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_account_${account.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = NeuDanger,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
