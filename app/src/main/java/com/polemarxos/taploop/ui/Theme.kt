package com.polemarxos.taploop.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.polemarxos.taploop.data.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFFB23A0E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Color(0xFF77574C),
    secondaryContainer = Color(0xFFFFDBCF),
    onSecondaryContainer = Color(0xFF2C160D),
    tertiary = Color(0xFF00696D),
    background = Color(0xFFFFF8F6),
    surface = Color(0xFFFFF8F6),
    surfaceContainer = Color(0xFFFCEAE4),
    surfaceContainerHigh = Color(0xFFF7E4DE),
    surfaceContainerLow = Color(0xFFFFF1EC),
    surfaceContainerHighest = Color(0xFFF1DFD9),
    surfaceVariant = Color(0xFFF1DFD9),
    onSurfaceVariant = Color(0xFF53433E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB59B),
    onPrimary = Color(0xFF5B1A00),
    primaryContainer = Color(0xFF8A2C06),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFE7BDB0),
    secondaryContainer = Color(0xFF5D4036),
    onSecondaryContainer = Color(0xFFFFDBCF),
    tertiary = Color(0xFF80D4D9),
    background = Color(0xFF1A110E),
    surface = Color(0xFF1A110E),
    surfaceContainer = Color(0xFF271D1A),
    surfaceContainerHigh = Color(0xFF322824),
    surfaceContainerLow = Color(0xFF231916),
    surfaceContainerHighest = Color(0xFF3D322F),
    surfaceVariant = Color(0xFF3D322F),
    onSurfaceVariant = Color(0xFFD8C2BB),
)

@Composable
fun LoopTheme(mode: ThemeMode, dynamic: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
