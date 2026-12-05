package com.syed.slate.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** True when the left-hand layout is chosen: the bars that hold actions are mirrored, so thumbs reach them. */
val LocalLeftHand = staticCompositionLocalOf { false }

/** True when the dark theme is active, so the top bar's theme button can show the one you'd switch to. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Provided once at the nav root: flips the layout from any top bar (null hides the toggle). */
val LocalToggleHand = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Provided once at the nav root: flips dark/light from any top bar (null hides the button). */
val LocalToggleTheme = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Mirrors [content] for left-handed use by laying it out right-to-left. Only for bars and button groups: body text
 * is never wrapped in this, so reading direction and alignment stay as they are.
 */
@Composable
fun HandMirror(content: @Composable () -> Unit) {
    if (LocalLeftHand.current) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content) else content()
}

/**
 * A top app bar that swaps its back button and actions in the left-hand layout (the back arrow flips with it).
 * The hand toggle is always the last action, so the layout can be switched from any screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlateTopBar(
    title: @Composable () -> Unit,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors,
) {
    HandMirror {
        // Icon buttons at 40dp instead of the 48dp touch minimum: with a screen's own actions plus the trio, 48dp each
        // left a long page name a few letters on a phone.
        TopAppBar(
            title = title,
            navigationIcon = { CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) { navigationIcon() } },
            actions = { CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                actions()
                // The web's constant trio: hand, theme, sync — same place on every screen.
                val toggleTheme = LocalToggleTheme.current
                if (toggleTheme != null) IconButton(onClick = toggleTheme) {
                    Icon(
                        if (LocalDarkTheme.current) Icons.Filled.WbSunny else Icons.Filled.DarkMode,
                        if (LocalDarkTheme.current) "Dark theme: switch to light" else "Light theme: switch to dark",
                    )
                }
                val openQueue = LocalOpenSyncQueue.current
                if (openQueue != null) IconButton(onClick = openQueue) {
                    Icon(Icons.Filled.CloudSync, "Sync queue")
                }
                val toggle = LocalToggleHand.current
                if (toggle != null) IconButton(onClick = toggle) {
                    Icon(
                        Icons.Filled.PanTool,
                        if (LocalLeftHand.current) "Left-hand layout: switch to right" else "Right-hand layout: switch to left",
                        tint = if (LocalLeftHand.current) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = .55f),
                    )
                }
            } },
            colors = colors,
        )
    }
}

/** Arrangement helper for rows that should put their action group first when left-handed. */
fun <T> handOrdered(left: Boolean, first: T, second: T): Pair<T, T> = if (left) second to first else first to second

/**
 * A top-bar title: one line when it fits (shrinking a little), otherwise two smaller lines, so a long page name is
 * still readable next to the action buttons on a phone.
 */
@Composable
fun BarTitle(
    text: String, modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge, fontWeight: FontWeight? = null,
) {
    // One line, shrinking to 16sp; if it still does not fit, two lines from 15sp down to 13sp before the ellipsis.
    var size by remember(text) { mutableStateOf(style.fontSize) }
    var lines by remember(text) { mutableStateOf(1) }
    Text(
        text, modifier, style = style.copy(fontSize = size, lineHeight = (size.value * 1.2f).sp), fontWeight = fontWeight,
        maxLines = lines, softWrap = lines > 1, overflow = TextOverflow.Ellipsis,
        onTextLayout = {
            if (!it.hasVisualOverflow) return@Text
            when {
                lines == 1 && size.value > 16f -> size = (size.value - 1f).sp
                lines == 1 -> { lines = 2; size = 15.sp }
                size.value > 13f -> size = (size.value - 1f).sp
            }
        },
    )
}

/**
 * A dialog's two buttons on the thumb's side: right-hand = Cancel · Confirm at the right edge (Material's place);
 * left-hand = mirrored to the left edge, so the confirming tap is nearest the thumb. Use as an AlertDialog's
 * confirmButton with an empty dismissButton.
 */
@Composable
fun HandDialogButtons(dismiss: @Composable () -> Unit, confirm: @Composable () -> Unit) {
    HandMirror {
        androidx.compose.foundation.layout.Row(
            androidx.compose.ui.Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) { dismiss(); confirm() }
    }
}
