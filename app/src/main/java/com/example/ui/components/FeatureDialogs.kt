package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PromptTemplateEntity
import com.example.security.EncryptedSessionBackupManager
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuOutline
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary

@Composable
fun EncryptedBackupPassphraseDialog(
    isExport: Boolean,
    isProcessing: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    val transformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        containerColor = NeuSurface,
        titleContentColor = NeuTextPrimary,
        textContentColor = NeuTextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    if (isExport) {
                        R.string.encrypted_backup_dialog_export_title
                    } else {
                        R.string.encrypted_backup_dialog_import_title
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuSunkenSurface(cornerRadius = 12.dp)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        text = stringResource(
                            if (isExport) {
                                R.string.encrypted_backup_dialog_export_note
                            } else {
                                R.string.encrypted_backup_dialog_import_note
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                    )
                }

                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        errorRes = null
                    },
                    label = { Text(stringResource(R.string.encrypted_backup_passphrase_label)) },
                    singleLine = true,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassphrase = !showPassphrase }) {
                            Icon(
                                imageVector = if (showPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(
                                    if (showPassphrase) {
                                        R.string.encrypted_backup_hide_passphrase
                                    } else {
                                        R.string.encrypted_backup_show_passphrase
                                    },
                                ),
                                tint = NeuTextSecondary,
                            )
                        }
                    },
                    isError = errorRes != null,
                    colors = neuTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("encrypted_backup_passphrase_input"),
                )

                if (isExport) {
                    OutlinedTextField(
                        value = confirmPassphrase,
                        onValueChange = {
                            confirmPassphrase = it
                            errorRes = null
                        },
                        label = { Text(stringResource(R.string.encrypted_backup_passphrase_confirm_label)) },
                        singleLine = true,
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = errorRes == R.string.encrypted_backup_error_mismatch,
                        colors = neuTextFieldColors(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("encrypted_backup_confirm_input"),
                    )
                }

                if (errorRes != null) {
                    Text(
                        text = stringResource(errorRes!!),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuDanger,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isProcessing,
                onClick = {
                    passphrase = ""
                    confirmPassphrase = ""
                    onDismiss()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("encrypted_backup_cancel_button"),
            ) {
                Text(stringResource(R.string.action_cancel), color = NeuTextSecondary)
            }
        },
        confirmButton = {
            Button(
                enabled = !isProcessing,
                onClick = {
                    val chars = passphrase.toCharArray()
                    if (!EncryptedSessionBackupManager.isPassphraseValid(chars)) {
                        chars.fill('\u0000')
                        errorRes = R.string.encrypted_backup_error_short
                        return@Button
                    }
                    if (isExport && passphrase != confirmPassphrase) {
                        chars.fill('\u0000')
                        errorRes = R.string.encrypted_backup_error_mismatch
                        return@Button
                    }
                    passphrase = ""
                    confirmPassphrase = ""
                    onConfirm(chars)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("encrypted_backup_confirm_button"),
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        color = NeuOnAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(stringResource(R.string.encrypted_backup_continue))
                }
            }
        },
    )
}

@Composable
fun PromptTemplatesDialog(
    templates: List<PromptTemplateEntity>,
    onCopyTemplate: (PromptTemplateEntity) -> Unit,
    onAddTemplate: () -> Unit,
    onEditTemplate: (PromptTemplateEntity) -> Unit,
    onDeleteTemplate: (PromptTemplateEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NeuSurface,
        titleContentColor = NeuTextPrimary,
        textContentColor = NeuTextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.templates_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("templates_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = NeuTextSecondary,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.templates_sheet_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuTextMuted,
                )

                if (templates.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuSunkenSurface(cornerRadius = 14.dp)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.templates_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = NeuTextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.templates_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeuTextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(templates, key = { it.id }) { tpl ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .neuSunkenSurface(cornerRadius = 14.dp)
                                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 6.dp)
                                    .testTag("template_item_${tpl.id}"),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = tpl.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NeuTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = tpl.content,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NeuTextSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(top = 4.dp, end = 8.dp),
                                    color = NeuOutline.copy(alpha = 0.5f),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = { onCopyTemplate(tpl) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("template_copy_${tpl.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = null,
                                            tint = NeuAccent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.templates_copy_action),
                                            color = NeuAccent,
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onEditTemplate(tpl) },
                                            modifier = Modifier.testTag("template_edit_${tpl.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = stringResource(R.string.action_edit),
                                                tint = NeuTextSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteTemplate(tpl) },
                                            modifier = Modifier.testTag("template_delete_${tpl.id}"),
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
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAddTemplate,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("templates_add_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.templates_add_button))
            }
        },
    )
}

@Composable
fun PromptTemplateEditDialog(
    existing: PromptTemplateEntity?,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String) -> Unit,
) {
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var content by remember(existing) { mutableStateOf(existing?.content.orEmpty()) }
    var titleError by remember { mutableStateOf<Int?>(null) }
    var contentError by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = NeuSurface,
        titleContentColor = NeuTextPrimary,
        textContentColor = NeuTextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(
                    if (existing == null) {
                        R.string.templates_dialog_add_title
                    } else {
                        R.string.templates_dialog_edit_title
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(80)
                        titleError = null
                    },
                    label = { Text(stringResource(R.string.templates_title_label)) },
                    singleLine = true,
                    isError = titleError != null,
                    supportingText = titleError?.let { res -> { Text(stringResource(res)) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = neuTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_title_input"),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        content = it
                        contentError = null
                    },
                    label = { Text(stringResource(R.string.templates_content_label)) },
                    minLines = 3,
                    maxLines = 6,
                    isError = contentError != null,
                    supportingText = contentError?.let { res -> { Text(stringResource(res)) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = neuTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_content_input"),
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("template_cancel_button"),
            ) {
                Text(stringResource(R.string.action_cancel), color = NeuTextSecondary)
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    if (isSubmitting) return@Button
                    val t = title.trim()
                    val c = content.trim()
                    var valid = true
                    if (t.isEmpty()) {
                        titleError = R.string.templates_error_title_empty
                        valid = false
                    }
                    if (c.isEmpty()) {
                        contentError = R.string.templates_error_content_empty
                        valid = false
                    }
                    if (valid) onSave(t, c)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeuAccent,
                    contentColor = NeuOnAccent,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("template_save_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = NeuOnAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(stringResource(R.string.action_save))
                }
            }
        },
    )
}
