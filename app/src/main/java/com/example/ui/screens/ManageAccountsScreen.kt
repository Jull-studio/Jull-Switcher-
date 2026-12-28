package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.AccountEntity
import com.example.data.AccountLoginStatus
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
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuOutline
import com.example.ui.theme.NeuShadow
import com.example.ui.theme.NeuSuccess
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.ui.theme.NeuWarning

@Composable
fun ManageAccountsScreen(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onAddApp: () -> Unit,
    onEditApp: (WebAppEntity) -> Unit,
    onDeleteApp: (AppWithAccounts) -> Unit,
    onHibernateAllApp: (AppWithAccounts) -> Unit = {},
    onAddAccount: (Long) -> Unit,
    onOpenAccount: (Long) -> Unit,
    onEditAccount: (AccountEntity) -> Unit,
    onLogoutAccount: (AccountSessionItem) -> Unit,
    onDeleteAccount: (AccountSessionItem) -> Unit,
    onHibernateAccount: (AccountSessionItem) -> Unit,
    onWakeAccount: (AccountSessionItem) -> Unit,
    onCreateShortcut: (AccountSessionItem) -> Unit = {},
    onReorderAccounts: (List<Long>) -> Unit = {},
    onRetryProfileCleanup: (Long) -> Unit = {},
    onDismissProfileCleanup: (Long) -> Unit = {},
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportEncryptedBackup: () -> Unit = {},
    onImportEncryptedBackup: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var backupMenuExpanded by remember { mutableStateOf(false) }
    var collapsedAppIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomDockPadding + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.manage_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = NeuTextPrimary,
                        modifier = Modifier.weight(1f),
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = onAddApp,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeuAccent,
                                contentColor = NeuOnAccent,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("manage_add_app_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_add),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { backupMenuExpanded = true },
                                modifier = Modifier.testTag("manage_backup_menu_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.backup_menu_desc),
                                    tint = NeuTextPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = backupMenuExpanded,
                                onDismissRequest = { backupMenuExpanded = false },
                                containerColor = NeuSurfaceElevated,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.backup_export_action), color = NeuTextPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.FileUpload,
                                            contentDescription = null,
                                            tint = NeuAccent,
                                        )
                                    },
                                    onClick = {
                                        backupMenuExpanded = false
                                        onExportBackup()
                                    },
                                    modifier = Modifier.testTag("backup_export_button"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.backup_import_action), color = NeuTextPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.FileDownload,
                                            contentDescription = null,
                                            tint = NeuTextSecondary,
                                        )
                                    },
                                    onClick = {
                                        backupMenuExpanded = false
                                        onImportBackup()
                                    },
                                    modifier = Modifier.testTag("backup_import_button"),
                                )
                                HorizontalDivider(color = NeuOutline)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.encrypted_backup_export_action),
                                            color = NeuTextPrimary,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = NeuAccent,
                                        )
                                    },
                                    onClick = {
                                        backupMenuExpanded = false
                                        onExportEncryptedBackup()
                                    },
                                    modifier = Modifier.testTag("backup_encrypted_export_button"),
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.encrypted_backup_import_action),
                                            color = NeuTextPrimary,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.LockOpen,
                                            contentDescription = null,
                                            tint = NeuTextSecondary,
                                        )
                                    },
                                    onClick = {
                                        backupMenuExpanded = false
                                        onImportEncryptedBackup()
                                    },
                                    modifier = Modifier.testTag("backup_encrypted_import_button"),
                                )
                            }
                        }
                    }
                }

                if (uiState.isReady && !uiState.poolSnapshot.isMultiProfileSupported) {
                    MultiProfileWarningCard()
                }

                uiState.runtimeState.pendingCleanups.values.forEach { pending ->
                    ProfileCleanupBanner(
                        pending = pending,
                        onRetry = { onRetryProfileCleanup(pending.accountId) },
                        onDismiss = { onDismissProfileCleanup(pending.accountId) },
                    )
                }
            }
        }

        if (uiState.appsWithAccounts.isEmpty()) {
            item(key = "empty_apps") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuRaisedSurface(cornerRadius = 20.dp)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Apps,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = stringResource(R.string.manage_no_apps_title),
                        style = MaterialTheme.typography.titleMedium,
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
                        shape = RoundedCornerShape(12.dp),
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
                val isExpanded = !collapsedAppIds.contains(group.app.id)
                WebAppGroupCard(
                    group = group,
                    isExpanded = isExpanded,
                    onToggleExpand = {
                        collapsedAppIds = if (isExpanded) {
                            collapsedAppIds + group.app.id
                        } else {
                            collapsedAppIds - group.app.id
                        }
                    },
                    activeInMemoryIds = uiState.poolSnapshot.activeAccountIds,
                    hibernatedIds = uiState.runtimeState.hibernatedAccountIds,
                    onEditApp = { onEditApp(group.app) },
                    onDeleteApp = { onDeleteApp(group) },
                    onHibernateAllApp = { onHibernateAllApp(group) },
                    onAddAccount = { onAddAccount(group.app.id) },
                    onOpenAccount = onOpenAccount,
                    onEditAccount = onEditAccount,
                    onHibernateAccount = { account ->
                        onHibernateAccount(AccountSessionItem(account, group.app))
                    },
                    onWakeAccount = { account ->
                        onWakeAccount(AccountSessionItem(account, group.app))
                    },
                    onCreateShortcut = { account ->
                        onCreateShortcut(AccountSessionItem(account, group.app))
                    },
                    onReorderAccounts = onReorderAccounts,
                    onLogoutAccount = { account ->
                        onLogoutAccount(AccountSessionItem(account, group.app))
                    },
                    onDeleteAccount = { account ->
                        onDeleteAccount(AccountSessionItem(account, group.app))
                    },
                )
            }
        }
    }
}

