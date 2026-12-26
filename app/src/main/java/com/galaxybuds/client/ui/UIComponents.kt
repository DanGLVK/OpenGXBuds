package com.galaxybuds.client.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import com.galaxybuds.client.R
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.TouchOption

@Composable
fun TouchOption.toLocalizedName(isLeft: Boolean = true, model: Models = Models.NULL): String {
    return when (this) {
        TouchOption.VoiceAssistant -> stringResource(R.string.digital_assistant)
        TouchOption.NoiseControl -> stringResource(R.string.toggle_noise_controls)
        TouchOption.Volume -> if (isLeft) stringResource(R.string.decrease_volume) else stringResource(R.string.increase_volume)
        TouchOption.SpotifySpotOn -> stringResource(R.string.spotify)
        TouchOption.OtherL, TouchOption.OtherR -> {
            if (model == Models.BudsFe || model == Models.Buds2 || model == Models.Buds2Pro)
                stringResource(R.string.spotify)
            else
                stringResource(R.string.interpreter)
        }
        TouchOption.Anc -> stringResource(R.string.noise_anc)
        TouchOption.AmbientSound -> stringResource(R.string.noise_ambient)
        TouchOption.QuickAmbientSound -> stringResource(R.string.noise_ambient)
    }
}

private const val STATE_TRANSITION_MS = 300

/**
 * Tracks whether an enclosing [SettingsGroup] is already applying disabled
 * alpha so child [SettingRow]s do not double-dim down to ~0.14 opacity.
 */
private val LocalSettingsGroupEnabled = compositionLocalOf { true }

/**
 * A standard Material 3 group container with tonal elevation and rounded corners.
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.38f,
        animationSpec = tween(durationMillis = STATE_TRANSITION_MS),
        label = "SettingsGroupAlpha",
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        CompositionLocalProvider(LocalSettingsGroupEnabled provides enabled) {
            Column(
                modifier = Modifier.graphicsLayer { alpha = contentAlpha },
                content = content
            )
        }
    }
}

@Composable
fun SettingRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    hasSwitch: Boolean = false,
    checked: Boolean = false,
    enabled: Boolean = true,
    showVerticalDivider: Boolean = false,
    onCheckedChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val groupEnabled = LocalSettingsGroupEnabled.current
    // Avoid compounding alpha when the enclosing SettingsGroup is already dimmed.
    val rowAlphaTarget = if (enabled || !groupEnabled) 1f else 0.38f
    val contentAlpha by animateFloatAsState(
        targetValue = rowAlphaTarget,
        animationSpec = tween(durationMillis = STATE_TRANSITION_MS),
        label = "SettingRowAlpha",
    )
    val effectiveOnClick: (() -> Unit)? = when {
        onClick != null -> onClick
        hasSwitch && !showVerticalDivider -> { { onCheckedChange(!checked) } }
        else -> null
    }
    ListItem(
        headlineContent = {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.graphicsLayer { alpha = contentAlpha },
            )
        },
        supportingContent = subtitle?.let { {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { alpha = contentAlpha },
            )
        } },
        leadingContent = icon?.let { {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { alpha = contentAlpha },
            )
        } },
        trailingContent = if (hasSwitch) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showVerticalDivider) {
                        VerticalDivider(
                            modifier = Modifier
                                .height(32.dp)
                                .padding(horizontal = 12.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    }
                    Switch(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                        enabled = enabled,
                        thumbContent = if (checked) {
                            {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(androidx.compose.material3.SwitchDefaults.IconSize)
                                )
                            }
                        } else null
                    )
                }
            }
        } else null,
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent
        ),
        modifier = if (effectiveOnClick != null) {
            modifier.clickable(enabled = enabled) { effectiveOnClick() }
        } else {
            modifier
        }
    )
}

@Composable
fun SelectionRow(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                enabled = enabled
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            enabled = enabled
        )
        Text(
            text = label,
            modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

/**
 * Scaffold content insets for a full-screen, scrolling body.
 *
 * The window draws edge to edge and the navigation bar is transparent, so the
 * body must keep painting behind it. Scaffold's default [WindowInsets.systemBars]
 * padding stops the viewport at the bar's top edge instead, which left a dead
 * strip under the gesture handle and cut the last card off on a hard line right
 * where the bar starts. Only the bottom inset is dropped here; the body adds it
 * back at the end of its content with [NavigationBarSpacer], so rows travel under
 * the handle while the last one can still be scrolled fully into view.
 */
val BodyWindowInsets: WindowInsets
    @Composable
    get() = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

