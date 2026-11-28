package com.gabryelski.wraptrap.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object WrapColors {
    val Background = Color(0xFF0B0F14)
    val Surface = Color(0xFF151B23)
    val SurfaceFocused = Color(0xFF243142)
    val Outline = Color(0xFF2B3644)
    val OnSurface = Color(0xFFE8EDF2)
    val OnSurfaceDim = Color(0xFF8D99A8)
    val Green = Color(0xFF2EE66B)
    val Red = Color(0xFFFF4B3E)
    val Blue = Color(0xFF4DA3FF)
    val Pink = Color(0xFFFF6EC7)
    val Focus = Color(0xFFFFFFFF)
    val Board = Color(0xFF000000)
    val Dot = Color(0xFF555555)
}

/** Title-safe area: TVs may crop ~5% of the picture at the edges (overscan). */
val TvSafePadding = PaddingValues(horizontal = 48.dp, vertical = 27.dp)

fun Modifier.tvSafe() = padding(TvSafePadding)

private val TvTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Black,
        fontSize = 64.sp,
        letterSpacing = 6.sp,
    ),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 32.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 20.sp),
    bodyLarge = TextStyle(fontSize = 20.sp),
    bodyMedium = TextStyle(fontSize = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 18.sp),
)

@Composable
fun WrapTrapTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = WrapColors.Green,
            onPrimary = Color.Black,
            background = WrapColors.Background,
            onBackground = WrapColors.OnSurface,
            surface = WrapColors.Surface,
            onSurface = WrapColors.OnSurface,
            error = WrapColors.Red,
        ),
        typography = TvTypography,
        content = content,
    )
}
