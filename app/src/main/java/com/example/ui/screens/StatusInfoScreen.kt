package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.security.DeviceAuthStatus
import com.example.ui.MainUiState
import com.example.ui.components.MultiProfileWarningCard
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.components.rememberReduceMotion
import com.example.ui.theme.MonoCaptionStyle
import com.example.ui.theme.NeuAccent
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
    onSetMaxActiveSessions: (Int) -> Unit = {},
    onToggleFlagSecure: (Boolean) -> Unit,
    onToggleWebDarkMode: (Boolean) -> Unit,
    onToggleThirdPartyCookies: (Boolean) -> Unit,
    onTestResetNotification: () -> Unit,
    onOpenPromptTemplates: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()

    BackHandler(enabled = showAbout) {
        showAbout = false
    }

    Crossfade(
        targetState = showAbout,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 180),
        label = "settings_about_transition",
        modifier = modifier.fillMaxSize(),
    ) { isAboutVisible ->
        if (isAboutVisible) {
            AboutInfoContent(
                uiState = uiState,
                bottomDockPadding = bottomDockPadding,
                onBack = { showAbout = false },
            )
        } else {
            SettingsMainContent(
                uiState = uiState,
                bottomDockPadding = bottomDockPadding,
                onToggleAppLock = onToggleAppLock,
                onLockNow = onLockNow,
                onToggleKeepAlive = onToggleKeepAlive,
                onSetMaxActiveSessions = onSetMaxActiveSessions,
                onToggleFlagSecure = onToggleFlagSecure,
                onToggleWebDarkMode = onToggleWebDarkMode,
                onToggleThirdPartyCookies = onToggleThirdPartyCookies,
                onTestResetNotification = onTestResetNotification,
                onOpenPromptTemplates = onOpenPromptTemplates,
                onOpenAbout = { showAbout = true },
            )
        }
    }
}

