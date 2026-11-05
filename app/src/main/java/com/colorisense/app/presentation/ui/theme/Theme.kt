package com.colorisense.app.presentation.ui.theme

import androidx.compose.ui.unit.dp
import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFD3D6DA),
    onPrimary = DarkBackground,
    primaryContainer = IndigoPrimary,
    onPrimaryContainer = IndigoPrimaryContainer,
    secondary = androidx.compose.ui.graphics.Color(0xFFC4C7CB),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF33373D),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFE0E2E5),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF2D3035),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFC5C8CD),
    background = DarkBackground,
    surface = DarkSurface
)

private val LightColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = LightSurface,
    primaryContainer = IndigoPrimaryContainer,
    onPrimaryContainer = IndigoPrimary,
    secondary = TealSecondary,
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFE8EAED),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF353A40),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFEBEDEF),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF555C64),
    background = LightBackground,
    surface = LightSurface
)

@Composable
fun ColoriSenseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.surface.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = Shapes(
            extraSmall=androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
            small=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            medium=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            large=androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            extraLarge=androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
        ),
        content = content
    )
}
