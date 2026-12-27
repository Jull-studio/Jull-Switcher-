package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.DockTab
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuHighlight
import com.example.ui.theme.NeuShadow
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.ui.theme.NeuWarning
import com.example.ui.theme.NeuWarningContainer

/**
 * Checks Android's system reduced-motion setting (animator duration scale == 0).
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}

/**
 * Lightweight neumorphic raised surface tailored for scrolling lists (no heavy blur shadows).
 */
fun Modifier.neuRaisedSurface(
    cornerRadius: Dp = 18.dp,
    fillColor: Color = NeuSurface,
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(fillColor)
    .drawBehind {
        val radiusPx = cornerRadius.toPx()
        // Subtle dual-edge bevel mimicking soft directional light without GPU blur overhead.
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(NeuHighlight.copy(alpha = 0.65f), NeuShadow.copy(alpha = 0.85f)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = 1.2.dp.toPx()),
        )
    }

/**
 * Recessed neumorphic surface for inputs, badges, and status wells.
 */
fun Modifier.neuSunkenSurface(
    cornerRadius: Dp = 14.dp,
    fillColor: Color = NeuSurfaceSunken,
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(fillColor)
    .border(
        width = 1.dp,
        color = NeuShadow.copy(alpha = 0.9f),
        shape = RoundedCornerShape(cornerRadius),
    )

/**
 * Safe account hex parser returning [NeuAccent] if input is malformed.
 */
fun parseAccountColor(hex: String?): Color {
    if (hex.isNullOrBlank()) return NeuAccent
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(NeuAccent)
}

/**
 * Neumorphic pressable pill/button with 150ms tactile scale feedback that honors reduced motion.
 */
@Composable
fun NeuPressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    fillColor: Color = NeuSurfaceElevated,
    borderColor: Color = NeuHighlight.copy(alpha = 0.55f),
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion && enabled) 0.96f else 1f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "neu_press_scale",
    )

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(cornerRadius))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = NeuAccent.copy(alpha = 0.25f)),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = if (enabled) fillColor else NeuSurfaceSunken,
        border = BorderStroke(1.dp, if (enabled) borderColor else NeuShadow),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Floating bottom dockbar (max 5 items; Tahap 1 renders 3 functional items).
 * Uses soft outer elevation safely outside scrolling containers.
 */
@Composable
fun FloatingDockBar(
    selectedTab: DockTab,
    onTabSelected: (DockTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val items = remember {
        listOf(
            DockNavItem(
                tab = DockTab.SESSIONS,
                labelRes = R.string.nav_sessions,
                selectedIcon = Icons.Rounded.Tab,
                unselectedIcon = Icons.Outlined.Tab,
                testTag = "dock_tab_sessions",
            ),
            DockNavItem(
                tab = DockTab.MUSE_USAGE,
                labelRes = R.string.nav_muse,
                selectedIcon = Icons.Rounded.Analytics,
                unselectedIcon = Icons.Outlined.Analytics,
                testTag = "dock_tab_muse",
            ),
            DockNavItem(
                tab = DockTab.ACCOUNTS,
                labelRes = R.string.nav_accounts,
                selectedIcon = Icons.Rounded.Apps,
                unselectedIcon = Icons.Outlined.Apps,
                testTag = "dock_tab_accounts",
            ),
            DockNavItem(
                tab = DockTab.STATUS,
                labelRes = R.string.nav_info,
                selectedIcon = Icons.Rounded.Shield,
                unselectedIcon = Icons.Outlined.Shield,
                testTag = "dock_tab_status",
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = NeuShadow,
                    spotColor = NeuShadow,
                )
                .clip(RoundedCornerShape(28.dp))
                .background(NeuSurfaceElevated)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(NeuHighlight.copy(alpha = 0.8f), NeuShadow.copy(alpha = 0.7f)),
                    ),
                    shape = RoundedCornerShape(28.dp),
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val isSelected = selectedTab == item.tab
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()

                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) NeuAccentContainer else Color.Transparent,
                    animationSpec = tween(if (reduceMotion) 0 else 150),
                    label = "dock_bg",
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) NeuAccent else NeuTextSecondary,
                    animationSpec = tween(if (reduceMotion) 0 else 150),
                    label = "dock_fg",
                )
                val scale by animateFloatAsState(
                    targetValue = if (pressed && !reduceMotion) 0.94f else 1f,
                    animationSpec = tween(if (reduceMotion) 0 else 150),
                    label = "dock_scale",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(22.dp))
                        .background(bgColor)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = NeuAccent.copy(alpha = 0.25f)),
                            role = Role.Tab,
                            onClick = { onTabSelected(item.tab) },
                        )
                        .semantics { selected = isSelected }
                        .testTag(item.testTag)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = stringResource(item.labelRes),
                        tint = fgColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(item.labelRes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 18.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) NeuAccent else Color.Transparent),
                    )
                }
            }
        }
    }
}

private data class DockNavItem(
    val tab: DockTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

/**
 * High-contrast warning shown whenever WebViewFeature.MULTI_PROFILE is unavailable.
 */
@Composable
fun MultiProfileWarningCard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .neuRaisedSurface(cornerRadius = 20.dp, fillColor = NeuWarningContainer)
            .border(
                width = 1.dp,
                color = NeuWarning.copy(alpha = 0.55f),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(20.dp)
            .testTag("multi_profile_warning_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NeuBase),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = NeuWarning,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.warning_multi_profile_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = NeuWarning,
                )
                Text(
                    text = stringResource(R.string.warning_multi_profile_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuTextPrimary,
                )
            }
        }
        Text(
            text = stringResource(R.string.warning_multi_profile_body),
            style = MaterialTheme.typography.bodyMedium,
            color = NeuTextPrimary,
        )
    }
}
