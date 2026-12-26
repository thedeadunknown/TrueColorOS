package com.truecoloros.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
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
import com.truecoloros.app.ui.screens.LocalPageBackdrop
import com.truecoloros.app.ui.screens.SettingsScreen
import com.truecoloros.app.ui.screens.ThemeScreen
import com.truecoloros.app.ui.screens.UpdateDialog
import com.truecoloros.app.ui.screens.rememberAppHaptics
import com.truecoloros.app.ui.screens.rememberMiuixBlurBackdrop
import com.truecoloros.app.ui.theme.AodMiuixTheme
import com.truecoloros.app.ui.theme.LocalIsDarkTheme
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.OuterScreenApps
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme

private data class NavTab(
    val label: String,
    val icon: ImageVector,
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
    val haptics = rememberAppHaptics()

    val navTabs = listOf(
        NavTab("AOD", Icons.Filled.Bedtime),
        NavTab("Anims", Icons.Filled.AutoAwesome),
        NavTab("Tweaks", MiuixIcons.Symbol.OuterScreenApps.toImageVector(weight = SymbolWeights.Max)),
        NavTab("Settings", MiuixIcons.Symbol.AppSettings.toImageVector()),
    )

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { navTabs.size })
    var themeOpen by rememberSaveable { mutableStateOf(false) }
    var deviceOpen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = themeOpen) {
        themeOpen = false
    }

    BackHandler(enabled = deviceOpen) {
        deviceOpen = false
    }

    val surfaceColor = colorScheme.surface
    val miuixBlurBackdrop = rememberMiuixBlurBackdrop(state.blurEnabled && !state.floatingBottomBar)
    val pageBackdrop = rememberMiuixBlurBackdrop(state.blurEnabled)
    val kyantBackdrop = rememberKyantLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomContentPad = navBarInset + 84.dp

    Scaffold {
        CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(surfaceColor),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (miuixBlurBackdrop != null) Modifier.miuixLayerBackdrop(miuixBlurBackdrop)
                            else Modifier
                        )
                        .then(
                            if (pageBackdrop != null) Modifier.miuixLayerBackdrop(pageBackdrop)
                            else Modifier
                        )
                        .then(
                            if (state.floatingBottomBar) Modifier.kyantLayerBackdrop(kyantBackdrop)
                            else Modifier
                        ),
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

                if (!state.floatingBottomBar) {
                    // KernelSU v3.3.2 default GlassNavigationBar (handles bottom nav bar insets internally)
                    GlassNavigationBar(
                        items = navTabs.map { tab ->
                            GlassNavigationItem(
                                icon = tab.icon,
                                label = tab.label,
                            )
                        },
                        selectedIndex = pagerState.targetPage,
                        onSelect = { idx ->
                            haptics.tick()
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        backdrop = miuixBlurBackdrop.takeIf { isRuntimeShaderSupported() },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .padding(horizontal = 24.dp)
                            .widthIn(max = 400.dp),
                    )
                } else {
                    // Optional draggable refractive Liquid Glass pill
                    val inactiveColor = if (isDark) Color(0xFFD8D8DC) else Color(0xFF3A3A40)
                    val accentColor = colorScheme.primary

                    LiquidBottomTabs(
                        selectedTabIndex = { pagerState.targetPage },
                        onTabSelected = { idx ->
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        backdrop = kyantBackdrop,
                        tabsCount = navTabs.size,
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
                        navTabs.forEachIndexed { idx, tab ->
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
                }

                // Slide-in Theme subpage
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
}