@Composable
private fun WebAppGroupCard(
    group: AppWithAccounts,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    activeInMemoryIds: Set<Long>,
    hibernatedIds: Set<Long>,
    onEditApp: () -> Unit,
    onDeleteApp: () -> Unit,
    onHibernateAllApp: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenAccount: (Long) -> Unit,
    onEditAccount: (AccountEntity) -> Unit,
    onHibernateAccount: (AccountEntity) -> Unit,
    onWakeAccount: (AccountEntity) -> Unit,
    onCreateShortcut: (AccountEntity) -> Unit,
    onReorderAccounts: (List<Long>) -> Unit,
    onLogoutAccount: (AccountEntity) -> Unit,
    onDeleteAccount: (AccountEntity) -> Unit,
) {
    var appMenuExpanded by remember { mutableStateOf(false) }
    var localAccounts by remember(group.accounts) { mutableStateOf(group.accounts) }
    var draggedAccountId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightsPx = remember { mutableStateMapOf<Long, Int>() }
    val density = LocalDensity.current
    val fallbackRowHeightPx = remember(density) { with(density) { 68.dp.toPx() } }
    val rowGapPx = remember(density) { with(density) { 8.dp.toPx() } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuRaisedSurface(cornerRadius = 18.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("app_card_${group.app.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Collapsible app header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 4.dp)
                .testTag("app_header_${group.app.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .neuSunkenSurface(cornerRadius = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = NeuAccent,
                    modifier = Modifier.size(19.dp),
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
                    text = "${UrlValidator.extractHost(group.app.url).ifBlank { group.app.url }} • ${
                        stringResource(R.string.manage_account_count_format, group.accounts.size)
                    }",
                    style = MonoCaptionStyle,
                    color = NeuTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onAddAccount,
                modifier = Modifier.testTag("add_account_for_app_${group.app.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.manage_add_account_for_app_desc, group.app.name),
                    tint = NeuAccent,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box {
                IconButton(
                    onClick = { appMenuExpanded = true },
                    modifier = Modifier.testTag("app_menu_${group.app.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.manage_app_menu_desc, group.app.name),
                        tint = NeuTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = appMenuExpanded,
                    onDismissRequest = { appMenuExpanded = false },
                    containerColor = NeuSurfaceElevated,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_edit), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = NeuTextSecondary,
                            )
                        },
                        onClick = {
                            appMenuExpanded = false
                            onEditApp()
                        },
                        modifier = Modifier.testTag("edit_app_${group.app.id}"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_hibernate_all_app),
                                color = if (group.accounts.isNotEmpty()) NeuTextPrimary else NeuTextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = null,
                                tint = if (group.accounts.isNotEmpty()) NeuTextSecondary else NeuTextMuted,
                            )
                        },
                        enabled = group.accounts.isNotEmpty(),
                        onClick = {
                            appMenuExpanded = false
                            onHibernateAllApp()
                        },
                        modifier = Modifier.testTag("hibernate_all_app_${group.app.id}"),
                    )
                    HorizontalDivider(color = NeuOutline)
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete), color = NeuDanger) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = NeuDanger,
                            )
                        },
                        onClick = {
                            appMenuExpanded = false
                            onDeleteApp()
                        },
                        modifier = Modifier.testTag("delete_app_${group.app.id}"),
                    )
                }
            }

            Icon(
                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = stringResource(
                    if (isExpanded) R.string.manage_collapse_desc else R.string.manage_expand_desc,
                ),
                tint = NeuTextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(NeuShadow.copy(alpha = 0.65f)),
                )

                if (group.accounts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.manage_no_accounts_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuSunkenSurface(cornerRadius = 12.dp)
                            .padding(12.dp),
                    )
                } else {
                    val moveUpLabel = stringResource(R.string.reorder_move_up)
                    val moveDownLabel = stringResource(R.string.reorder_move_down)
                    val canReorder = localAccounts.size > 1
                    val originalIds = group.accounts.map { it.id }

                    localAccounts.forEachIndexed { index, account ->
                        key(account.id) {
                            val isDragging = draggedAccountId == account.id
                            val moveUpAction = if (index > 0) {
                                CustomAccessibilityAction(moveUpLabel) {
                                    val mutable = localAccounts.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index - 1, moved)
                                    localAccounts = mutable
                                    onReorderAccounts(mutable.map { it.id })
                                    true
                                }
                            } else {
                                null
                            }
                            val moveDownAction = if (index < localAccounts.lastIndex) {
                                CustomAccessibilityAction(moveDownLabel) {
                                    val mutable = localAccounts.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index + 1, moved)
                                    localAccounts = mutable
                                    onReorderAccounts(mutable.map { it.id })
                                    true
                                }
                            } else {
                                null
                            }
                            val accessibilityMoves = listOfNotNull(moveUpAction, moveDownAction)

                            AccountRowItem(
                                account = account,
                                isActiveInMemory = activeInMemoryIds.contains(account.id),
                                isHibernated = hibernatedIds.contains(account.id),
                                showDragHandle = canReorder,
                                isDragging = isDragging,
                                dragModifier = if (canReorder) {
                                    Modifier.pointerInput(account.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggedAccountId = account.id
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedAccountId = null
                                                dragOffsetY = 0f
                                                val currentIds = localAccounts.map { it.id }
                                                if (currentIds != originalIds) {
                                                    onReorderAccounts(currentIds)
                                                }
                                            },
                                            onDragEnd = {
                                                draggedAccountId = null
                                                dragOffsetY = 0f
                                                val currentIds = localAccounts.map { it.id }
                                                if (currentIds != originalIds) {
                                                    onReorderAccounts(currentIds)
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val curIdx = localAccounts.indexOfFirst { it.id == account.id }
                                                if (curIdx == -1) return@detectDragGesturesAfterLongPress
                                                if (dragOffsetY > 0f && curIdx < localAccounts.lastIndex) {
                                                    val nextId = localAccounts[curIdx + 1].id
                                                    val step = (rowHeightsPx[nextId]?.toFloat() ?: fallbackRowHeightPx) + rowGapPx
                                                    if (dragOffsetY >= step * 0.55f) {
                                                        val mutable = localAccounts.toMutableList()
                                                        val moved = mutable.removeAt(curIdx)
                                                        mutable.add(curIdx + 1, moved)
                                                        localAccounts = mutable
                                                        dragOffsetY -= step
                                                    }
                                                } else if (dragOffsetY < 0f && curIdx > 0) {
                                                    val prevId = localAccounts[curIdx - 1].id
                                                    val step = (rowHeightsPx[prevId]?.toFloat() ?: fallbackRowHeightPx) + rowGapPx
                                                    if (dragOffsetY <= -step * 0.55f) {
                                                        val mutable = localAccounts.toMutableList()
                                                        val moved = mutable.removeAt(curIdx)
                                                        mutable.add(curIdx - 1, moved)
                                                        localAccounts = mutable
                                                        dragOffsetY += step
                                                    }
                                                }
                                            },
                                        )
                                    }
                                } else {
                                    Modifier
                                },
                                rowModifier = Modifier
                                    .onSizeChanged { size -> rowHeightsPx[account.id] = size.height }
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) dragOffsetY else 0f
                                        scaleX = if (isDragging) 1.02f else 1f
                                        scaleY = if (isDragging) 1.02f else 1f
                                        shadowElevation = if (isDragging) 12f else 0f
                                    }
                                    .semantics {
                                        if (accessibilityMoves.isNotEmpty()) {
                                            customActions = accessibilityMoves
                                        }
                                    },
                                onOpen = { onOpenAccount(account.id) },
                                onEdit = { onEditAccount(account) },
                                onHibernate = { onHibernateAccount(account) },
                                onWake = { onWakeAccount(account) },
                                onCreateShortcut = { onCreateShortcut(account) },
                                onLogout = { onLogoutAccount(account) },
                                onDelete = { onDeleteAccount(account) },
                            )
                        }
                    }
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
    showDragHandle: Boolean,
    isDragging: Boolean,
    dragModifier: Modifier,
    rowModifier: Modifier,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onHibernate: () -> Unit,
    onWake: () -> Unit,
    onCreateShortcut: () -> Unit,
    onLogout: () -> Unit,
    onDelete: () -> Unit,
) {
    val accountColor = parseAccountColor(account.colorHex)
    var menuExpanded by remember { mutableStateOf(false) }

    val sessionStatusText = stringResource(
        when {
            isHibernated -> R.string.account_status_sleep
            isActiveInMemory -> R.string.account_status_active
            else -> R.string.account_status_saved
        },
    )
    val needsLogin = account.loginStatus == AccountLoginStatus.NEEDS_LOGIN
    val loginStatusText = stringResource(
        if (needsLogin) R.string.login_status_needs_login else R.string.login_status_unknown,
    )

    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .neuSunkenSurface(cornerRadius = 14.dp)
            .padding(start = if (showDragHandle) 2.dp else 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("account_row_${account.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (showDragHandle) 4.dp else 8.dp),
    ) {
        if (showDragHandle) {
            Box(
                modifier = dragModifier
                    .size(48.dp)
                    .testTag("reorder_handle_${account.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = stringResource(R.string.reorder_handle_desc, account.displayName),
                    tint = if (isDragging) NeuAccent else NeuTextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accountColor),
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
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
            Text(
                text = "$sessionStatusText · $loginStatusText",
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    needsLogin -> NeuWarning
                    !isHibernated && isActiveInMemory -> NeuSuccess
                    else -> NeuTextMuted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("account_login_status_${account.id}"),
            )
        }

        NeuPressable(
            onClick = onOpen,
            cornerRadius = 10.dp,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("open_account_${account.id}"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = stringResource(R.string.action_open_account_desc, account.displayName),
                    tint = NeuAccent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.action_open),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeuAccent,
                )
            }
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("account_menu_${account.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.manage_account_menu_desc, account.displayName),
                    tint = NeuTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = NeuSurfaceElevated,
            ) {
                if (isHibernated) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_wake), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = NeuSuccess,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onWake()
                        },
                        modifier = Modifier.testTag("wake_account_${account.id}"),
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_hibernate), color = NeuTextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = null,
                                tint = NeuTextSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onHibernate()
                        },
                        modifier = Modifier.testTag("hibernate_account_${account.id}"),
                    )
                }

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit), color = NeuTextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = NeuTextSecondary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                    modifier = Modifier.testTag("edit_account_${account.id}"),
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_create_shortcut), color = NeuTextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.AddToHomeScreen,
                            contentDescription = null,
                            tint = NeuAccent,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onCreateShortcut()
                    },
                    modifier = Modifier.testTag("create_shortcut_${account.id}"),
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_logout_short), color = NeuTextPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = NeuTextSecondary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onLogout()
                    },
                    modifier = Modifier.testTag("logout_account_${account.id}"),
                )

                HorizontalDivider(color = NeuOutline)

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), color = NeuDanger) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = NeuDanger,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("delete_account_${account.id}"),
                )
            }
        }
    }
}
