package io.github.wahaya1122.xiaoaiopenai.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.wahaya1122.xiaoaiopenai.domain.ThemeMode
import io.github.wahaya1122.xiaoaiopenai.domain.UiStyle
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalUiStyle = staticCompositionLocalOf { UiStyle.MIUIX }

private val MiuixSeedBlue = Color(0xFF3482FF)

private val FallbackLightColors = lightColorScheme(
    primary = Color(0xFF1A56DB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E4FF),
    onPrimaryContainer = Color(0xFF001A4D),
    secondary = Color(0xFF4C5D78),
    secondaryContainer = Color(0xFFDCE6F7),
    onSecondaryContainer = Color(0xFF10203A),
    tertiary = Color(0xFF6B4EFF),
    tertiaryContainer = Color(0xFFE7E0FF),
    onTertiaryContainer = Color(0xFF21005E),
    surface = Color(0xFFF6F7FB),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEEF1F7),
    surfaceContainerHigh = Color(0xFFE5E9F2),
    surfaceContainerHighest = Color(0xFFDCE2EE),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFFA6C8FF),
    onPrimary = Color(0xFF002D71),
    primaryContainer = Color(0xFF0B419A),
    onPrimaryContainer = Color(0xFFD8E4FF),
    secondary = Color(0xFFB6C6E0),
    secondaryContainer = Color(0xFF36455E),
    onSecondaryContainer = Color(0xFFDCE6F7),
    tertiary = Color(0xFFCBBEFF),
    tertiaryContainer = Color(0xFF4932A8),
    onTertiaryContainer = Color(0xFFE7E0FF),
    surface = Color(0xFF0F1116),
    surfaceContainerLowest = Color(0xFF0A0C10),
    surfaceContainerLow = Color(0xFF171A21),
    surfaceContainer = Color(0xFF1D2129),
    surfaceContainerHigh = Color(0xFF252A34),
    surfaceContainerHighest = Color(0xFF2E3440),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun XiaoAiTheme(
    uiStyle: UiStyle,
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    val useMonet = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val materialColorScheme = if (useMonet) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (isDark) FallbackDarkColors else FallbackLightColors
    }

    val miuixMode = when {
        useMonet && themeMode == ThemeMode.SYSTEM -> ColorSchemeMode.MonetSystem
        useMonet && themeMode == ThemeMode.LIGHT -> ColorSchemeMode.MonetLight
        useMonet && themeMode == ThemeMode.DARK -> ColorSchemeMode.MonetDark
        themeMode == ThemeMode.LIGHT -> ColorSchemeMode.Light
        themeMode == ThemeMode.DARK -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.System
    }
    val themeController = remember(miuixMode) {
        ThemeController(
            colorSchemeMode = miuixMode,
            keyColor = MiuixSeedBlue
        )
    }

    CompositionLocalProvider(
        LocalUiStyle provides uiStyle,
        LocalIsDarkTheme provides isDark
    ) {
        MiuixTheme(controller = themeController) {
            MaterialTheme(
                colorScheme = materialColorScheme,
                content = content
            )
        }
    }
}
