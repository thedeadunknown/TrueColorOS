package com.truecoloros.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.truecoloros.app.BuildConfig
import com.truecoloros.app.data.AodSettings
import com.truecoloros.app.model.AodPower
import com.truecoloros.app.model.AodUiState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun DeviceScreen(
    state: AodUiState,
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberMiuixBlurBackdrop(state.blurEnabled)
    val haptics = rememberAppHaptics()

    val totalKeys = AodSettings.entries.size
    val aodSummary = when (state.power) {
        AodPower.ON -> if (state.fullScreenAod) "Full screen ($totalKeys/$totalKeys)" else "Partial ($totalKeys/$totalKeys)"
        AodPower.PARTIAL -> "Partially active"
        AodPower.OFF -> "Off"
        AodPower.UNKNOWN -> "Unknown"
    }
    val animSummary = state.animLevelApplied?.let { "${it.value} (${it.shortName})" }
        ?: state.animLevelRaw.ifBlank { "Default" }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                expandable = true,
                backdrop = backdrop,
                progressiveBlur = true,
                title = "Device",
                navigationIcon = {
                    GlassIconButton(
                        onClick = {
                            haptics.tap()
                            onBack()
                        },
                    ) {
                        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                        Icon(
                            modifier = Modifier
                                .size(28.dp)
                                .graphicsLayer { if (rtl) scaleX = -1f },
                            imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            contentDescription = "Back",
                            tint = colorScheme.onBackground,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        popupHost = { },
    ) { innerPadding ->
        Box(modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .scrollEndHaptic()
                    .overScrollTopAppBar(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = innerPadding.calculateTopPadding() + 12.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(4.dp))
                        InfoListRow(title = "App version", summary = "v" + BuildConfig.VERSION_NAME, leadingText = "#")
                        InfoListRow(title = "Device model", summary = state.device.detectedName, icon = Icons.Rounded.Smartphone)
                        InfoListRow(title = "Operating system", summary = state.device.osLine, icon = Icons.Rounded.DeveloperBoard)
                        InfoListRow(title = "Security patch", summary = state.device.securityPatch, icon = Icons.Rounded.VerifiedUser)
                        InfoListRow(title = "Active tweaks", summary = "AOD: $aodSummary · anim_level: $animSummary", icon = Icons.Rounded.Security)
                        Spacer(Modifier.height(4.dp))
                    }
                }

                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(4.dp))
                        InfoListRow(title = "Memory & Storage", summary = "${state.device.memoryLine} · ${state.device.storageLine}", icon = Icons.Rounded.Memory)
                        InfoListRow(title = "Display", summary = "${state.device.resolution} · ${state.device.display}", icon = Icons.Rounded.PhoneAndroid)
                        InfoListRow(title = "Chipset", summary = state.device.chipset, icon = Icons.Rounded.DeveloperBoard)
                        InfoListRow(title = "Battery", summary = state.device.battery, icon = Icons.Rounded.BatteryChargingFull)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