@Composable
private fun SettingsMainContent(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onToggleAppLock: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onSetMaxActiveSessions: (Int) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onToggleWebDarkMode: (Boolean) -> Unit,
    onToggleThirdPartyCookies: (Boolean) -> Unit,
    onTestResetNotification: () -> Unit,
    onOpenPromptTemplates: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val snapshot = uiState.poolSnapshot
    val activeCount = snapshot.activeAccountIds.size
    val security = uiState.securityState
    val runtime = uiState.runtimeState
    val authAvailable = security.authStatus == DeviceAuthStatus.AVAILABLE
    val authHintRes = when (security.authStatus) {
        DeviceAuthStatus.AVAILABLE -> null
        DeviceAuthStatus.NOT_ENROLLED -> R.string.lock_status_not_enrolled
        DeviceAuthStatus.UNAVAILABLE -> R.string.lock_status_unavailable
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuBase)
            .testTag("status_screen_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomDockPadding + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = NeuTextPrimary,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
            )
        }

        if (uiState.isReady && !snapshot.isMultiProfileSupported) {
            item(key = "warning") {
                MultiProfileWarningCard()
            }
        }

        item(key = "group_security") {
            SettingsGroupCard(title = stringResource(R.string.settings_group_security)) {
                SettingsToggleRow(
                    title = stringResource(R.string.settings_app_lock_title),
                    subtitle = stringResource(authHintRes ?: R.string.settings_app_lock_desc),
                    subtitleColor = if (authAvailable) NeuTextSecondary else NeuWarning,
                    checked = security.appLockEnabled,
                    onCheckedChange = onToggleAppLock,
                    testTag = "app_lock_switch",
                )

                if (security.appLockEnabled && authAvailable) {
                    SettingsRowDivider()
                    SettingsActionRow(
                        title = stringResource(R.string.lock_now_action),
                        subtitle = null,
                        icon = Icons.Rounded.Lock,
                        iconTint = NeuAccent,
                        titleColor = NeuAccent,
                        showChevron = false,
                        onClick = onLockNow,
                        testTag = "lock_now_button",
                    )
                }

                SettingsRowDivider()
                SettingsToggleRow(
                    title = stringResource(R.string.settings_flag_secure_title),
                    subtitle = stringResource(R.string.settings_flag_secure_desc),
                    checked = security.flagSecureEnabled,
                    onCheckedChange = onToggleFlagSecure,
                    testTag = "flag_secure_switch",
                )
            }
        }

        item(key = "group_sessions") {
            var sliderDraft by remember(runtime.maxActiveSessions) {
                mutableFloatStateOf(runtime.maxActiveSessions.toFloat())
            }
            val displayLimit = sliderDraft.roundToInt().coerceIn(
                WebViewSessionManager.MIN_ACTIVE_WEBVIEWS,
                WebViewSessionManager.MAX_ALLOWED_WEBVIEWS,
            )

            SettingsGroupCard(title = stringResource(R.string.settings_group_sessions)) {
                SettingsToggleRow(
                    title = stringResource(R.string.settings_keep_alive_title),
                    subtitle = if (runtime.isServiceRunning) {
                        stringResource(R.string.settings_keep_alive_desc_running, activeCount)
                    } else {
                        stringResource(R.string.settings_keep_alive_desc, runtime.maxActiveSessions)
                    },
                    subtitleColor = if (runtime.isServiceRunning) NeuSuccess else NeuTextSecondary,
                    checked = runtime.keepAliveEnabled,
                    onCheckedChange = onToggleKeepAlive,
                    testTag = "keep_alive_switch",
                )

                SettingsRowDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_session_limit_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = NeuTextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.settings_session_limit_value, displayLimit),
                            style = MonoCaptionStyle,
                            color = if (displayLimit > 6) NeuWarning else NeuAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    (if (displayLimit > 6) NeuWarning else NeuAccent).copy(alpha = 0.14f),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("session_limit_value"),
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_session_limit_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                    )
                    Slider(
                        value = sliderDraft,
                        onValueChange = { sliderDraft = it },
                        onValueChangeFinished = {
                            onSetMaxActiveSessions(displayLimit)
                        },
                        valueRange = WebViewSessionManager.MIN_ACTIVE_WEBVIEWS.toFloat()..
                            WebViewSessionManager.MAX_ALLOWED_WEBVIEWS.toFloat(),
                        steps = WebViewSessionManager.MAX_ALLOWED_WEBVIEWS -
                            WebViewSessionManager.MIN_ACTIVE_WEBVIEWS - 1,
                        colors = SliderDefaults.colors(
                            thumbColor = if (displayLimit > 6) NeuWarning else NeuAccent,
                            activeTrackColor = if (displayLimit > 6) NeuWarning else NeuAccent,
                            inactiveTrackColor = NeuSurfaceSunken,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("session_limit_slider"),
                    )
                    if (displayLimit > 6) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(NeuWarning.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("session_limit_ram_warning"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = NeuWarning,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_session_limit_ram_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = NeuWarning,
                            )
                        }
                    } else if (displayLimit == 1) {
                        Text(
                            text = stringResource(R.string.settings_session_limit_dual_disabled_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = NeuTextSecondary,
                            modifier = Modifier.testTag("session_limit_dual_note"),
                        )
                    }
                }
            }
        }

        item(key = "group_web") {
            SettingsGroupCard(title = stringResource(R.string.settings_group_web)) {
                SettingsToggleRow(
                    title = stringResource(R.string.settings_web_dark_mode_title),
                    subtitle = stringResource(R.string.settings_web_dark_mode_desc),
                    checked = security.webDarkModeEnabled,
                    onCheckedChange = onToggleWebDarkMode,
                    testTag = "web_dark_mode_switch",
                )
                SettingsRowDivider()
                SettingsToggleRow(
                    title = stringResource(R.string.settings_third_party_cookies_title),
                    subtitle = stringResource(R.string.settings_third_party_cookies_desc),
                    checked = security.thirdPartyCookiesEnabled,
                    onCheckedChange = onToggleThirdPartyCookies,
                    testTag = "third_party_cookies_switch",
                )
            }
        }

        item(key = "group_other") {
            SettingsGroupCard(title = stringResource(R.string.settings_group_other)) {
                SettingsActionRow(
                    title = stringResource(R.string.templates_menu_title),
                    subtitle = stringResource(R.string.templates_settings_desc),
                    icon = Icons.Outlined.Description,
                    showChevron = true,
                    onClick = onOpenPromptTemplates,
                    testTag = "settings_prompt_templates_row",
                )
                SettingsRowDivider()
                SettingsActionRow(
                    title = stringResource(R.string.settings_test_notif_title),
                    subtitle = stringResource(R.string.settings_test_notif_desc),
                    icon = Icons.Outlined.NotificationsActive,
                    onClick = onTestResetNotification,
                    testTag = "muse_test_notif_button",
                )
                SettingsRowDivider()
                SettingsActionRow(
                    title = stringResource(R.string.settings_about_title),
                    subtitle = stringResource(R.string.settings_about_desc),
                    icon = Icons.Outlined.Info,
                    showChevron = true,
                    onClick = onOpenAbout,
                    testTag = "settings_about_row",
                )
            }
        }
    }
}

