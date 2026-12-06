package com.jasmine.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

// 参考 ChatGPT Android 的中性配色：浅色页面、灰底气泡、黑色操作元素。
private val LightColors = lightColorScheme(
    primary = Color(0xFF0D0D0D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF4F4F4),
    onPrimaryContainer = Color(0xFF0D0D0D),
    secondary = Color(0xFF5D5D5D),
    onSecondary = Color.White,
    // 页面底色沿用参考工程的浅蓝灰，卡片用白色浮在它上面
    background = Color(0xFFF7F9FE),
    onBackground = Color(0xFF0D0D0D),
    surface = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D0D0D),
    surfaceVariant = Color(0xFFF4F4F4),
    onSurfaceVariant = Color(0xFF6B6B6B),
    // 浮层与卡片的细描边，同参考工程
    outlineVariant = Color(0xFFE3E8F7),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF0D0D0D),
    primaryContainer = Color(0xFF2F2F2F),
    onPrimaryContainer = Color(0xFFECECEC),
    secondary = Color(0xFFB4B4B4),
    onSecondary = Color(0xFF0D0D0D),
    background = Color(0xFF17191D),
    onBackground = Color(0xFFECECEC),
    // 面板比页底略亮一档，卡片与悬浮按钮才不会像「洞」
    surface = Color(0xFF1B1C20),
    surfaceContainerLow = Color(0xFF1B1C20),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF2F2F2F),
    onSurfaceVariant = Color(0xFFA9A9A9),
    outlineVariant = Color(0xFF3D3D3F),
)

@Composable
fun JasmineTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = colors) {
        // 页面底色由主题统一绘制，各页面不再自己上色，换主题时整页一致。
        Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
            content()
        }
    }
}
