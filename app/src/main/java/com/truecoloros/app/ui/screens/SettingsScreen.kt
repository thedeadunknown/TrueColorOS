package com.truecoloros.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.BuildConfig
import com.truecoloros.app.R
import com.truecoloros.app.access.RootStatus
import com.truecoloros.app.model.AccessMode
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.model.ShizukuStatus
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun SettingsScreen(
    state: AodUiState,
    viewModel: AodViewModel,
    bottomPadding: Dp,
    onOpenTheme: () -> Unit,
    onOpenDevice: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val surfaceColor = colorScheme.surface
    val contentBackdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
    val barColor = if (state.blurEnabled) Color.Transparent else surfaceColor

    val shizukuSummary = when (state.shizukuStatus) {
        ShizukuStatus.AUTHORIZED -> "Authorized · ${state.shizukuUid ?: "shell"}"
        ShizukuStatus.PERMISSION_REQUIRED -> "Installed and running · tap to grant permission"
        ShizukuStatus.NOT_RUNNING -> "Installed · service is not running"
        ShizukuStatus.NOT_INSTALLED -> "Not installed · tap to download Shizuku"
        ShizukuStatus.CHECKING -> "Checking Shizuku service…"
    }

    val rootSummary = when (state.rootStatus) {
        RootStatus.GRANTED -> "Granted · superuser commands available"
        RootStatus.DENIED -> "Denied · tap to request again"
        RootStatus.NOT_AVAILABLE -> "su not found on this device"
        RootStatus.UNKNOWN -> "Tap to check or request Root (needed for anim_level)"
    }

    Scaffold(
        topBar = {
            BlurredTopBarContainer(contentBackdrop, state.blurEnabled, state.blurIntensity) {
                TopAppBar(
                    color = barColor,
                    title = "Settings",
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
                        title = "Auto-refresh on open",
                        summary = "Automatically read AOD keys and anim_level when opening the app.",
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.autoRefreshOnOpen,
                        onCheckedChange = { viewModel.setAutoRefreshOnOpen(it) },
                    )
                    SwitchPreference(
                        title = "Apply prop on tap",
                        summary = "Write persist.sys.oplus.anim_level immediately on selection.",
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        checked = state.instantAnimApply,
                        onCheckedChange = { viewModel.setInstantAnimApply(it) },
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "Theme",
                        summary = "Choose the app theme mode.",
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        onClick = onOpenTheme,
                    )
                    ArrowPreference(
                        title = "Device",
                        summary = "Model, build, memory and reference specs.",
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.Smartphone,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        onClick = onOpenDevice,
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    OverlayDropdownPreference(
                        title = "Shell access mode",
                        summary = "Shizuku for AOD secure keys · Root for persist props.",
                        items = AccessMode.entries.map { it.label },
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        selectedIndex = AccessMode.entries.indexOf(state.accessMode).coerceAtLeast(0),
                        onSelectedIndexChange = { idx ->
                            AccessMode.entries.getOrNull(idx)?.let { viewModel.setAccessMode(it) }
                        },
                    )
                    ArrowPreference(
                        title = "Shizuku",
                        summary = shizukuSummary,
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        onClick = { viewModel.requestShizukuPermission() },
                    )
                    ArrowPreference(
                        title = "Root access",
                        summary = rootSummary,
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        onClick = { viewModel.grantRoot() },
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    InfoListRow(
                        title = "About",
                        summary = "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}" +
                            " · No system files are modified.",
                        icon = Icons.Rounded.Info,
                    )
                }
            }
        }
    }
}
