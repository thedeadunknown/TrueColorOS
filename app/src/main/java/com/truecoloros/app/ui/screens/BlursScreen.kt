package com.truecoloros.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.model.AccessMode
import com.truecoloros.app.model.ccGlassSupported
import com.truecoloros.app.model.needsAccess
import com.truecoloros.app.ui.theme.LocalIsDarkTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.abs
import kotlin.math.roundToInt

private data class TweakToggle(
    val title: String,
    val noticeTitle: String,
    val summary: String,
    val propsInfo: String,
    val icon: ImageVector,
    val checked: Boolean,
    val enabled: Boolean = true,
    val onToggle: (Boolean) -> Unit,
)

@Composable
fun BlursScreen(
    state: AodUiState,
    viewModel: AodViewModel,
    bottomPadding: Dp,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val surfaceColor = colorScheme.surface
    val contentBackdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
    val barColor = if (state.blurEnabled) Color.Transparent else surfaceColor
    // Set when an action needs access the app does not have; the dialog explains how to grant it.
    var accessBlocked by remember { mutableStateOf(false) }
    // Set right after a blur toggle has been written, so the temporary-value notice shows once per change.
    var tempNotice by remember { mutableStateOf<String?>(null) }
    // Shown when the user presses and holds a toggle row to inspect the props/settings it changes.
    var inspectedTweak by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(state.restartNeedsAccess) {
        if (state.restartNeedsAccess) accessBlocked = true
    }

    val toggles = listOf(
        TweakToggle(
            title = "Control center glass blur and animations",
            noticeTitle = "Control center glass blur",
            summary = if (!state.ccGlassSupported) {
                "Locked: needs ColorOS 17 or newer. This device runs ${state.device.osLine}."
            } else {
                "Enables real-time glass blur and animations behind the control center."
            },
            propsInfo = buildString {
                if (!state.ccGlassSupported) {
                    append("Locked on ${state.device.osLine} (needs ColorOS 17+).\n\n")
                }
                append("Prop:\n• debug.systemui.gaussblur_level = 1\n\nRestores the previous value when turned off.")
            },
            icon = Icons.Rounded.BlurOn,
            checked = state.ccGlassBlur,
            enabled = state.ccGlassSupported,
            onToggle = viewModel::setControlCenterGlassBlur,
        ),
        TweakToggle(
            title = "Live blur in control center",
            noticeTitle = "Live blur in control center",
            summary = "Enables live real-time blur behind the control center shade.",
            propsInfo = "Settings.System:\n• system_material_blur_enable = 1\n• animationBlurrySwitch = 1\n\nProp:\n• debug.systemui.gaussblur_level = 1\n\nRestores each key's previous value (or deletes it if unset) when turned off.",
            icon = Icons.Rounded.WaterDrop,
            checked = state.liveCcBlur,
            onToggle = viewModel::setLiveCcBlur,
        ),
        TweakToggle(
            title = "Contour glow",
            noticeTitle = "Contour glow",
            summary = "Draws a subtle contour glow outline around UI surfaces.",
            propsInfo = "Settings.System:\n• system_material_stroke_enable = 1\n\nRestores the previous value (or deletes it if unset) when turned off.",
            icon = Icons.Rounded.AutoAwesome,
            checked = state.contourGlow,
            onToggle = viewModel::setContourGlow,
        ),
        TweakToggle(
            title = "Live alert blur",
            noticeTitle = "Live alert blur",
            summary = "Renders live alerts and notification surfaces with background blur.",
            propsInfo = "Prop:\n• debug.systemui.anim_level = 1\n\nRestores the previous value when turned off.",
            icon = Icons.Rounded.NotificationsActive,
            checked = state.liveAlertBlur,
            onToggle = viewModel::setLiveAlertBlur,
        ),
        TweakToggle(
            title = "Wallpaper blur",
            noticeTitle = "Wallpaper blur",
            summary = "Might not work on some devices. Enables wallpaper blur in system animations.",
            propsInfo = "Settings.System:\n• animationBlurrySwitch = 1\n\nSets animationBlurrySwitch to 0 when turned off.",
            icon = Icons.Rounded.Wallpaper,
            checked = state.wallpaperBlur,
            onToggle = viewModel::setWallpaperBlur,
        ),
    )

    val appHaptics = rememberAppHaptics()

    Scaffold(
        topBar = {
            BlurredTopBarContainer(contentBackdrop, state.blurEnabled, state.blurIntensity) {
                TopAppBar(
                    color = barColor,
                    title = "Tweaks",
                    scrollBehavior = scrollBehavior,
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(contentBackdrop)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomPadding + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(toggles, key = { it.title }) { tweak ->
                TweakSwitchCard(
                    tweak = tweak,
                    held = inspectedTweak?.first == tweak.title,
                    onHold = { inspectedTweak = tweak.title to tweak.propsInfo },
                    onToggle = { enabled ->
                        appHaptics.tick()
                        if (!enabled && state.needsAccess) {
                            accessBlocked = true
                        } else {
                            tempNotice = tweak.noticeTitle
                        }
                        tweak.onToggle(enabled)
                    },
                )
            }
            item {
                SmallestWidthCard(
                    currentDp = state.smallestWidthDp,
                    enabled = !state.busy,
                    onHold = {
                        inspectedTweak = "Smallest width (DPI)" to
                            "Command:\n• wm density <dpi> (or wm density reset)\n\nChanges Developer Options → Smallest width immediately without rebooting. Resets to default on reboot."
                    },
                    onApply = { targetDp ->
                        appHaptics.confirm()
                        if (state.needsAccess) accessBlocked = true
                        viewModel.setSmallestWidthDp(targetDp)
                    },
                )
            }
            item {
                TextButton(
                    text = when {
                        state.busy -> state.busyText.ifBlank { "Working…" }
                        state.restartPending -> "Restart SystemUI to apply"
                        else -> "Restart SystemUI"
                    },
                    onClick = {
                        appHaptics.confirm()
                        if (state.needsAccess) accessBlocked = true
                        viewModel.restartSystemUi()
                    },
                    enabled = !state.busy,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val heldTweak = inspectedTweak
    GotItDialog(
        show = heldTweak != null,
        title = heldTweak?.first.orEmpty(),
        summary = heldTweak?.second.orEmpty(),
        onDismiss = { inspectedTweak = null },
    )

    val tempChange = tempNotice
    GotItDialog(
        show = tempChange != null,
        title = "$tempChange is temporary",
        summary = "This change lasts until the next reboot. The keys return to their original values once the device restarts, so turn the switch off to restore them now.",
        onDismiss = { tempNotice = null },
    )

    WindowDialog(
        show = accessBlocked,
        title = "Shell access required",
        summary = accessSummary(state),
        onDismissRequest = { accessBlocked = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "Not now",
                onClick = { accessBlocked = false },
                modifier = Modifier.weight(1f),
            )
            TextButton(
                text = "Grant access",
                onClick = {
                    accessBlocked = false
                    viewModel.requestAccess()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GotItDialog(
    show: Boolean,
    title: String,
    summary: String,
    onDismiss: () -> Unit,
) {
    WindowDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "Got it",
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AdbBadge(enabled: Boolean = true) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (enabled) colorScheme.primary.copy(alpha = 0.12f)
                else colorScheme.disabledSecondary,
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = "ADB / Shizuku",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) colorScheme.primary else colorScheme.disabledOnSecondaryVariant,
        )
    }
}

private data class DpiPreset(val label: String, val dp: Int)

private val DpiPresets = listOf(
    DpiPreset("Default", 360),
    DpiPreset("Compact", 420),
    DpiPreset("Dense", 480),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmallestWidthCard(
    currentDp: Int,
    enabled: Boolean,
    onHold: () -> Unit,
    onApply: (Int) -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    var sliderDp by remember(currentDp) { mutableIntStateOf(currentDp.coerceIn(300, 600)) }
    val segBorder = if (isDark) Color(0xFF2B2B2E) else Color(0xFFE0E0E5)
    val segActive = if (isDark) Color(0xFF262629) else Color(0xFFFFFFFF)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onLongPressInfo(onLongPress = onHold),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Smartphone,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = colorScheme.onBackground,
                )
                Spacer(Modifier.width(12.dp))
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Smallest width",
                        style = textStyles.headline1,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onBackground,
                    )
                    AdbBadge()
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$sliderDp dp",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.primary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Adjusts display DPI (resets to default on reboot). Drag or pick a preset.",
                style = textStyles.body2,
                color = colorScheme.onSurfaceVariantSummary,
            )
            Slider(
                value = sliderDp.toFloat(),
                onValueChange = { sliderDp = it.roundToInt() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                enabled = enabled,
                valueRange = 300f..600f,
                onValueChangeFinished = {
                    if (sliderDp != currentDp) onApply(sliderDp)
                },
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, segBorder, RoundedCornerShape(12.dp)),
            ) {
                DpiPresets.forEach { preset ->
                    val active = abs(sliderDp - preset.dp) <= 2
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(if (active) segActive else Color.Transparent)
                            .clickable(enabled = enabled) {
                                sliderDp = preset.dp
                                onApply(preset.dp)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${preset.label} · ${preset.dp}",
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                            color = if (active) colorScheme.primary else colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TweakSwitchCard(
    tweak: TweakToggle,
    held: Boolean,
    onHold: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onLongPressInfo(onLongPress = onHold),
    ) {
        BasicComponent(
            startAction = {
                Icon(
                    imageVector = tweak.icon,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                    tint = if (tweak.enabled) colorScheme.onBackground else colorScheme.disabledOnSecondaryVariant,
                )
            },
            endActions = {
                Switch(
                    checked = tweak.checked,
                    onCheckedChange = onToggle,
                    enabled = tweak.enabled,
                )
            },
            onClick = { onToggle(!tweak.checked) },
            role = Role.Switch,
            holdDownState = held,
            enabled = tweak.enabled,
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tweak.title,
                    style = textStyles.headline1,
                    fontWeight = FontWeight.Medium,
                    color = if (tweak.enabled) colorScheme.onBackground else colorScheme.disabledOnSecondaryVariant,
                )
                AdbBadge(enabled = tweak.enabled)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = tweak.summary,
                style = textStyles.body2,
                color = if (tweak.enabled) colorScheme.onSurfaceVariantSummary else colorScheme.disabledOnSecondaryVariant,
            )
        }
    }
}

/** Fires [onLongPress] on the Initial pass so disabled rows still respond and tap-toggle is suppressed after hold. */
private fun Modifier.onLongPressInfo(onLongPress: () -> Unit): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop
        val timeoutMs = viewConfiguration.longPressTimeoutMillis
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var held = false
            try {
                withTimeout(timeoutMs) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if ((change.position - down.position).getDistance() > touchSlop) break
                    }
                }
            } catch (_: PointerEventTimeoutCancellationException) {
                held = true
            }
            if (held) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnLongPress()
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) break
                }
            }
        }
    }
}

/** Same wording as the AOD section, kept in one place. */
private fun accessSummary(state: AodUiState): String = when (state.accessMode) {
    AccessMode.SHIZUKU -> "Shizuku access is not granted. Grant Shizuku access to use these toggles and restart SystemUI."
    AccessMode.ADB -> "Wireless ADB is not connected. Pair it in Settings to use these toggles and restart SystemUI."
    AccessMode.ROOT -> "Root access is not granted. Grant root access to use these toggles and restart SystemUI."
    AccessMode.AUTO -> "No shell access yet. Grant Shizuku, pair Wireless ADB, or grant root to use these toggles."
}
