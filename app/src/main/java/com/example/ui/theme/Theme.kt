package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppThemeMode

// FMD brand palette faithfully preserved from fmd-android-v0.17.1
val FmdGreenPrimary = Color(0xFF006C0F)
val FmdGreenContainer = Color(0xFF278627)
val FmdGreenSecondary = Color(0xFF006E1C)
val FmdGreenSecondaryContainer = Color(0xFF4CB050)
val FmdLightBg = Color(0xFFF6FBEF)
val FmdLightSurfaceVar = Color(0xFFDBE6D3)
val FmdLightOnSurface = Color(0xFF181D16)
val FmdLightOnSurfaceVar = Color(0xFF3F4A3C)
val FmdLightOutline = Color(0xFF6F7A6A)
val FmdLightOutlineVar = Color(0xFFBFCAB8)

val FmdDarkPrimary = Color(0xFF7DDC71)
val FmdDarkOnPrimary = Color(0xFF003A04)
val FmdDarkPrimaryContainer = Color(0xFF47A441)
val FmdDarkBg = Color(0xFF0F150E)
val FmdDarkSurfaceVar = Color(0xFF3F4A3C)
val FmdDarkOnSurface = Color(0xFFDFE4D8)
val FmdDarkOnSurfaceVar = Color(0xFFBFCAB8)
val FmdDarkOutline = Color(0xFF899483)

// Emergency Stolen Mode semantic accent
val AlertCrimson = Color(0xFFB3261E)
val AlertCrimsonDark = Color(0xFF601410)
val AlertCrimsonLight = Color(0xFFFFDAD6)
val AlertAmber = Color(0xFFE68A00)

private val FmdLightColors = lightColorScheme(
    primary = FmdGreenPrimary,
    onPrimary = Color.White,
    primaryContainer = FmdGreenContainer,
    onPrimaryContainer = Color(0xFFF8FFF0),
    secondary = FmdGreenSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDEEC9),
    onSecondaryContainer = Color(0xFF003D0B),
    tertiary = FmdGreenPrimary,
    onTertiary = Color.White,
    error = AlertCrimson,
    onError = Color.White,
    errorContainer = AlertCrimsonLight,
    onErrorContainer = Color(0xFF410002),
    background = FmdLightBg,
    onBackground = FmdLightOnSurface,
    surface = FmdLightBg,
    onSurface = FmdLightOnSurface,
    surfaceVariant = FmdLightSurfaceVar,
    onSurfaceVariant = FmdLightOnSurfaceVar,
    outline = FmdLightOutline,
    outlineVariant = FmdLightOutlineVar,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F6E9),
    surfaceContainer = Color(0xFFEAF0E3),
    surfaceContainerHigh = Color(0xFFE4EADE),
    surfaceContainerHighest = Color(0xFFDFE4D8)
)

private val FmdDarkColors = darkColorScheme(
    primary = FmdDarkPrimary,
    onPrimary = FmdDarkOnPrimary,
    primaryContainer = FmdDarkPrimaryContainer,
    onPrimaryContainer = Color(0xFF001701),
    secondary = Color(0xFF77DC76),
    onSecondary = Color(0xFF00390A),
    secondaryContainer = Color(0xFF1F5422),
    onSecondaryContainer = Color(0xFFCDEEC9),
    tertiary = FmdDarkPrimary,
    onTertiary = FmdDarkOnPrimary,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = AlertCrimsonLight,
    background = FmdDarkBg,
    onBackground = FmdDarkOnSurface,
    surface = FmdDarkBg,
    onSurface = FmdDarkOnSurface,
    surfaceVariant = FmdDarkSurfaceVar,
    onSurfaceVariant = FmdDarkOnSurfaceVar,
    outline = FmdDarkOutline,
    outlineVariant = FmdDarkSurfaceVar,
    surfaceContainerLowest = Color(0xFF0A1009),
    surfaceContainerLow = Color(0xFF181D16),
    surfaceContainer = Color(0xFF1C211A),
    surfaceContainerHigh = Color(0xFF262C24),
    surfaceContainerHighest = Color(0xFF31362E)
)

val DisplayFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val FmdTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun FmdTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColors: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> FmdDarkColors
        else -> FmdLightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FmdTypography,
        content = content
    )
}
