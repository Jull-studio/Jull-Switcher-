package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountSessionItem
import com.example.ui.PendingSharePayload
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary

@Composable
fun ShareToAccountDialog(
    payload: PendingSharePayload,
    sessions: List<AccountSessionItem>,
    onSelectAccount: (AccountSessionItem) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NeuSurface,
        titleContentColor = NeuTextPrimary,
        textContentColor = NeuTextSecondary,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = null,
                tint = NeuAccent,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = stringResource(R.string.share_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.share_dialog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextSecondary,
                )

                // Preview card of incoming shared text / files
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuSunkenSurface(cornerRadius = 12.dp)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!payload.text.isNullOrBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TextFields,
                                contentDescription = null,
                                tint = NeuAccent,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp),
                            )
                            Text(
                                text = payload.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeuTextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (payload.fileUris.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = null,
                                tint = NeuAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.share_preview_files, payload.fileUris.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = NeuTextPrimary,
                            )
                        }
                    }
                }

                if (sessions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.share_no_accounts),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextMuted,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(sessions, key = { it.account.id }) { item ->
                            val color = parseAccountColor(item.account.colorHex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .neuSunkenSurface(cornerRadius = 14.dp)
                                    .clickable { onSelectAccount(item) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("share_target_${item.account.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(color),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.account.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NeuTextPrimary,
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
                                        color = color,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("share_dialog_cancel"),
            ) {
                Text(stringResource(R.string.action_cancel), color = NeuTextSecondary)
            }
        },
    )
}
