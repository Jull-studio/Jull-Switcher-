package com.example.ui.screens

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountSessionItem
import com.example.data.UrlValidator
import com.example.muse.MuseUsageParser
import com.example.ui.MainUiState
import com.example.ui.components.MultiProfileWarningCard
import com.example.ui.components.NeuPressable
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.components.neuTextFieldColors
import com.example.ui.components.parseAccountColor
import com.example.ui.theme.MonoCaptionStyle
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuHighlight
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuOutline
import com.example.ui.theme.NeuShadow
import com.example.ui.theme.NeuSuccess
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.webview.WebViewPageState

@Composable
fun SessionsScreen(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onSelectAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
    onOpenManageApps: () -> Unit,
    onAcquireWebView: (AccountSessionItem) -> WebView?,
    onBack: (AccountSessionItem) -> Boolean,
    onForward: (AccountSessionItem) -> Unit,
    onReload: (AccountSessionItem) -> Unit,
    onHome: (AccountSessionItem) -> Unit,
    onLogoutRequest: (AccountSessionItem) -> Unit,
    onOpenLoginLink: (AccountSessionItem, String) -> Int?,
    onToggleDualMode: () -> Unit,
    onSelectSecondaryAccount: (Long) -> Unit,
    onUpdateDualSplitRatio: (Float) -> Unit,
    onHibernateAccount: (AccountSessionItem) -> Unit,
    onWakeAccount: (AccountSessionItem) -> Unit,
    onDismissShareBanner: () -> Unit,
    onCheckMuseUsage: (AccountSessionItem) -> Unit,
    onReadMuseUsage: (AccountSessionItem) -> Unit,
    onDismissMuseGuide: () -> Unit,
    onGetPopupWebView: (Long) -> WebView?,
    onPopupBack: () -> Boolean,
    onClosePopup: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeSession = uiState.activeSession
    val activePageState = activeSession?.let { uiState.poolSnapshot.pageStates[it.account.id] }
    val popupState = uiState.poolSnapshot.popupState
    var showLoginLinkBar by remember { mutableStateOf(false) }

    BackHandler(enabled = popupState != null) {
        if (!onPopupBack()) onClosePopup()
    }

    BackHandler(enabled = popupState == null && activeSession != null && activePageState?.canGoBack == true) {
        activeSession?.let(onBack)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NeuBase),
        ) {
        TopSessionsHeader(
            activeCount = uiState.poolSnapshot.activeAccountIds.size,
            isMultiProfileSupported = uiState.poolSnapshot.isMultiProfileSupported,
            isDualMode = uiState.runtimeState.isDualMode,
            canToggleDualMode = uiState.sessionItems.isNotEmpty(),
            onToggleDualMode = onToggleDualMode,
        )

        AccountTabStrip(
            sessions = uiState.sessionItems,
            activeAccountId = activeSession?.account?.id,
            activeInMemoryIds = uiState.poolSnapshot.activeAccountIds,
            hibernatedIds = uiState.runtimeState.hibernatedAccountIds,
            onSelectAccount = onSelectAccount,
            onAddAccount = onAddAccount,
        )

        when {
            !uiState.isReady -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(NeuBase),
                )
            }

            !uiState.poolSnapshot.isMultiProfileSupported -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = bottomDockPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    MultiProfileWarningCard(modifier = Modifier.widthIn(max = 560.dp))
                }
            }

            activeSession == null -> {
                EmptySessionsView(
                    bottomDockPadding = bottomDockPadding,
                    onAddAccount = onAddAccount,
                    onOpenManageApps = onOpenManageApps,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }

            else -> {
                val accountColor = parseAccountColor(activeSession.account.colorHex)
                val primaryPageState = activePageState ?: WebViewPageState(
                    currentUrl = activeSession.account.lastUrl ?: activeSession.app.url,
                )
                val isPrimaryHibernated = uiState.runtimeState.hibernatedAccountIds.contains(activeSession.account.id)

                SessionToolbar(
                    accountColor = accountColor,
                    session = activeSession,
                    pageState = primaryPageState,
                    isLoginLinkOpen = showLoginLinkBar,
                    isHibernated = isPrimaryHibernated,
                    onToggleLoginLink = { showLoginLinkBar = !showLoginLinkBar },
                    onBack = { onBack(activeSession) },
                    onForward = { onForward(activeSession) },
                    onReload = { onReload(activeSession) },
                    onHome = { onHome(activeSession) },
                    onHibernate = { onHibernateAccount(activeSession) },
                    onLogout = { onLogoutRequest(activeSession) },
                )

                AnimatedVisibility(
                    visible = showLoginLinkBar,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    LoginLinkPasteBar(
                        accountColor = accountColor,
                        onOpen = { raw ->
                            val errorRes = onOpenLoginLink(activeSession, raw)
                            if (errorRes == null) showLoginLinkBar = false
                            errorRes
                        },
                        onClose = { showLoginLinkBar = false },
                        onNotify = onNotify,
                    )
                }

                // Incoming shared content banner (never auto-sends!).
                val shareBanner = uiState.runtimeState.activeShareBanner
                if (shareBanner != null && shareBanner.accountId == activeSession.account.id) {
                    SharedContentBanner(
                        banner = shareBanner,
                        onOpenUrl = { url ->
                            onOpenLoginLink(activeSession, url)
                            onDismissShareBanner()
                        },
                        onDismiss = onDismissShareBanner,
                        onNotify = onNotify,
                    )
                }

                // Contextual Muse usage controls ("Cek usage" + "Baca") for muse.ai accounts.
                if (MuseUsageParser.isMuseApp(activeSession.app) && !isPrimaryHibernated) {
                    MuseUsageStrip(
                        session = activeSession,
                        guideState = uiState.runtimeState.museGuideState,
                        onCheckUsage = { onCheckMuseUsage(activeSession) },
                        onReadNow = { onReadMuseUsage(activeSession) },
                        onDismissGuide = onDismissMuseGuide,
                    )
                }

                if (uiState.runtimeState.isDualMode) {
                    val secondarySession = uiState.secondarySession
                    val density = LocalDensity.current
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = bottomDockPadding),
                    ) {
                        val totalHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                        val ratio = uiState.runtimeState.dualSplitRatio.coerceIn(0.25f, 0.75f)
                        val secondaryOptions = uiState.sessionItems.filter { it.account.id != activeSession.account.id }

                        Column(modifier = Modifier.fillMaxSize()) {
                            AccountWebViewPane(
                                session = activeSession,
                                pageState = primaryPageState,
                                isHibernated = isPrimaryHibernated,
                                showCompactHeader = true,
                                onAcquireWebView = onAcquireWebView,
                                onWake = onWakeAccount,
                                onReload = onReload,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(ratio),
                            )

                            DualModeDragDivider(
                                secondarySession = secondarySession,
                                availableSecondaryOptions = secondaryOptions,
                                onSelectSecondary = onSelectSecondaryAccount,
                                onDragDeltaPx = { delta ->
                                    onUpdateDualSplitRatio(ratio + (delta / totalHeightPx))
                                },
                            )

                            if (secondarySession == null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f - ratio)
                                        .background(NeuBase)
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .widthIn(max = 360.dp)
                                            .neuRaisedSurface(cornerRadius = 18.dp)
                                            .padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.dual_mode_need_second_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = NeuTextPrimary,
                                        )
                                        Text(
                                            text = stringResource(R.string.dual_mode_need_second_body),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = NeuTextSecondary,
                                            textAlign = TextAlign.Center,
                                        )
                                        Button(
                                            onClick = onAddAccount,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = NeuAccent,
                                                contentColor = NeuOnAccent,
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text(stringResource(R.string.sessions_add_account))
                                        }
                                    }
                                }
                            } else {
                                val secPageState = uiState.poolSnapshot.pageStates[secondarySession.account.id]
                                    ?: WebViewPageState(
                                        currentUrl = secondarySession.account.lastUrl ?: secondarySession.app.url,
                                    )
                                AccountWebViewPane(
                                    session = secondarySession,
                                    pageState = secPageState,
                                    isHibernated = uiState.runtimeState.hibernatedAccountIds.contains(secondarySession.account.id),
                                    showCompactHeader = true,
                                    onAcquireWebView = onAcquireWebView,
                                    onWake = onWakeAccount,
                                    onReload = onReload,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f - ratio),
                                )
                            }
                        }
                    }
                } else {
                    AccountWebViewPane(
                        session = activeSession,
                        pageState = primaryPageState,
                        isHibernated = isPrimaryHibernated,
                        showCompactHeader = false,
                        onAcquireWebView = onAcquireWebView,
                        onWake = onWakeAccount,
                        onReload = onReload,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = bottomDockPadding),
                    )
                }
            }
        }
    }

        if (popupState != null) {
            val ownerSession = uiState.sessionItems.firstOrNull { it.account.id == popupState.accountId }
            val popupColor = ownerSession?.let { parseAccountColor(it.account.colorHex) } ?: NeuAccent
            PopupLoginOverlay(
                popupState = popupState,
                accountColor = popupColor,
                webView = onGetPopupWebView(popupState.accountId),
                onBack = onPopupBack,
                onClose = onClosePopup,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomDockPadding),
            )
        }
    }
}

