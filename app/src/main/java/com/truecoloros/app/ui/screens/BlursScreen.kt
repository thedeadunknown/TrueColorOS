package com.truecoloros.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.model.AccessMode
import com.truecoloros.app.model.ccGlassSupported
import com.truecoloros.app.model.grantLabel
import com.truecoloros.app.model.needsAccess
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowDialog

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
    LaunchedEffect(state.restartNeedsAccess) {
        if (state.restartNeedsAccess) accessBlocked = true
    }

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
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "Control center glass blur and animations",
                        summary = when {
                            !state.ccGlassSupported ->
                                "Locked: needs ColorOS 17 or newer. This device runs ${state.device.osLine}."
                            state.ccGlassBlur ->
                                "debug.systemui.gaussblur_level = 1. Turn off to restore the previous value."
                            else ->
                                "Sets debug.systemui.gaussblur_level to 1 for real glass blur in the control center."
                        },
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.BlurOn,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.ccGlassBlur,
                        enabled = state.ccGlassSupported,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled && state.needsAccess -> accessBlocked = true
                                else -> tempNotice = "Control center glass blur"
                            }
                            viewModel.setControlCenterGlassBlur(enabled)
                        },
                    )
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "Live blur in control center",
                        summary = if (state.liveCcBlur) {
                            "system_material_blur_enable, animationBlurrySwitch and gaussblur_level are 1. Turn off to restore them."
                        } else {
                            "Sets system_material_blur_enable, animationBlurrySwitch and gaussblur_level to 1 for live blur behind the control center."
                        },
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.liveCcBlur,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled && state.needsAccess -> accessBlocked = true
                                else -> tempNotice = "Live blur in control center"
                            }
                            viewModel.setLiveCcBlur(enabled)
                        },
                    )
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "Contour glow",
                        summary = if (state.contourGlow) {
                            "system_material_stroke_enable = 1. Turn off to restore the previous value."
                        } else {
                            "Sets system_material_stroke_enable to 1 to draw the contour glow around surfaces."
                        },
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.contourGlow,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled && state.needsAccess -> accessBlocked = true
                                else -> tempNotice = "Contour glow"
                            }
                            viewModel.setContourGlow(enabled)
                        },
                    )
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "Live alert blur",
                        summary = if (state.liveAlertBlur) {
                            "debug.systemui.anim_level = 1. Turn off to restore the previous value."
                        } else {
                            "Sets debug.systemui.anim_level to 1 so live alerts render with blur."
                        },
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.liveAlertBlur,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled && state.needsAccess -> accessBlocked = true
                                else -> tempNotice = "Live alert blur"
                            }
                            viewModel.setLiveAlertBlur(enabled)
                        },
                    )
                }
            }
            item {
                TextButton(
                    text = when {
                        state.busy -> state.busyText.ifBlank { "Working…" }
                        state.restartPending -> "Restart SystemUI to apply"
                        else -> "Restart SystemUI"
                    },
                    onClick = {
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

    val tempChange = tempNotice
    WindowDialog(
        show = tempChange != null,
        title = "$tempChange is temporary",
        summary = "This change lasts until the next reboot. The keys return to their original values once the device restarts, so turn the switch off to restore them now.",
        onDismissRequest = { tempNotice = null },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "Got it",
                onClick = { tempNotice = null },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }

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

/** Same wording as the AOD section, kept in one place. */
private fun accessSummary(state: AodUiState): String = when (state.accessMode) {
    AccessMode.SHIZUKU -> "Shizuku access is not granted. Grant Shizuku access to use these toggles and restart SystemUI."
    AccessMode.ADB -> "Wireless ADB is not connected. Pair it in Settings to use these toggles and restart SystemUI."
    AccessMode.ROOT -> "Root access is not granted. Grant root access to use these toggles and restart SystemUI."
    AccessMode.AUTO -> "No shell access yet. Grant Shizuku, pair Wireless ADB, or grant root to use these toggles."
}
