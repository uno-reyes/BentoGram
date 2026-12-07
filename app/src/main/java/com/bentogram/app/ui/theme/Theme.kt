package com.bentogram.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class BentoExtendedColors(
    val matcha: Color,
    val matchaContainer: Color,
    val peach: Color,
    val peachContainer: Color,
    val taro: Color,
    val taroContainer: Color,
    val berry: Color,
    val berryContainer: Color,
    val water: Color,
    val waterContainer: Color,
    val mutedText: Color,
    val cardBg: Color
)

private val LightExtendedColors = BentoExtendedColors(
    matcha = MatchaSage,
    matchaContainer = MatchaSageContainer,
    peach = SoftPeach,
    peachContainer = SoftPeachContainer,
    taro = TaroLavender,
    taroContainer = TaroLavenderContainer,
    berry = BerryCoral,
    berryContainer = BerryCoralContainer,
    water = WaterBlue,
    waterContainer = WaterBlueContainer,
    mutedText = EspressoMuted,
    cardBg = WarmMilk
)

private val DarkExtendedColors = BentoExtendedColors(
    matcha = PastelMatcha,
    matchaContainer = PastelMatchaContainer,
    peach = PastelPeach,
    peachContainer = PastelPeachContainer,
    taro = PastelTaro,
    taroContainer = PastelTaroContainer,
    berry = PastelBerry,
    berryContainer = PastelBerryContainer,
    water = PastelWaterBlue,
    waterContainer = Color(0xFF1F3645),
    mutedText = WarmIvoryMuted,
    cardBg = EspressoCard
)

private val LightColors = lightColorScheme(
    primary = MatchaSage,
    onPrimary = Color.White,
    primaryContainer = MatchaSageContainer,
    onPrimaryContainer = MatchaSageDark,
    secondary = SoftPeach,
    onSecondary = EspressoText,
    secondaryContainer = SoftPeachContainer,
    onSecondaryContainer = EspressoText,
    tertiary = TaroLavender,
    onTertiary = Color.White,
    tertiaryContainer = TaroLavenderContainer,
    onTertiaryContainer = EspressoText,
    error = BerryCoral,
    onError = Color.White,
    errorContainer = BerryCoralContainer,
    onErrorContainer = EspressoText,
    background = OatCream,
    onBackground = EspressoText,
    surface = WarmMilk,
    onSurface = EspressoText,
    surfaceVariant = SoftBentoSurface,
    onSurfaceVariant = EspressoMuted,
    outline = BentoOutline
)

private val DarkColors = darkColorScheme(
    primary = PastelMatcha,
    onPrimary = DeepCocoaSlate,
    primaryContainer = PastelMatchaContainer,
    onPrimaryContainer = PastelMatcha,
    secondary = PastelPeach,
    onSecondary = DeepCocoaSlate,
    secondaryContainer = PastelPeachContainer,
    onSecondaryContainer = PastelPeach,
    tertiary = PastelTaro,
    onTertiary = DeepCocoaSlate,
    tertiaryContainer = PastelTaroContainer,
    onTertiaryContainer = PastelTaro,
    error = PastelBerry,
    onError = DeepCocoaSlate,
    errorContainer = PastelBerryContainer,
    onErrorContainer = PastelBerry,
    background = DeepCocoaSlate,
    onBackground = WarmIvoryText,
    surface = EspressoCard,
    onSurface = WarmIvoryText,
    surfaceVariant = EspressoSurfaceVariant,
    onSurfaceVariant = WarmIvoryMuted,
    outline = DarkOutline
)

val LocalBentoColors = staticCompositionLocalOf { LightExtendedColors }
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun BentoGramTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(
        LocalBentoColors provides extended,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BentoTypography,
            content = content
        )
    }
}
