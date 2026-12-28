package com.example.ui.screens

import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.AccountSessionItem
import com.example.data.UrlValidator
import com.example.ui.ActiveShareBanner
import com.example.ui.components.NeuPressable
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.components.parseAccountColor
import com.example.ui.theme.MonoCaptionStyle
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuHighlight
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuOutline
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.ui.PendingProfileCleanup
import com.example.ui.theme.NeuWarning
import com.example.ui.theme.NeuWarningContainer
import com.example.webview.WebViewErrorKind
import com.example.webview.WebViewPageState

/**
 * Produces a concise display label for session tabs, appending the account label or app name
 * whenever two or more accounts share the same displayName.
 */
fun formatSessionTabLabel(
    item: AccountSessionItem,
    allItems: List<AccountSessionItem>,
): String {
    val name = item.account.displayName.trim()
    val hasDuplicate = allItems.count {
        it.account.displayName.trim().equals(name, ignoreCase = true)
    } > 1
    if (!hasDuplicate) return name
    val suffix = item.account.label.trim().ifBlank { item.app.name.trim() }
    return if (suffix.isNotEmpty()) "$name ($suffix)" else name
}

@Composable
fun ProfileCleanupBanner(
    pending: PendingProfileCleanup,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .neuRaisedSurface(cornerRadius = 14.dp, fillColor = NeuWarningContainer)
            .border(
                width = 1.dp,
                color = NeuWarning.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("cleanup_pending_banner_${pending.accountId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = NeuWarning,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.cleanup_pending_title),
                style = MaterialTheme.typography.labelLarge,
                color = NeuWarning,
            )
            Text(
                text = stringResource(R.string.cleanup_pending_body, pending.displayName),
                style = MaterialTheme.typography.labelSmall,
                color = NeuTextPrimary,
            )
        }
        NeuPressable(
            onClick = onRetry,
            cornerRadius = 10.dp,
            fillColor = NeuAccentContainer,
            borderColor = NeuAccent.copy(alpha = 0.5f),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("cleanup_retry_button_${pending.accountId}"),
        ) {
            Text(
                text = stringResource(R.string.action_retry),
                style = MaterialTheme.typography.labelMedium,
                color = NeuAccent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("cleanup_dismiss_button_${pending.accountId}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = NeuTextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Renders one isolated WebView viewport with top account color stripe, progress bar,
 * error recovery, and hibernation placeholder.
 */
@Composable
fun AccountWebViewPane(
    session: AccountSessionItem,
    pageState: WebViewPageState,
    isHibernated: Boolean,
    showCompactHeader: Boolean,
    onAcquireWebView: (AccountSessionItem) -> WebView?,
    onWake: (AccountSessionItem) -> Unit,
    onReload: (AccountSessionItem) -> Unit,
    modifier: Modifier = Modifier,
    showTopIndicators: Boolean = true,
) {
    val accountColor = parseAccountColor(session.account.colorHex)

    Column(modifier = modifier.background(NeuBase)) {
        if (showTopIndicators) {
            // Thin colored stripe marking which isolated account owns this pane.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accountColor),
            )
        }

        if (showCompactHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NeuSurface)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accountColor),
                    )
                    Text(
                        text = session.account.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (session.account.label.isNotBlank()) {
                            "${session.app.name} • ${session.account.label}"
                        } else {
                            session.app.name
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = NeuTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { onReload(session) },
                    modifier = Modifier.testTag("pane_reload_${session.account.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_reload),
                        tint = NeuTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (showTopIndicators && !isHibernated && pageState.isLoading) {
            LinearProgressIndicator(
                progress = { (pageState.progress.coerceIn(5, 100)) / 100f },
                color = accountColor,
                trackColor = NeuSurfaceSunken,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(NeuBase),
        ) {
            if (isHibernated) {
                HibernatedPaneCard(
                    session = session,
                    accountColor = accountColor,
                    onWake = { onWake(session) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                key(session.account.id) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("webview_pane_${session.account.id}"),
                        factory = { context ->
                            FrameLayout(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                val wv = onAcquireWebView(session)
                                if (wv != null) {
                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                    addView(
                                        wv,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                }
                            }
                        },
                        update = { container ->
                            if (pageState.errorKind == null) {
                                val wv = onAcquireWebView(session)
                                if (wv != null && wv.parent !== container) {
                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                    container.removeAllViews()
                                    container.addView(
                                        wv,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                }
                            }
                        },
                    )
                }

                if (pageState.isLoading && pageState.progress < 25 && pageState.errorKind == null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(NeuSurfaceElevated.copy(alpha = 0.94f))
                            .border(1.dp, NeuOutline, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("pane_loading_pill_${session.account.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            color = accountColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.loading_sessions),
                            style = MaterialTheme.typography.labelMedium,
                            color = NeuTextPrimary,
                        )
                    }
                }

                if (pageState.errorKind != null) {
                    SessionErrorOverlay(
                        errorKind = pageState.errorKind,
                        errorDetail = pageState.errorDetail,
                        onRetry = { onReload(session) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
fun DualModeDragDivider(
    secondarySession: AccountSessionItem?,
    availableSecondaryOptions: List<AccountSessionItem>,
    onSelectSecondary: (Long) -> Unit,
    onDragDeltaPx: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(NeuSurfaceElevated)
            .border(width = 1.dp, color = NeuHighlight.copy(alpha = 0.55f))
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDeltaPx(dragAmount)
                }
            }
            .testTag("dual_mode_divider"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Tactile drag pill inside comfortable vertical hit area
        val dragDesc = stringResource(R.string.dual_divider_drag_desc)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .semantics { contentDescription = dragDesc },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(NeuAccent.copy(alpha = 0.75f)),
            )
        }

        if (availableSecondaryOptions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.dual_mode_pick_bottom),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuTextMuted,
                )
                availableSecondaryOptions.forEach { option ->
                    val isPicked = option.account.id == secondarySession?.account?.id
                    val optColor = parseAccountColor(option.account.colorHex)
                    val displayLabel = formatSessionTabLabel(option, availableSecondaryOptions + listOfNotNull(secondarySession))
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isPicked) optColor.copy(alpha = 0.2f) else NeuSurfaceSunken)
                            .border(
                                width = 1.dp,
                                color = if (isPicked) optColor else NeuOutline,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectSecondary(option.account.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("dual_bottom_option_${option.account.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(optColor),
                        )
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPicked) NeuTextPrimary else NeuTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SharedContentBanner(
    banner: ActiveShareBanner,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val shareCopiedMessage = stringResource(R.string.msg_share_copied)
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val extractedUrl = banner.text?.let { UrlValidator.extractFirstHttpsUrl(it) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuAccentContainer)
            .border(width = 1.dp, color = NeuAccent.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("shared_content_banner"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (banner.fileUris.isNotEmpty()) {
                    stringResource(R.string.share_banner_title_files, banner.fileUris.size)
                } else {
                    stringResource(R.string.share_banner_title_text)
                },
                style = MaterialTheme.typography.labelMedium,
                color = NeuAccent,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("share_banner_dismiss"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = NeuTextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (!banner.text.isNullOrBlank()) {
            Text(
                text = banner.text,
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeuPressable(
                    onClick = {
                        clipboard.setText(AnnotatedString(banner.text))
                        onNotify(shareCopiedMessage)
                    },
                    cornerRadius = 10.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("share_banner_copy_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = NeuTextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.share_copy_text),
                            style = MaterialTheme.typography.labelMedium,
                            color = NeuTextPrimary,
                        )
                    }
                }
                if (extractedUrl != null) {
                    NeuPressable(
                        onClick = { onOpenUrl(extractedUrl) },
                        cornerRadius = 10.dp,
                        fillColor = NeuAccent,
                        borderColor = NeuAccent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("share_banner_open_link_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = NeuOnAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.share_open_link),
                                style = MaterialTheme.typography.labelMedium,
                                color = NeuOnAccent,
                            )
                        }
                    }
                }
            }
        } else if (banner.fileUris.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AttachFile,
                    contentDescription = null,
                    tint = NeuTextPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.share_use_for_upload),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextPrimary,
                )
            }
        }
    }
}

@Composable
private fun HibernatedPaneCard(
    session: AccountSessionItem,
    accountColor: Color,
    onWake: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(NeuBase)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .neuRaisedSurface(cornerRadius = 22.dp)
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Bedtime,
                contentDescription = null,
                tint = accountColor,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = stringResource(R.string.hibernate_card_title),
                style = MaterialTheme.typography.titleMedium,
                color = NeuTextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.hibernate_card_body, session.account.displayName),
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextSecondary,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onWake,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("wake_account_button_${session.account.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_wake))
            }
        }
    }
}

@Composable
fun SessionErrorOverlay(
    errorKind: WebViewErrorKind,
    errorDetail: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val messageRes = when (errorKind) {
        WebViewErrorKind.SSL_BLOCKED -> R.string.sessions_error_ssl
        WebViewErrorKind.RENDERER_GONE -> R.string.sessions_error_renderer
        WebViewErrorKind.LOAD_FAILED -> R.string.sessions_error_title
    }

    Box(
        modifier = modifier
            .background(NeuBase)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .neuRaisedSurface(cornerRadius = 22.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = NeuDanger,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.titleMedium,
                color = NeuTextPrimary,
                textAlign = TextAlign.Center,
            )
            if (!errorDetail.isNullOrBlank()) {
                Text(
                    text = errorDetail,
                    style = MonoCaptionStyle,
                    color = NeuTextMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("session_retry_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.sessions_retry))
            }
        }
    }
}

@Composable
fun MuseUsageStrip(
    session: AccountSessionItem,
    guideState: com.example.ui.MuseGuideState?,
    onCheckUsage: () -> Unit,
    onReadNow: () -> Unit,
    onDismissGuide: () -> Unit,
) {
    val account = session.account
    val accountColor = parseAccountColor(account.colorHex)
    val usedPercent = account.usagePercent
    val isChecking = guideState?.accountId == account.id && guideState.isChecking
    val needsManual = guideState?.accountId == account.id && guideState.needsManualOpen
    val barColor = usageThresholdColor(usedPercent, accountColor)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeuSurfaceElevated)
            .border(width = 1.dp, color = NeuOutline)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("muse_usage_strip"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isChecking -> stringResource(R.string.muse_guide_checking)
                        usedPercent != null -> stringResource(R.string.muse_used_format, usedPercent)
                        account.usageLastCheckedAt > 0L -> stringResource(R.string.muse_unreadable)
                        else -> stringResource(R.string.muse_never_checked)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (usedPercent != null) barColor else NeuTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (account.usageLastCheckedAt > 0L && !isChecking) {
                    Text(
                        text = stringResource(
                            R.string.muse_last_checked_short,
                            com.example.muse.MuseUsageParser.formatCheckedTime(account.usageLastCheckedAt),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = NeuTextMuted,
                        maxLines = 1,
                    )
                }
            }

            NeuPressable(
                onClick = onCheckUsage,
                enabled = !isChecking,
                cornerRadius = 10.dp,
                fillColor = NeuSurfaceSunken,
                borderColor = accountColor.copy(alpha = 0.45f),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("muse_strip_check_button"),
            ) {
                Text(
                    text = stringResource(R.string.muse_check_usage),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }

            NeuPressable(
                onClick = onReadNow,
                enabled = !isChecking,
                cornerRadius = 10.dp,
                fillColor = NeuAccent,
                borderColor = NeuAccent,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("muse_strip_read_button"),
            ) {
                Text(
                    text = stringResource(R.string.muse_read_now),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuOnAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        if (needsManual) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuSunkenSurface(cornerRadius = 10.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.muse_guide_manual_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeuAccent,
                    )
                    Text(
                        text = stringResource(R.string.muse_guide_manual_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                    )
                }
                IconButton(
                    onClick = onDismissGuide,
                    modifier = Modifier.testTag("muse_guide_dismiss_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = NeuTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun PopupLoginOverlay(
    popupState: com.example.webview.PopupSessionState,
    accountColor: Color,
    webView: WebView?,
    onBack: () -> Boolean,
    onReload: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = UrlValidator.extractHost(popupState.currentUrl)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase)
            .testTag("popup_login_overlay"),
    ) {
        // Account color stripe reinforces that popup uses the exact same isolated profile.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(accountColor),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NeuSurfaceElevated)
                .border(width = 1.dp, color = NeuOutline)
                .padding(horizontal = 2.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onBack() },
                enabled = popupState.canGoBack,
                modifier = Modifier.testTag("popup_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.popup_back_desc),
                    tint = if (popupState.canGoBack) NeuTextPrimary else NeuTextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                Text(
                    text = popupState.pageTitle.ifBlank { stringResource(R.string.popup_login_title) },
                    style = MaterialTheme.typography.labelLarge,
                    color = NeuTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = host.ifBlank { stringResource(R.string.sessions_isolated_badge) },
                    style = MonoCaptionStyle,
                    color = accountColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("popup_active_domain"),
                )
            }
            IconButton(
                onClick = onReload,
                modifier = Modifier.testTag("popup_reload_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.popup_reload_desc),
                    tint = NeuTextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("popup_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.popup_close_desc),
                    tint = NeuTextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        if (popupState.isLoading) {
            LinearProgressIndicator(
                progress = { (popupState.progress.coerceIn(5, 100)) / 100f },
                color = accountColor,
                trackColor = NeuSurfaceSunken,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
            )
        }

        if (webView != null) {
            key(webView.hashCode()) {
                AndroidView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("popup_webview_container"),
                    factory = { context ->
                        FrameLayout(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            addView(
                                webView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                    update = { container ->
                        if (webView.parent !== container) {
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            container.removeAllViews()
                            container.addView(
                                webView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                )
            }
        }
    }
}

