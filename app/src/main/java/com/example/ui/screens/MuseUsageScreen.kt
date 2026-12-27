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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountSessionItem
import com.example.muse.MuseUsageParser
import com.example.ui.MainUiState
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
import com.example.ui.theme.NeuSuccess
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.ui.theme.NeuWarning

@Composable
fun MuseUsageScreen(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onCheckUsage: (AccountSessionItem) -> Unit,
    onOpenAccount: (Long) -> Unit,
    onAddMuseAccount: () -> Unit,
    onTestResetNotification: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val museAccounts = uiState.museSessionsSortedByReset

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase)
            .testTag("muse_usage_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomDockPadding + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.muse_summary_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = NeuTextPrimary,
                )
                Text(
                    text = stringResource(R.string.muse_summary_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextSecondary,
                )
            }
        }

        if (museAccounts.isEmpty()) {
            item(key = "empty_muse") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuRaisedSurface(cornerRadius = 22.dp)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .neuSunkenSurface(cornerRadius = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Analytics,
                            contentDescription = null,
                            tint = NeuAccent,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.muse_summary_empty_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = NeuTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.muse_summary_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onAddMuseAccount,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeuAccent,
                            contentColor = NeuOnAccent,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("empty_add_muse_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.muse_add_account_cta))
                    }
                }
            }
        } else {
            items(museAccounts, key = { it.account.id }) { item ->
                MuseAccountSummaryCard(
                    item = item,
                    onCheckUsage = { onCheckUsage(item) },
                    onOpen = { onOpenAccount(item.account.id) },
                )
            }
        }

        item(key = "test_notification") {
            NeuPressable(
                onClick = onTestResetNotification,
                cornerRadius = 14.dp,
                fillColor = NeuAccentContainer,
                borderColor = NeuAccent.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("muse_test_notif_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.muse_test_notif_button),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuAccent,
                    )
                }
            }
        }

        item(key = "privacy_note") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuSunkenSurface(cornerRadius = 16.dp)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = NeuAccent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Text(
                    text = stringResource(R.string.muse_privacy_local_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextSecondary,
                )
            }
        }
    }
}

@Composable
private fun MuseAccountSummaryCard(
    item: AccountSessionItem,
    onCheckUsage: () -> Unit,
    onOpen: () -> Unit,
) {
    val account = item.account
    val accountColor = parseAccountColor(account.colorHex)
    val unreadable = stringResource(R.string.muse_unreadable)
    val usedPercent = account.usagePercent
    val progressColor = usageThresholdColor(usedPercent, accountColor)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuRaisedSurface(cornerRadius = 20.dp)
            .padding(16.dp)
            .testTag("muse_card_${account.id}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row: color dot + name + label + reminder chip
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
                Text(
                    text = if (account.usageLastCheckedAt > 0L) {
                        stringResource(
                            R.string.muse_last_checked_short,
                            MuseUsageParser.formatCheckedTime(account.usageLastCheckedAt),
                        )
                    } else {
                        stringResource(R.string.muse_never_checked)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuTextMuted,
                )
            }

            if (account.usageReminderScheduled) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NeuSuccess.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = stringResource(R.string.muse_reminder_scheduled),
                        tint = NeuSuccess,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        // Progress bar + percentage readout
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.muse_label_percent),
                    style = MaterialTheme.typography.labelMedium,
                    color = NeuTextSecondary,
                )
                Text(
                    text = if (usedPercent != null) {
                        stringResource(R.string.muse_used_format, usedPercent)
                    } else {
                        unreadable
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (usedPercent != null) progressColor else NeuTextMuted,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(NeuSurfaceSunken),
            ) {
                if (usedPercent != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((usedPercent.coerceIn(0, 100)) / 100f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(progressColor),
                    )
                }
            }
        }

        // Reset date & Remaining tokens readouts
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            UsageMetricTile(
                label = stringResource(R.string.muse_label_reset),
                value = account.usageResetText?.takeIf { it.isNotBlank() } ?: unreadable,
                isReadable = !account.usageResetText.isNullOrBlank(),
                modifier = Modifier.weight(1f),
            )
            UsageMetricTile(
                label = stringResource(R.string.muse_label_tokens),
                value = account.usageRemainingTokens?.takeIf { it.isNotBlank() } ?: unreadable,
                isReadable = !account.usageRemainingTokens.isNullOrBlank(),
                modifier = Modifier.weight(1f),
            )
        }

        // Action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NeuPressable(
                onClick = onCheckUsage,
                cornerRadius = 12.dp,
                fillColor = NeuAccentContainer,
                borderColor = NeuAccent.copy(alpha = 0.45f),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("muse_check_usage_${account.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.muse_check_usage),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuAccent,
                    )
                }
            }

            NeuPressable(
                onClick = onOpen,
                cornerRadius = 12.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("muse_open_account_${account.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = NeuTextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_open),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeuTextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageMetricTile(
    label: String,
    value: String,
    isReadable: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .neuSunkenSurface(cornerRadius = 12.dp)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NeuTextMuted,
        )
        Text(
            text = value,
            style = if (isReadable) MonoCaptionStyle else MaterialTheme.typography.bodyMedium,
            color = if (isReadable) NeuTextPrimary else NeuTextMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun usageThresholdColor(percent: Int?, fallback: Color): Color {
    if (percent == null) return fallback
    return when {
        percent >= 90 -> NeuDanger
        percent >= 75 -> NeuWarning
        else -> NeuSuccess
    }
}
