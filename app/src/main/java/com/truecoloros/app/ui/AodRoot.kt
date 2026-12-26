package com.truecoloros.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.ui.liquid.LiquidBottomTab
import com.truecoloros.app.ui.liquid.LiquidBottomTabs
import com.truecoloros.app.ui.screens.AdbAccessDialog
import com.truecoloros.app.ui.screens.AnimsScreen
import com.truecoloros.app.ui.screens.BlursScreen
import com.truecoloros.app.ui.screens.DeviceScreen
import com.truecoloros.app.ui.screens.HomeScreen
import com.truecoloros.app.ui.screens.SettingsScreen
import com.truecoloros.app.ui.screens.ThemeScreen
import com.truecoloros.app.ui.screens.UpdateDialog
import com.truecoloros.app.ui.theme.AodMiuixTheme
import com.truecoloros.app.ui.theme.LocalIsDarkTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

private data class NavTab(
    val label: String,
    val icon: ImageVector,
)

private val NavTabs = listOf(
    NavTab("AOD", Icons.Filled.Bedtime),
    NavTab("Anims", Icons.Filled.AutoAwesome),
    NavTab("Tweaks", Icons.Filled.BlurOn),
    NavTab("Settings", Icons.Filled.Settings),
)

@Composable
fun AodApp(viewModel: AodViewModel) {
    val state = viewModel.uiState
    AodMiuixTheme(state = state) {
        AodRoot(viewModel = viewModel)
    }
}

@Composable
private fun AodRoot(viewModel: AodViewModel) {
    val state = viewModel.uiState
    val isDark = LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { NavTabs.size })
    var themeOpen by rememberSaveable { mutableStateOf(false) }
    var deviceOpen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = themeOpen) {
        themeOpen = false
    }

    BackHandler(enabled = deviceOpen) {
        deviceOpen = false
    }

    val surfaceColor = colorScheme.surface
    val rootBackdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomContentPad = navBarInset + 84.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor),
    ) {
        // Captured content layer for Kyant0 reflective & refractive Liquid Glass floating bar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(rootBackdrop),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
            ) { page ->
                when (page) {
                    0 -> HomeScreen(
                        state = state,
                        viewModel = viewModel,
                        bottomPadding = bottomContentPad,
                    )
                    1 -> AnimsScreen(
                        state = state,
                        viewModel = viewModel,
                        bottomPadding = bottomContentPad,
                    )
                    2 -> BlursScreen(
                        state = state,
                        viewModel = viewModel,
                        bottomPadding = bottomContentPad,
                    )
                    3 -> SettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        bottomPadding = bottomContentPad,
                        onOpenTheme = { themeOpen = true },
                        onOpenDevice = { deviceOpen = true },
                    )
                }
            }
        }

        // Bottom Navigation Bar: floating reflective liquid glass, always on.
        val inactiveColor = if (isDark) Color(0xFFD8D8DC) else Color(0xFF3A3A40)
        val accentColor = colorScheme.primary
        val haptics = com.truecoloros.app.ui.screens.rememberAppHaptics()

        LiquidBottomTabs(
            selectedTabIndex = { pagerState.targetPage },
            onTabSelected = { idx ->
                scope.launch { pagerState.animateScrollToPage(idx) }
            },
            backdrop = rootBackdrop,
            tabsCount = NavTabs.size,
            isDark = isDark,
            accentColor = accentColor,
            blurEnabled = state.blurEnabled,
            blurIntensity = state.blurIntensity,
            liquidGlassEnabled = state.liquidGlassEnabled,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) {
            NavTabs.forEachIndexed { idx, tab ->
                val selected = pagerState.currentPage == idx
                val tint = if (selected) accentColor else inactiveColor
                LiquidBottomTab(
                    onClick = {
                        haptics.tick()
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    },
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = tab.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }

        // Slide-in Theme subpage (exact KernelSU animation from video frame 00:25)
        AnimatedVisibility(
            visible = themeOpen,
            enter = slideInHorizontally(animationSpec = tween(260)) { it },
            exit = slideOutHorizontally(animationSpec = tween(240)) { it },
        ) {
            ThemeScreen(
                state = state,
                viewModel = viewModel,
                onBack = { themeOpen = false },
            )
        }

        // Slide-in Device subpage, opened from Settings
        AnimatedVisibility(
            visible = deviceOpen,
            enter = slideInHorizontally(animationSpec = tween(260)) { it },
            exit = slideOutHorizontally(animationSpec = tween(240)) { it },
        ) {
            DeviceScreen(
                state = state,
                onBack = { deviceOpen = false },
            )
        }
    }

    AdbAccessDialog(
        show = state.adbDialogOpen,
        state = state,
        viewModel = viewModel,
        onDismiss = { viewModel.closeAdbDialog() },
    )

    UpdateDialog(
        state = state,
        viewModel = viewModel,
        onDismiss = { viewModel.dismissUpdateDialog() },
    )
}
