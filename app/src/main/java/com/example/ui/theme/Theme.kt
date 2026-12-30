package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ClinicDarkPrimary,
    onPrimary = ClinicDarkOnPrimary,
    primaryContainer = ClinicDarkPrimaryContainer,
    onPrimaryContainer = ClinicDarkOnPrimaryContainer,
    secondary = ClinicDarkSecondary,
    onSecondary = ClinicDarkOnSecondary,
    secondaryContainer = ClinicDarkSecondaryContainer,
    onSecondaryContainer = ClinicDarkOnSecondaryContainer,
    tertiary = ClinicDarkTertiary,
    onTertiary = ClinicDarkOnTertiary,
    tertiaryContainer = ClinicDarkTertiaryContainer,
    onTertiaryContainer = ClinicDarkOnTertiaryContainer,
    error = ClinicDarkError,
    onError = ClinicDarkOnError,
    errorContainer = ClinicDarkErrorContainer,
    onErrorContainer = ClinicDarkOnErrorContainer,
    background = ClinicDarkBackground,
    onBackground = ClinicDarkOnSurface,
    surface = ClinicDarkSurface,
    onSurface = ClinicDarkOnSurface,
    surfaceVariant = ClinicDarkSurfaceVariant,
    onSurfaceVariant = ClinicDarkOnSurfaceVariant,
    outline = ClinicDarkOutline,
    outlineVariant = ClinicDarkOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = ClinicNavyPrimary,
    onPrimary = ClinicNavyOnPrimary,
    primaryContainer = ClinicSilverContainer,
    onPrimaryContainer = ClinicSilverOnContainer,
    secondary = ClinicEmeraldSecondary,
    onSecondary = ClinicEmeraldOnSecondary,
    secondaryContainer = ClinicEmeraldContainer,
    onSecondaryContainer = ClinicEmeraldOnContainer,
    tertiary = ClinicAmberTertiary,
    onTertiary = ClinicAmberOnTertiary,
    tertiaryContainer = ClinicAmberContainer,
    onTertiaryContainer = ClinicAmberOnContainer,
    error = ClinicCoralError,
    onError = ClinicCoralOnError,
    errorContainer = ClinicCoralContainer,
    onErrorContainer = ClinicCoralOnContainer,
    background = ClinicPorcelainBackground,
    onBackground = ClinicOnSurface,
    surface = ClinicSurface,
    onSurface = ClinicOnSurface,
    surfaceVariant = ClinicSurfaceVariant,
    onSurfaceVariant = ClinicOnSurfaceVariant,
    outline = ClinicOutline,
    outlineVariant = ClinicOutlineVariant,
)

val ClinicShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun ClinicCareTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = ClinicShapes,
        content = content,
    )
}