/** Trailing space for a scrolling body, covering the transparent navigation bar. */
@Composable
fun NavigationBarSpacer() {
    Spacer(Modifier.height(navigationBarInset()))
}

/** Height of the transparent navigation bar: what a scrolling body must leave clear at its end. */
@Composable
fun navigationBarInset(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
fun BottomActionBar(
    onRename: () -> Unit,
    onDisconnect: () -> Unit,
    onUnpair: () -> Unit,
    connected: Boolean = true
) {
    Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // The bar's background runs to the bottom of the window, so the
                // row itself has to clear the transparent navigation bar; the
                // inset is padding inside the Surface, not around it.
                .navigationBarsPadding()
                .padding(vertical = 12.dp)
        ) {
            // Equal-weight slots keep the three actions in fixed positions even
            // though the middle label changes from "Disconnect" to "Start".
            BottomActionItem(
                icon = Icons.Default.Edit,
                label = stringResource(R.string.rename),
                onClick = onRename,
                enabled = connected,
                modifier = Modifier.weight(1f),
            )
            Crossfade(
                targetState = connected,
                animationSpec = tween(durationMillis = STATE_TRANSITION_MS),
                label = "BottomActionConnect",
                modifier = Modifier.weight(1f),
            ) { isConnected ->
                BottomActionItem(
                    icon = if (isConnected) Icons.Default.BluetoothDisabled else Icons.Default.Bluetooth,
                    label = if (isConnected) stringResource(R.string.disconnect) else stringResource(R.string.start),
                    onClick = onDisconnect,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BottomActionItem(
                icon = Icons.Default.Warning,
                label = stringResource(R.string.unpair),
                onClick = onUnpair,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun BottomActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val itemAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.38f,
        animationSpec = tween(durationMillis = STATE_TRANSITION_MS),
        label = "BottomActionItemAlpha",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .graphicsLayer { alpha = itemAlpha }
            .clickable(enabled = enabled) { onClick() }
            .padding(8.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Shrinks [text] until it fits its bounds, down to [minFontSize].
 *
 * The measured style is keyed on every input, so a changed [text] or [style]
 * restarts the search instead of inheriting the previous font size.
 */
@Composable
fun AutoSizeText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    minFontSize: TextUnit = 10.sp
) {
    var scaledTextStyle by remember(text, style, maxLines, minFontSize) { mutableStateOf(style) }
    var readyToDraw by remember(text, style, maxLines, minFontSize) { mutableStateOf(false) }

    Text(
        text = text,
        modifier = modifier.drawWithContent {
            if (readyToDraw) drawContent()
        },
        style = scaledTextStyle,
        maxLines = maxLines,
        softWrap = false,
        onTextLayout = { textLayoutResult ->
            if (textLayoutResult.hasVisualOverflow && scaledTextStyle.fontSize > minFontSize) {
                scaledTextStyle = scaledTextStyle.copy(fontSize = scaledTextStyle.fontSize * 0.9)
            } else {
                readyToDraw = true
            }
        }
    )
}

/**
 * Opaque fallback tint for [EarbudArt].
 *
 * `Color(0)` is fully transparent, which renders the fallback circle invisible
 * and leaves blank space where the earbuds should be.
 */
val EarbudArtFallbackColor: Int = 0xFF1C1B1F.toInt()

@Composable
fun EarbudArt(
    leftImage: String?,
    rightImage: String?,
    colorInt: Int,
    size: androidx.compose.ui.unit.Dp = 160.dp,
    modifier: Modifier = Modifier,
    leftDescription: String = stringResource(R.string.left),
    rightDescription: String = stringResource(R.string.right),
) {
    val context = LocalContext.current

    val leftResId = remember(context, leftImage) {
        if (leftImage == null) 0
        else context.resources.getIdentifier(leftImage.lowercase(), "drawable", context.packageName)
    }
    val rightResId = remember(context, rightImage) {
        if (rightImage == null) 0
        else context.resources.getIdentifier(rightImage.lowercase(), "drawable", context.packageName)
    }

    val fallbackColor = remember(colorInt) { Color(colorInt) }

    Row(
        modifier = modifier.size(size),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Bud
        if (leftResId != 0) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = leftResId),
                    contentDescription = leftDescription,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Right Bud
        if (rightResId != 0) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = rightResId),
                    contentDescription = rightDescription,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Fallback dot if nothing provided
        if (leftResId == 0 && rightResId == 0) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dotRadius = this.size.minDimension * 0.42f
                drawCircle(
                    fallbackColor,
                    radius = dotRadius,
                    center = Offset(this.size.width * 0.5f, this.size.height * 0.5f),
                )
            }
        }
    }
}
