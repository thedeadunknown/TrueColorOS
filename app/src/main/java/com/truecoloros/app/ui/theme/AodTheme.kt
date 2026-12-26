package com.truecoloros.app.ui.theme

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsControllerCompat
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.model.ThemeMode
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

val LocalIsDarkTheme = staticCompositionLocalOf { true }

@RequiresApi(Build.VERSION_CODES.S)
private fun systemDynamicPrimaryColor(context: Context, darkTheme: Boolean): Color {
    val resId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        if (darkTheme) android.R.color.system_primary_dark
        else android.R.color.system_primary_light
    } else {
        if (darkTheme) android.R.color.system_accent1_200
        else android.R.color.system_accent1_600
    }
    return Color(context.getColor(resId))
}

@Composable
fun AodMiuixTheme(
    state: AodUiState,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (state.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val resolvedKeyColor: Color? = when {
        !state.monetEnabled -> null
        state.keyColor != 0 -> Color(state.keyColor)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> systemDynamicPrimaryColor(context, darkTheme)
        else -> Color(0xFF3182F6)
    }

    val mode = when {
        state.monetEnabled && state.themeMode == ThemeMode.SYSTEM -> ColorSchemeMode.MonetSystem
        state.monetEnabled && state.themeMode == ThemeMode.LIGHT -> ColorSchemeMode.MonetLight
        state.monetEnabled && state.themeMode == ThemeMode.DARK -> ColorSchemeMode.MonetDark
        state.themeMode == ThemeMode.SYSTEM -> ColorSchemeMode.System
        state.themeMode == ThemeMode.LIGHT -> ColorSchemeMode.Light
        else -> ColorSchemeMode.Dark
    }

    val controller = remember(mode, resolvedKeyColor, darkTheme) {
        ThemeController(
            colorSchemeMode = mode,
            keyColor = resolvedKeyColor,
            isDark = darkTheme,
            paletteStyle = ThemePaletteStyle.TonalSpot,
            colorSpec = ThemeColorSpec.Spec2025,
        )
    }

    MiuixTheme(controller = controller) {
        LaunchedEffect(darkTheme) {
            val window = (context as? Activity)?.window ?: return@LaunchedEffect
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
        val baseColors = MiuixTheme.colorScheme
        val themedColors = if (state.pureBlack && darkTheme) {
            baseColors.copy(background = Color.Black, surface = Color.Black)
        } else {
            baseColors
        }
        MiuixTheme(colors = themedColors) {
            CompositionLocalProvider(
                LocalContentColor provides MiuixTheme.colorScheme.onBackground,
                LocalIsDarkTheme provides darkTheme,
            ) {
                content()
            }
        }
    }
}
