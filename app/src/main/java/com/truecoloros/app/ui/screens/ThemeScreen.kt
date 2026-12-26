package com.truecoloros.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.model.KeyColorOptions
import com.truecoloros.app.model.ThemeMode
import com.truecoloros.app.ui.theme.LocalIsDarkTheme
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun ThemeScreen(
    state: AodUiState,
    viewModel: AodViewModel,
    onBack: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberMiuixBlurBackdrop(state.blurEnabled)
    val isDark = LocalIsDarkTheme.current
    val haptics = rememberAppHaptics()

    Scaffold(
        topBar = {
            GlassTopAppBar(
                expandable = true,
                backdrop = backdrop,
                progressiveBlur = true,
                title = "Theme",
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
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = 28.dp,
                ),
            ) {
                // KernelSU v3.3.2 Light / Dark squircle theme mode previews
                item(key = "themePreviews") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 12.dp)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeModePreviewCard(
                            title = "Light",
                            dark = false,
                            selected = !isDark,
                            onClick = {
                                haptics.tick()
                                viewModel.setThemeMode(ThemeMode.LIGHT)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        ThemeModePreviewCard(
                            title = "Dark",
                            dark = true,
                            selected = isDark,
                            onClick = {
                                haptics.tick()
                                viewModel.setThemeMode(ThemeMode.DARK)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Theme mode & Monet group
                item(key = "themePreferences") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = "Follow system",
                            checked = state.themeMode == ThemeMode.SYSTEM,
                            onCheckedChange = { followSystem ->
                                haptics.tick()
                                val next = when {
                                    followSystem -> ThemeMode.SYSTEM
                                    isDark -> ThemeMode.DARK
                                    else -> ThemeMode.LIGHT
                                }
                                viewModel.setThemeMode(next)
                            },
                        )
                        SwitchPreference(
                            title = "Enable Monet",
                            checked = state.monetEnabled,
                            onCheckedChange = {
                                haptics.tick()
                                viewModel.setMonetEnabled(it)
                            },
                        )
                        AnimatedVisibility(visible = state.monetEnabled) {
                            val selectedIdx = KeyColorOptions.indexOfFirst { it.argb == state.keyColor }.coerceAtLeast(0)
                            GlassDropdownPreference(
                                backdrop = LocalPageBackdrop.current,
                                title = "Key color",
                                items = KeyColorOptions.map { it.name },
                                selectedIndex = selectedIdx,
                                onSelectedIndexChange = { idx ->
                                    haptics.tick()
                                    KeyColorOptions.getOrNull(idx)?.let { viewModel.setKeyColor(it.argb) }
                                },
                            )
                        }
                        SwitchPreference(
                            title = "Pure black",
                            summary = "Use true black background in dark mode.",
                            checked = state.pureBlack,
                            onCheckedChange = {
                                haptics.tick()
                                viewModel.setPureBlack(it)
                            },
                        )
                    }
                }

                // Interface group (Blur + Intensity)
                item(key = "interface") {
                    ThemeSettingsGroup(title = "Interface") {
                        SwitchPreference(
                            title = "Blur",
                            summary = "Enable blur effect for top and bottom bars.",
                            checked = state.blurEnabled,
                            onCheckedChange = {
                                haptics.tick()
                                viewModel.setBlurEnabled(it)
                            },
                        )
                        BasicComponent(
                            title = "Blur intensity",
                            summary = if (state.blurEnabled) {
                                "Radius used by the floating bar blur."
                            } else {
                                "Turn Blur on to adjust intensity."
                            },
                            enabled = state.blurEnabled,
                            endActions = {
                                Text(
                                    text = "${state.blurIntensity} dp",
                                    color = if (state.blurEnabled) colorScheme.primary else colorScheme.onSurfaceVariantActions,
                                    fontSize = textStyles.body2.fontSize,
                                )
                            },
                            bottomAction = {
                                Slider(
                                    value = state.blurIntensity.toFloat(),
                                    onValueChange = { viewModel.setBlurIntensity(it.roundToInt()) },
                                    enabled = state.blurEnabled,
                                    valueRange = 2f..20f,
                                    steps = 17,
                                    hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                                )
                            },
                        )
                    }
                }

                // Navigation group (KernelSU v3.3.2 GlassNavigationBar vs Liquid pill)
                item(key = "navigation") {
                    Spacer(Modifier.height(6.dp))
                    ThemeSettingsGroup(title = "Navigation") {
                        val barStyles = listOf("Default (Glass)", "Liquid")
                        GlassDropdownPreference(
                            backdrop = LocalPageBackdrop.current,
                            title = "Bottom bar style",
                            summary = "Switch between KernelSU Glass bar and draggable Liquid pill.",
                            items = barStyles,
                            selectedIndex = if (state.floatingBottomBar) 1 else 0,
                            onSelectedIndexChange = { idx ->
                                haptics.tick()
                                viewModel.setFloatingBottomBar(idx == 1)
                            },
                        )
                        AnimatedVisibility(visible = state.floatingBottomBar) {
                            SwitchPreference(
                                title = "Liquid glass",
                                summary = "Enable reflective lens refraction on the Liquid pill.",
                                checked = state.liquidGlassEnabled,
                                onCheckedChange = {
                                    haptics.tick()
                                    viewModel.setLiquidGlassEnabled(it)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        SmallTitle(text = title)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
            content = content,
        )
    }
}

@Composable
private fun ThemeModePreviewCard(
    title: String,
    dark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = colorScheme.primary
    Card(
        modifier = modifier.selectable(
            selected = selected,
            interactionSource = null,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        cornerRadius = 26.dp,
        insideMargin = PaddingValues(bottom = 6.dp),
        colors = CardDefaults.defaultColors(color = Color.Transparent),
    ) {
        val gradient = remember { Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))) }
        val panelColor = if (dark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.22f)
        val lineColor = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .squircleBorder(3.dp, if (selected) accent else Color.Transparent, 26.dp)
                .padding(6.dp)
                .aspectRatio(1f)
                .squircleClip(20.dp),
        ) {
            drawRect(brush = gradient)
            val unitX = size.width / 680f
            val unitY = size.height / 680f
            val cornerUnit = minOf(unitX, unitY)
            repeat(2) { panel ->
                val top = 148f + 208f * panel
                drawRoundRect(
                    color = panelColor,
                    topLeft = Offset(48f * unitX, top * unitY),
                    size = Size(584f * unitX, 176f * unitY),
                    cornerRadius = CornerRadius(44f * cornerUnit),
                )
                repeat(2) { line ->
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(112f * unitX, (top + 52f + 48f * line) * unitY),
                        size = Size((if (line == 0) 460f else 312f) * unitX, 24f * unitY),
                        cornerRadius = CornerRadius(12f * cornerUnit),
                    )
                }
            }
        }
        Text(
            text = title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            color = if (selected) accent else colorScheme.onSurfaceSecondary,
            style = textStyles.body2,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