@Composable
private fun TopSessionsHeader(
    activeCount: Int,
    isMultiProfileSupported: Boolean,
    isDualMode: Boolean,
    canToggleDualMode: Boolean,
    onToggleDualMode: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isMultiProfileSupported) NeuSuccess else NeuDanger),
            )
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = NeuTextPrimary,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (canToggleDualMode && isMultiProfileSupported) {
                NeuPressable(
                    onClick = onToggleDualMode,
                    cornerRadius = 12.dp,
                    fillColor = if (isDualMode) NeuAccentContainer else NeuSurface,
                    borderColor = if (isDualMode) NeuAccent else NeuOutline,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("toggle_dual_mode_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Splitscreen,
                            contentDescription = stringResource(R.string.dual_mode_toggle),
                            tint = if (isDualMode) NeuAccent else NeuTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.dual_mode_toggle),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDualMode) NeuAccent else NeuTextSecondary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .neuSunkenSurface(cornerRadius = 12.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = if (isMultiProfileSupported) NeuAccent else NeuDanger,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.sessions_open_limit_info, activeCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuTextSecondary,
                )
            }
        }
    }
}

@Composable
private fun AccountTabStrip(
    sessions: List<AccountSessionItem>,
    activeAccountId: Long?,
    activeInMemoryIds: Set<Long>,
    hibernatedIds: Set<Long>,
    onSelectAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuBase),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(sessions, key = { it.account.id }) { item ->
            val isSelected = item.account.id == activeAccountId
            val isInMemory = activeInMemoryIds.contains(item.account.id)
            val isHibernated = hibernatedIds.contains(item.account.id)
            val color = parseAccountColor(item.account.colorHex)

            Column(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 108.dp, max = 188.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                    .background(if (isSelected) NeuSurfaceElevated else NeuSurface)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) color.copy(alpha = 0.65f) else NeuOutline,
                        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                    )
                    .clickable(role = Role.Tab, onClick = { onSelectAccount(item.account.id) })
                    .semantics { selected = isSelected }
                    .testTag("account_tab_${item.account.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isHibernated) {
                        Icon(
                            imageVector = Icons.Outlined.Bedtime,
                            contentDescription = stringResource(R.string.status_hibernated),
                            tint = NeuTextMuted,
                            modifier = Modifier.size(12.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isInMemory) color else color.copy(alpha = 0.45f)),
                        )
                    }
                    Column {
                        Text(
                            text = item.account.displayName,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSelected) NeuTextPrimary else NeuTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (item.account.label.isNotBlank()) {
                                "${item.app.name} • ${item.account.label}"
                            } else {
                                item.app.name
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) color else NeuTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (MuseUsageParser.isMuseApp(item.app) && item.account.usageLastCheckedAt > 0L) {
                            Spacer(modifier = Modifier.height(3.dp))
                            val pct = item.account.usagePercent
                            val barColor = usageThresholdColor(pct, color)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(NeuBase),
                            ) {
                                if (pct != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((pct.coerceIn(0, 100)) / 100f)
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(barColor),
                                    )
                                }
                            }
                            Text(
                                text = stringResource(
                                    R.string.muse_last_checked_short,
                                    MuseUsageParser.formatShortTime(item.account.usageLastCheckedAt),
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = NeuTextMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(if (isSelected) color else Color.Transparent),
                )
            }
        }

        item(key = "add_account_tab") {
            NeuPressable(
                onClick = onAddAccount,
                cornerRadius = 14.dp,
                fillColor = NeuSurface,
                borderColor = NeuHighlight,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tab_add_account_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.tab_add_account),
                    tint = NeuAccent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun SessionToolbar(
    accountColor: Color,
    session: AccountSessionItem,
    pageState: WebViewPageState,
    isLoginLinkOpen: Boolean,
    isHibernated: Boolean,
    onToggleLoginLink: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onHibernate: () -> Unit,
    onLogout: () -> Unit,
) {
    val host = UrlValidator.extractHost(pageState.currentUrl.ifBlank { session.app.url })

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuSurface)
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            enabled = pageState.canGoBack && !isHibernated,
            modifier = Modifier.testTag("toolbar_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = if (pageState.canGoBack && !isHibernated) NeuTextPrimary else NeuTextMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onForward,
            enabled = pageState.canGoForward && !isHibernated,
            modifier = Modifier.testTag("toolbar_forward_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = stringResource(R.string.action_forward),
                tint = if (pageState.canGoForward && !isHibernated) NeuTextPrimary else NeuTextMuted.copy(alpha = 0.5f),
                modifier = Modifier.size(19.dp),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 34.dp)
                .neuSunkenSurface(cornerRadius = 10.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isHibernated) NeuTextMuted else accountColor),
            )
            Text(
                text = host.ifBlank { session.app.name },
                style = MonoCaptionStyle,
                color = NeuTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onToggleLoginLink,
            modifier = Modifier.testTag("toolbar_login_link_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = stringResource(R.string.login_link_action),
                tint = if (isLoginLinkOpen) accountColor else NeuTextPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onReload,
            modifier = Modifier.testTag("toolbar_reload_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.action_reload),
                tint = NeuTextPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onHome,
            modifier = Modifier.testTag("toolbar_home_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Home,
                contentDescription = stringResource(R.string.action_home),
                tint = NeuTextPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onHibernate,
            enabled = !isHibernated,
            modifier = Modifier.testTag("toolbar_hibernate_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Bedtime,
                contentDescription = stringResource(R.string.action_hibernate),
                tint = if (isHibernated) NeuTextMuted.copy(alpha = 0.5f) else NeuTextPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = onLogout,
            modifier = Modifier.testTag("toolbar_logout_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = stringResource(R.string.action_logout),
                tint = NeuDanger,
                modifier = Modifier.size(19.dp),
            )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(NeuShadow),
    )
}

@Composable
private fun LoginLinkPasteBar(
    accountColor: Color,
    onOpen: (String) -> Int?,
    onClose: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var linkText by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuSurfaceElevated)
            .border(width = 1.dp, color = accountColor.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("login_link_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = linkText,
                onValueChange = {
                    linkText = it
                    errorRes = null
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.login_link_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                isError = errorRes != null,
                colors = neuTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        val err = onOpen(linkText)
                        if (err != null) errorRes = err else linkText = ""
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("login_link_input"),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("login_link_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = NeuTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (errorRes != null) {
            Text(
                text = stringResource(errorRes!!),
                style = MaterialTheme.typography.bodyMedium,
                color = NeuDanger,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NeuPressable(
                onClick = {
                    val clip = clipboard.getText()?.text?.trim().orEmpty()
                    if (clip.isNotEmpty()) {
                        linkText = clip
                        errorRes = null
                    } else {
                        onNotify(context.getString(R.string.login_link_clipboard_empty))
                    }
                },
                cornerRadius = 12.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("login_link_paste_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = null,
                        tint = NeuTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.login_link_paste),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuTextPrimary,
                    )
                }
            }

            Button(
                onClick = {
                    val err = onOpen(linkText)
                    if (err != null) errorRes = err else linkText = ""
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("login_link_open_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.login_link_open))
            }
        }
    }
}

@Composable
private fun EmptySessionsView(
    bottomDockPadding: Dp,
    onAddAccount: () -> Unit,
    onOpenManageApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .padding(bottom = bottomDockPadding),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .neuRaisedSurface(cornerRadius = 24.dp)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .neuSunkenSurface(cornerRadius = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tab,
                    contentDescription = null,
                    tint = NeuAccent,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = stringResource(R.string.sessions_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = NeuTextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.sessions_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onAddAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeuAccent,
                        contentColor = NeuOnAccent,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("empty_add_account_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.sessions_add_account))
                }
                NeuPressable(
                    onClick = onOpenManageApps,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("empty_manage_apps_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = NeuTextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.sessions_manage_apps),
                            style = MaterialTheme.typography.labelLarge,
                            color = NeuTextPrimary,
                        )
                    }
                }
            }
        }
    }
}
