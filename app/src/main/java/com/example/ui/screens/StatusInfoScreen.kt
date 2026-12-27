package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.DeviceAuthStatus
import com.example.ui.MainUiState
import com.example.ui.components.MultiProfileWarningCard
import com.example.ui.components.NeuPressable
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.theme.MonoCaptionStyle
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuOutline
import com.example.ui.theme.NeuSuccess
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.ui.theme.NeuWarning
import com.example.webview.WebViewSessionManager

@Composable
fun StatusInfoScreen(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onToggleAppLock: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onToggleWebDarkMode: (Boolean) -> Unit,
    onToggleThirdPartyCookies: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = uiState.poolSnapshot
    val activeCount = snapshot.activeAccountIds.size
    val security = uiState.securityState
    val runtime = uiState.runtimeState

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase)
            .testTag("status_screen_list"),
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
                    text = stringResource(R.string.status_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = NeuTextPrimary,
                )
                Text(
                    text = stringResource(R.string.status_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextSecondary,
                )
            }
        }

        if (uiState.isReady && !snapshot.isMultiProfileSupported) {
            item(key = "warning") {
                MultiProfileWarningCard()
            }
        }

        item(key = "metrics") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StatusMetricRow(
                    label = stringResource(R.string.status_multiprofile_label),
                    value = stringResource(
                        if (snapshot.isMultiProfileSupported) R.string.status_supported else R.string.status_unsupported,
                    ),
                    valueColor = if (snapshot.isMultiProfileSupported) NeuSuccess else NeuDanger,
                    icon = if (snapshot.isMultiProfileSupported) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                )

                StatusMetricRow(
                    label = stringResource(R.string.status_engine_label),
                    value = snapshot.webViewVersion ?: stringResource(R.string.status_engine_unknown),
                    valueColor = NeuTextPrimary,
                    icon = Icons.Outlined.Info,
                    useMono = true,
                )

                StatusMetricRow(
                    label = stringResource(R.string.status_active_tabs_label),
                    value = stringResource(R.string.status_active_tabs_value, activeCount),
                    valueColor = NeuAccent,
                    icon = Icons.Outlined.Memory,
                )

                // Visual 4-slot memory meter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(WebViewSessionManager.MAX_ACTIVE_WEBVIEWS) { index ->
                        val filled = index < activeCount
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (filled) NeuAccent else NeuBase)
                                .border(
                                    width = 1.dp,
                                    color = if (filled) NeuAccent else NeuOutline,
                                    shape = RoundedCornerShape(4.dp),
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MiniCounterCard(
                        label = stringResource(R.string.status_total_apps_label),
                        count = uiState.apps.size,
                        modifier = Modifier.weight(1f),
                    )
                    MiniCounterCard(
                        label = stringResource(R.string.status_total_accounts_label),
                        count = uiState.sessionItems.size,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "rules") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.status_rules_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NeuTextPrimary,
                )
                SecurityRuleRow(
                    icon = Icons.Outlined.Shield,
                    title = stringResource(R.string.status_rule_1_title),
                    body = stringResource(R.string.status_rule_1_body),
                )
                SecurityRuleRow(
                    icon = Icons.Outlined.Lock,
                    title = stringResource(R.string.status_rule_2_title),
                    body = stringResource(R.string.status_rule_2_body),
                )
                SecurityRuleRow(
                    icon = Icons.Rounded.CheckCircle,
                    title = stringResource(R.string.status_rule_3_title),
                    body = stringResource(R.string.status_rule_3_body),
                )
            }
        }

        item(key = "app_lock") {
            val authAvailable = security.authStatus == DeviceAuthStatus.AVAILABLE
            val statusTextRes = when (security.authStatus) {
                DeviceAuthStatus.AVAILABLE -> R.string.lock_status_available
                DeviceAuthStatus.NOT_ENROLLED -> R.string.lock_status_not_enrolled
                DeviceAuthStatus.UNAVAILABLE -> R.string.lock_status_unavailable
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.lock_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NeuTextPrimary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.lock_toggle_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = NeuTextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.lock_toggle_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeuTextSecondary,
                        )
                    }
                    Switch(
                        checked = security.appLockEnabled,
                        onCheckedChange = onToggleAppLock,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NeuOnAccent,
                            checkedTrackColor = NeuAccent,
                            uncheckedThumbColor = NeuTextSecondary,
                            uncheckedTrackColor = NeuSurfaceSunken,
                            uncheckedBorderColor = NeuOutline,
                        ),
                        modifier = Modifier.testTag("app_lock_switch"),
                    )
                }

                Text(
                    text = stringResource(statusTextRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (authAvailable) NeuSuccess else NeuWarning,
                )

                if (security.appLockEnabled && authAvailable) {
                    NeuPressable(
                        onClick = onLockNow,
                        cornerRadius = 12.dp,
                        fillColor = NeuAccentContainer,
                        borderColor = NeuAccent.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("lock_now_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = NeuAccent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.lock_now_action),
                                style = MaterialTheme.typography.labelLarge,
                                color = NeuAccent,
                            )
                        }
                    }
                }
            }
        }

        item(key = "keep_alive_service") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.fgs_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NeuTextPrimary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.fgs_toggle_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = NeuTextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.fgs_toggle_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeuTextSecondary,
                        )
                    }
                    Switch(
                        checked = runtime.keepAliveEnabled,
                        onCheckedChange = onToggleKeepAlive,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = NeuOnAccent,
                            checkedTrackColor = NeuAccent,
                            uncheckedThumbColor = NeuTextSecondary,
                            uncheckedTrackColor = NeuSurfaceSunken,
                            uncheckedBorderColor = NeuOutline,
                        ),
                        modifier = Modifier.testTag("keep_alive_switch"),
                    )
                }

                Text(
                    text = if (runtime.isServiceRunning) {
                        stringResource(R.string.fgs_status_running, activeCount)
                    } else {
                        stringResource(R.string.fgs_status_stopped)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (runtime.isServiceRunning) NeuSuccess else NeuTextMuted,
                )
            }
        }

        item(key = "privacy_webview") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = NeuAccent,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.privacy_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NeuTextPrimary,
                    )
                }

                PrivacyToggleRow(
                    title = stringResource(R.string.flag_secure_title),
                    subtitle = stringResource(R.string.flag_secure_subtitle),
                    checked = security.flagSecureEnabled,
                    onCheckedChange = onToggleFlagSecure,
                    testTag = "flag_secure_switch",
                )

                PrivacyToggleRow(
                    title = stringResource(R.string.web_dark_mode_title),
                    subtitle = stringResource(R.string.web_dark_mode_subtitle),
                    checked = security.webDarkModeEnabled,
                    onCheckedChange = onToggleWebDarkMode,
                    testTag = "web_dark_mode_switch",
                )

                PrivacyToggleRow(
                    title = stringResource(R.string.third_party_cookies_title),
                    subtitle = stringResource(R.string.third_party_cookies_subtitle),
                    checked = security.thirdPartyCookiesEnabled,
                    onCheckedChange = onToggleThirdPartyCookies,
                    testTag = "third_party_cookies_switch",
                )
            }
        }

        item(key = "stage") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuSunkenSurface(cornerRadius = 18.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.status_roadmap_tahap4_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NeuAccent,
                )
                Text(
                    text = stringResource(R.string.status_roadmap_tahap4_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextSecondary,
                )
            }
        }
    }
}

@Composable
private fun StatusMetricRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    icon: ImageVector,
    useMono: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = valueColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextSecondary,
            )
        }
        Text(
            text = value,
            style = if (useMono) MonoCaptionStyle else MaterialTheme.typography.labelLarge,
            color = valueColor,
        )
    }
}

@Composable
private fun MiniCounterCard(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .neuSunkenSurface(cornerRadius = 14.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineMedium,
            color = NeuTextPrimary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = NeuTextMuted,
        )
    }
}

@Composable
private fun SecurityRuleRow(
    icon: ImageVector,
    title: String,
    body: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .neuSunkenSurface(cornerRadius = 14.dp)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NeuAccent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = NeuTextPrimary,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextSecondary,
            )
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = NeuTextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = NeuTextSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NeuOnAccent,
                checkedTrackColor = NeuAccent,
                uncheckedThumbColor = NeuTextSecondary,
                uncheckedTrackColor = NeuSurfaceSunken,
                uncheckedBorderColor = NeuOutline,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
