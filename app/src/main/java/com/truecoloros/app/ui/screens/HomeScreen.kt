package com.truecoloros.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.access.RootStatus
import com.truecoloros.app.data.AodSettings
import com.truecoloros.app.model.AodPower
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.model.ShizukuStatus
import com.truecoloros.app.model.grantLabel
import com.truecoloros.app.model.needsAccess
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun HomeScreen(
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
    // Access the toggle still needs: Shizuku first, then root.
    val needsAccess = state.needsAccess

    // Easter egg: three quick taps in a row on the status card.
    var showEasterEgg by remember { mutableStateOf(false) }
    val eggTaps = remember { ArrayDeque<Long>() }
    val haptics = LocalHapticFeedback.current
    val appHaptics = rememberAppHaptics()

    Scaffold(
        topBar = {
            BlurredTopBarContainer(contentBackdrop, state.blurEnabled, state.blurIntensity) {
                TopAppBar(
                    color = barColor,
                    title = "Always on Display",
                    actions = {
                        IconButton(
                            onClick = {
                                appHaptics.tap()
                                viewModel.refreshAll()
                            },
                            enabled = !state.busy,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh",
                                tint = colorScheme.onBackground,
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        },
    ) { innerPadding ->
        val accessFooter = buildString {
            val shizukuOk = state.shizukuStatus == ShizukuStatus.AUTHORIZED
            val rootOk = state.rootStatus == RootStatus.GRANTED
            val adbOk = state.adbConnected
            when {
                shizukuOk && rootOk -> append("Shizuku · Root")
                shizukuOk -> append("Shizuku")
                adbOk -> append("Wireless ADB")
                rootOk -> append("Root")
                else -> append("No shell access")
            }
        }

        val (heroTitle, heroSub, heroTag, heroTone, heroIcon) = when (state.power) {
            AodPower.ON -> Tuple5(
                if (state.fullScreenAod) "Working [Full screen]" else "Working [Partial]",
                "6 of 6 secure keys verified",
                if (state.fullScreenAod) "Panoramic" else "Standard",
                HeroTone.GREEN,
                Icons.Rounded.CheckCircleOutline,
            )
            AodPower.PARTIAL -> Tuple5(
                "Partially active",
                "Some AOD keys differ",
                "Partial",
                HeroTone.BLUE,
                Icons.Rounded.ErrorOutline,
            )
            AodPower.OFF -> Tuple5(
                "Not enabled",
                "All ${AodSettings.entries.size} AOD keys set to 0",
                "Off",
                HeroTone.NEUTRAL,
                Icons.Rounded.PowerSettingsNew,
            )
            AodPower.UNKNOWN -> Tuple5(
                "Status unknown",
                if (needsAccess) "${state.grantLabel} below" else "Tap refresh to check",
                "Check",
                HeroTone.NEUTRAL,
                Icons.Rounded.ErrorOutline,
            )
        }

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
            if (state.notice != null) {
                item {
                    NoticeCard(notice = state.notice, onDismiss = { viewModel.dismissNotice() })
                }
            }

            item {
                KernelHeroCard(
                    title = heroTitle,
                    subtitle = heroSub,
                    tag = heroTag,
                    footer = accessFooter,
                    icon = heroIcon,
                    tone = heroTone,
                    onClick = {
                        val now = System.currentTimeMillis()
                        eggTaps.addLast(now)
                        while (eggTaps.size > 3) eggTaps.removeFirst()
                        val tripleTap = eggTaps.size == 3 && now - eggTaps.first() <= 1200L
                        if (tripleTap) {
                            eggTaps.clear()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            showEasterEgg = true
                        } else {
                            viewModel.refreshAll()
                        }
                    },
                )
            }

            item {
                TextButton(
                    text = when {
                        state.busy -> state.busyText.ifBlank { "Working…" }
                        needsAccess -> state.grantLabel
                        state.isOn -> "Disable Always on Display"
                        else -> "Enable Always on Display"
                    },
                    onClick = {
                        appHaptics.confirm()
                        if (needsAccess) viewModel.requestAccess() else viewModel.toggleAod()
                    },
                    enabled = !state.busy,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = "Full screen AOD",
                        summary = if (state.fullScreenAod) {
                            "Setting_AodState 2 (panoramic lock screen)"
                        } else {
                            "Setting_AodState 1 (partial screen)"
                        },
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.fullScreenAod,
                        onCheckedChange = {
                            appHaptics.tick()
                            viewModel.setFullScreenAod(it)
                        },
                    )
                    SwitchPreference(
                        title = "All-day panoramic",
                        summary = "Keeps panoramic AOD available all day.",
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.BrightnessHigh,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.allDayPanoramic,
                        onCheckedChange = {
                            appHaptics.tick()
                            viewModel.setAllDayPanoramic(it)
                        },
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(4.dp))
                    AodSettings.entries.forEach { entry ->
                        val cur = state.aodValues[entry.key] ?: "—"
                        InfoListRow(
                            title = entry.title,
                            summary = "${entry.key} = $cur",
                            leadingText = "·",
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }

    DeveloperEasterEggDialog(show = showEasterEgg, onDismiss = { showEasterEgg = false })
}

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
)
