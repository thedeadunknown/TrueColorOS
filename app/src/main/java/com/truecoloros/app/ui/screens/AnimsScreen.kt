package com.truecoloros.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truecoloros.app.AodViewModel
import com.truecoloros.app.data.AnimSettings
import com.truecoloros.app.model.AodUiState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun AnimsScreen(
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

    val applied = state.animLevelApplied
    val selected = state.animLevelSelected
    val dirty = applied != selected
    var showRebootDialog by remember { mutableStateOf(false) }

    val heroTitle = if (applied != null) {
        "Level ${applied.value} [${applied.shortName}]"
    } else if (state.animLevelRaw.isNotBlank()) {
        "Custom [${state.animLevelRaw}]"
    } else {
        "Default [Unset]"
    }
    val heroTag = state.animLevelRaw.ifBlank { "default" }
    val heroFooter = applied?.heroFooter ?: "Tap a tier below to configure blur & animations"
    val heroTone = when (applied) {
        AnimSettings.Level.FLAGSHIP -> HeroTone.GREEN
        AnimSettings.Level.MIDRANGE -> HeroTone.BLUE
        AnimSettings.Level.LOW_END, null -> HeroTone.NEUTRAL
    }

    val haptics = rememberAppHaptics()

    Scaffold(
        topBar = {
            BlurredTopBarContainer(contentBackdrop, state.blurEnabled, state.blurIntensity) {
                TopAppBar(
                    color = barColor,
                    title = "Blur & Anims",
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                viewModel.readAnimLevel()
                            },
                            enabled = !state.busy,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Read prop",
                                tint = colorScheme.onBackground,
                            )
                        }
                    },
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
            if (state.notice != null) {
                item {
                    NoticeCard(notice = state.notice, onDismiss = { viewModel.dismissNotice() })
                }
            }

            item {
                KernelHeroCard(
                    title = heroTitle,
                    subtitle = AnimSettings.PROP_KEY,
                    tag = heroTag,
                    footer = heroFooter,
                    icon = Icons.Rounded.CheckCircleOutline,
                    tone = heroTone,
                    onClick = {
                        haptics.tap()
                        viewModel.readAnimLevel()
                    },
                )
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    AnimLevelRow(
                        level = AnimSettings.Level.FLAGSHIP,
                        icon = Icons.Rounded.AutoAwesome,
                        selected = selected == AnimSettings.Level.FLAGSHIP,
                        onClick = {
                            haptics.tick()
                            viewModel.selectAnimLevel(AnimSettings.Level.FLAGSHIP)
                        },
                    )
                    AnimLevelRow(
                        level = AnimSettings.Level.MIDRANGE,
                        icon = Icons.Rounded.Layers,
                        selected = selected == AnimSettings.Level.MIDRANGE,
                        onClick = {
                            haptics.tick()
                            viewModel.selectAnimLevel(AnimSettings.Level.MIDRANGE)
                        },
                    )
                    AnimLevelRow(
                        level = AnimSettings.Level.LOW_END,
                        icon = Icons.Rounded.Speed,
                        selected = selected == AnimSettings.Level.LOW_END,
                        onClick = {
                            haptics.tick()
                            viewModel.selectAnimLevel(AnimSettings.Level.LOW_END)
                        },
                    )
                }
            }

            item {
                TextButton(
                    text = when {
                        state.busy -> state.busyText.ifBlank { "Applying…" }
                        dirty -> "Apply Level ${selected.value} (${selected.shortName})"
                        else -> "Re-apply Level ${selected.value} (${selected.shortName})"
                    },
                    onClick = {
                        haptics.confirm()
                        viewModel.applySelectedAnimLevel()
                    },
                    enabled = !state.busy,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ArrowPreference(
                        title = "Reboot system",
                        summary = "Reboot now so the new anim level applies everywhere (Root).",
                        startAction = {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                                tint = colorScheme.onBackground,
                            )
                        },
                        onClick = {
                            haptics.tap()
                            showRebootDialog = true
                        },
                    )
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(4.dp))
                    InfoListRow(
                        title = "Property",
                        summary = AnimSettings.PROP_KEY,
                        leadingText = "#",
                    )
                    InfoListRow(
                        title = "Command",
                        summary = "setprop ${AnimSettings.PROP_KEY} ${selected.value}",
                        icon = Icons.Rounded.Terminal,
                    )
                    InfoListRow(
                        title = "Persistence",
                        summary = "Stored in persist.* (survives reboot). Root (su) required; the new level fully applies after a reboot.",
                        icon = Icons.Rounded.Security,
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        WindowDialog(
            show = showRebootDialog,
            title = "Reboot system?",
            summary = "The phone restarts immediately. The anim level persists and applies everywhere after boot.",
            onDismissRequest = { showRebootDialog = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    text = "Cancel",
                    onClick = { showRebootDialog = false },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "Reboot",
                    onClick = {
                        showRebootDialog = false
                        viewModel.rebootSystem()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AnimLevelRow(
    level: AnimSettings.Level,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colorScheme.onBackground,
            modifier = Modifier
                .padding(end = 14.dp)
                .size(21.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = level.title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = level.summary,
                fontSize = 13.sp,
                color = colorScheme.onSurfaceVariantSummary,
            )
        }
        Box(
            modifier = Modifier
                .padding(start = 12.dp)
                .size(22.dp)
                .clip(CircleShape)
                .then(
                    if (selected) Modifier.background(colorScheme.primary)
                    else Modifier.border(1.75.dp, colorScheme.onSurfaceVariantSummary.copy(alpha = 0.5f), CircleShape)
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
