package com.fengkao.timetable.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import android.app.Activity

private fun lightSchemeOf(): ColorScheme = lightColorScheme(
    primary = BrandGreen,
    onPrimary = Color.White,
    primaryContainer = BrandGreenSoft,
    onPrimaryContainer = InkDark,
    secondary = InkMid,
    background = SageBg,
    onBackground = InkDark,
    surface = CardWhite,
    onSurface = InkDark,
    surfaceVariant = GlassControlColor,
    onSurfaceVariant = InkMid,
    outlineVariant = Hairline,
    error = Color(0xFFD64541),
)

private fun darkSchemeOf(): ColorScheme = darkColorScheme(
    primary = BrandGreen,
    onPrimary = if (IsDark) Color(0xFF0B1A16) else Color(0xFF102441),
    primaryContainer = BrandGreenSoft,
    onPrimaryContainer = InkDark,
    secondary = InkMid,
    background = SageBg,
    onBackground = InkDark,
    surface = CardWhite,
    onSurface = InkDark,
    surfaceVariant = GlassControlColor,
    onSurfaceVariant = InkMid,
    outlineVariant = Hairline,
    error = Color(0xFFFF6B61),
)

// 关闭「仿粗体」合成：部分系统主题字体没有真正的粗体字重，
// 安卓强行加粗会使中文字形笔画重叠、发虚（尤其标题与课程名）。
// 这里统一禁用字体合成，字体有粗体时正常使用，没有时回退到常规字重而非叠加描边。
private val AppTypography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, fontSynthesis = FontSynthesis.None),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, fontSynthesis = FontSynthesis.None),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, fontSynthesis = FontSynthesis.None),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontSynthesis = FontSynthesis.None),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontSynthesis = FontSynthesis.None),
    labelMedium = TextStyle(fontSize = 12.sp, fontSynthesis = FontSynthesis.None),
    labelSmall = TextStyle(fontSize = 11.sp, fontSynthesis = FontSynthesis.None),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** 外观模式：跟随系统 / 固定浅色 / 固定深色。 */
enum class ThemeMode(val stored: String, val label: String) {
    System("system", "跟随系统"),
    Light("light", "浅色"),
    Dark("dark", "深色");

    companion object {
        fun of(stored: String?): ThemeMode = entries.firstOrNull { it.stored == stored } ?: System
    }
}

/** 当前外观偏好，由设置页写入，TimetableTheme 读取。 */
object ThemePreference {
    var mode by mutableStateOf(ThemeMode.System)
    /** 柔釉皮肤 id，默认海盐薄荷 */
    var skinId by mutableStateOf(DefaultSkin.id)
}

@Composable
fun TimetableTheme(content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (ThemePreference.mode) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        ThemeMode.System -> systemDark
    }
    val skinId = ThemePreference.skinId
    val view = LocalView.current
    val context = LocalContext.current
    LaunchedEffect(dark, skinId) {
        updateThemeDark(dark)
        updateThemeSkin(skinId)
        // 强制浅色/深色时同步系统栏图标明暗，避免深色页面配深色状态栏文字。
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = if (dark) darkSchemeOf() else lightSchemeOf(),
        typography = AppTypography,
        shapes = AppShapes,
    ) {
        // 让普通 Text（未显式指定 style）也继承「不做仿粗体」，
        // 避免页面里零散的 fontWeight = Bold 再次触发笔画重叠。
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(fontSynthesis = FontSynthesis.None),
        ) {
            content()
        }
    }
}