@Composable
private fun AboutInfoContent(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onBack: () -> Unit,
) {
    val snapshot = uiState.poolSnapshot
    val activeCount = snapshot.activeAccountIds.size

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuBase)
            .testTag("about_screen_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomDockPadding + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "about_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("about_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = NeuTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.settings_about_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = NeuTextPrimary,
                )
            }
        }

        item(key = "about_app_version") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 18.dp)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        color = NeuTextPrimary,
                    )
                    Text(
                        text = stringResource(
                            R.string.about_version_format,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE,
                        ),
                        style = MonoCaptionStyle,
                        color = NeuAccent,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = NeuAccent,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (uiState.isReady && !snapshot.isMultiProfileSupported) {
            item(key = "about_warning") {
                MultiProfileWarningCard()
            }
        }

        item(key = "about_metrics") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .neuRaisedSurface(cornerRadius = 20.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.about_status_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NeuTextPrimary,
                )

                StatusMetricRow(
                    label = stringResource(R.string.status_multiprofile_label),
                    value = stringResource(
                        if (snapshot.isMultiProfileSupported) R.string.status_supported else R.string.status_unsupported,
                    ),
                    valueColor = if (snapshot.isMultiProfileSupported) NeuSuccess else NeuDanger,
                    icon = if (snapshot.isMultiProfileSupported) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                )

                StatusMetricRow(
                    label = stringResource(R.string.about_webview_version_label),
                    value = snapshot.webViewVersion ?: stringResource(R.string.status_engine_unknown),
                    valueColor = NeuTextPrimary,
                    icon = Icons.Outlined.Info,
                    useMono = true,
                )

                val maxSessions = uiState.runtimeState.maxActiveSessions.coerceAtLeast(1)
                StatusMetricRow(
                    label = stringResource(R.string.about_active_sessions_label),
                    value = stringResource(R.string.status_active_tabs_value, activeCount, maxSessions),
                    valueColor = NeuAccent,
                    icon = Icons.Outlined.Memory,
                )

                if (maxSessions <= 8) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        repeat(maxSessions) { index ->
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
                } else {
                    LinearProgressIndicator(
                        progress = { (activeCount.toFloat() / maxSessions.toFloat()).coerceIn(0f, 1f) },
                        color = if (maxSessions > 6) NeuWarning else NeuAccent,
                        trackColor = NeuBase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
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

        item(key = "about_rules") {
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
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = NeuAccent,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .neuRaisedSurface(cornerRadius = 18.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 1.dp,
        color = NeuOutline.copy(alpha = 0.65f),
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    subtitleColor: Color = NeuTextSecondary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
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
                color = subtitleColor,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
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

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    iconTint: Color = NeuAccent,
    titleColor: Color = NeuTextPrimary,
    showChevron: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = titleColor,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NeuTextSecondary,
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = NeuTextMuted,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun StatusMetricRow(
    label: String,
    value: String,
    valueColor: Color,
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
