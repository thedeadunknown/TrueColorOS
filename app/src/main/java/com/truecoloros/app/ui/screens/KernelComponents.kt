package com.truecoloros.app.ui.screens

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.truecoloros.app.model.Notice
import com.truecoloros.app.ui.theme.LocalIsDarkTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.isDynamicColor
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowDialog

enum class HeroTone {
    GREEN,
    BLUE,
    NEUTRAL,
}

@Composable
fun KernelHeroCard(
    title: String,
    subtitle: String,
    tag: String?,
    footer: String,
    icon: ImageVector,
    tone: HeroTone,
    onClick: (() -> Unit)? = null,
) {
    val isDark = LocalIsDarkTheme.current
    val cardColor = when (tone) {
        HeroTone.GREEN -> when {
            isDynamicColor -> colorScheme.secondaryContainer
            isDark -> Color(0xFF1A3825)
            else -> Color(0xFFDFFAE4)
        }
        HeroTone.BLUE -> when {
            isDynamicColor -> colorScheme.secondaryContainer
            isDark -> Color(0xFF142A42)
            else -> Color(0xFFE3F0FF)
        }
        HeroTone.NEUTRAL -> colorScheme.surfaceContainer
    }
    val iconTint = when (tone) {
        HeroTone.GREEN -> if (isDynamicColor) colorScheme.primary.copy(alpha = 0.8f) else Color(0xFF36D167)
        HeroTone.BLUE -> if (isDynamicColor) colorScheme.primary.copy(alpha = 0.8f) else Color(0xFF3B8DF6)
        HeroTone.NEUTRAL -> colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
    }
    val tagBg = when (tone) {
        HeroTone.GREEN -> when {
            isDynamicColor -> colorScheme.tertiaryContainer
            isDark -> Color(0xFF315D3E)
            else -> Color(0xFFB8E8C5)
        }
        HeroTone.BLUE -> when {
            isDynamicColor -> colorScheme.tertiaryContainer
            isDark -> Color(0xFF23456B)
            else -> Color(0xFFC2DCFC)
        }
        HeroTone.NEUTRAL -> colorScheme.surfaceVariant
    }
    val tagText = when (tone) {
        HeroTone.GREEN -> when {
            isDynamicColor -> colorScheme.onTertiaryContainer
            isDark -> Color(0xFFB8E8C5)
            else -> Color(0xFF164A29)
        }
        HeroTone.BLUE -> when {
            isDynamicColor -> colorScheme.onTertiaryContainer
            isDark -> Color(0xFFBEDBFF)
            else -> Color(0xFF163D6B)
        }
        HeroTone.NEUTRAL -> colorScheme.onSurfaceVariantSummary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = cardColor),
        onClick = { onClick?.invoke() },
        showIndication = onClick != null,
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(126.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(27.dp, 31.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Icon(
                    modifier = Modifier.size(110.dp),
                    imageVector = icon,
                    tint = iconTint,
                    contentDescription = null,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                Column {
                    Text(
                        text = title,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subtitle,
                            fontSize = 14.sp,
                            color = colorScheme.onSurfaceVariantSummary,
                        )
                        if (!tag.isNullOrBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(tagBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = tag,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tagText,
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                Text(
                    text = footer,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
fun InfoListRow(
    title: String,
    summary: String,
    icon: ImageVector? = null,
    leadingText: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colorScheme.onBackground,
                modifier = Modifier
                    .padding(top = 2.dp, end = 14.dp)
                    .size(20.dp),
            )
        } else if (leadingText != null) {
            Text(
                text = leadingText,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onBackground,
                modifier = Modifier
                    .width(34.dp)
                    .padding(top = 1.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = summary,
                fontSize = 13.sp,
                color = colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
fun BlurredTopBarContainer(
    backdrop: Backdrop?,
    blurEnabled: Boolean,
    blurDp: Int = 4,
    content: @Composable () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val surfaceColor = colorScheme.surface
    Box(
        modifier = if (backdrop != null && blurEnabled) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    vibrancy()
                    blur(blurDp.dp.toPx())
                },
                // No specular edge: the top bar is a flat sheet, not a floating glass pill.
                highlight = { Highlight.Default.copy(alpha = 0f) },
                onDrawSurface = {
                    drawRect(surfaceColor.copy(alpha = if (isDark) 0.72f else 0.78f))
                },
            )
        } else {
            Modifier
        },
    ) {
        content()
    }
}

@Composable
fun NoticeCard(
    notice: Notice,
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val bg = if (notice.isError) {
        if (isDark) Color(0xFF3A1A1A) else Color(0xFFFDE8E8)
    } else {
        colorScheme.surfaceContainer
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = bg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = notice.text,
                fontSize = 13.sp,
                color = colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Dismiss",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.primary,
            )
        }
    }
}

/**
 * Hidden signature, unlocked by tapping the status card on Home three times in a row.
 * A sparkle spins up, the developer name types itself out, then everything settles.
 */
@Composable
fun DeveloperEasterEggDialog(
    show: Boolean,
    onDismiss: () -> Unit,
) {
    val developer = "thedeadunknown"
    val pop = remember { Animatable(0f) }
    val typed = remember { Animatable(0f) }
    val infinite = rememberInfiniteTransition()
    val spin = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
    )
    val glow = infinite.animateColor(
        initialValue = colorScheme.primary,
        targetValue = colorScheme.onSurface,
        animationSpec = infiniteRepeatable(tween(1600), repeatMode = RepeatMode.Reverse),
    )

    LaunchedEffect(show) {
        if (!show) return@LaunchedEffect
        pop.snapTo(0f)
        typed.snapTo(0f)
        launch {
            pop.animateTo(
                1f,
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
        delay(140)
        typed.animateTo(
            1f,
            tween(durationMillis = developer.length * 62, easing = LinearEasing),
        )
    }

    WindowDialog(
        show = show,
        title = null,
        summary = null,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val overshoot = (pop.value - 1f).coerceAtLeast(0f)
                    val scale = 0.82f + 0.18f * pop.value + 0.06f * overshoot
                    scaleX = scale
                    scaleY = scale
                    alpha = pop.value.coerceIn(0f, 1f)
                }
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = glow.value,
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer { rotationZ = spin.value },
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Developed by",
                fontSize = 13.sp,
                color = colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(6.dp))
            val shown = developer.take((typed.value * developer.length).toInt())
            Text(
                text = if (shown.length < developer.length) "$shown\u258D" else shown,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                color = glow.value,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "You found the hidden corner.",
                fontSize = 12.5.sp,
                color = colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(18.dp))
            TextButton(
                text = "Nice",
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

class AppHaptics(private val view: android.view.View) {
    /** Light tick for switches, segmented controls, and slider/tab steps. */
    fun tick() {
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Crisp tap for standard action buttons and navigation rows. */
    fun tap() {
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /** Stronger confirmation for primary apply/toggle/restart actions. */
    fun confirm() {
        val code = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            android.view.HapticFeedbackConstants.CONFIRM
        } else {
            android.view.HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(code)
    }
}

@Composable
fun rememberAppHaptics(): AppHaptics {
    val view = androidx.compose.ui.platform.LocalView.current
    return remember(view) { AppHaptics(view) }
}
