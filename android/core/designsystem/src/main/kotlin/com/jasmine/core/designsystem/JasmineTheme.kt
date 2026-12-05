package com.jasmine.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 参考 ChatGPT Android 的中性配色：浅色页面、灰底气泡、黑色操作元素。
private val LightColors = lightColorScheme(
    primary = Color(0xFF0D0D0D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF4F4F4),
    onPrimaryContainer = Color(0xFF0D0D0D),
    secondary = Color(0xFF5D5D5D),
    onSecondary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0D0D0D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D0D0D),
    surfaceVariant = Color(0xFFF4F4F4),
    onSurfaceVariant = Color(0xFF6B6B6B),
    outlineVariant = Color(0xFFE5E5E5),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF0D0D0D),
    primaryContainer = Color(0xFF2F2F2F),
    onPrimaryContainer = Color(0xFFECECEC),
    secondary = Color(0xFFB4B4B4),
    onSecondary = Color(0xFF0D0D0D),
    background = Color(0xFF0D0D0D),
    onBackground = Color(0xFFECECEC),
    surface = Color(0xFF0D0D0D),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF2F2F2F),
    onSurfaceVariant = Color(0xFFA9A9A9),
    outlineVariant = Color(0xFF3A3A3A),
)

@Composable
fun JasmineTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
