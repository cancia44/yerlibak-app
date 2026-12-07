package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class YerliBakExtraColors(
    val boycottAccent: Color,
    val boycottContainer: Color,
    val onBoycottContainer: Color,
    val localAccent: Color,
    val localContainer: Color,
    val onLocalContainer: Color,
    val warningAccent: Color,
    val warningContainer: Color,
    val cardBorder: Color,
    val inputBorder: Color,
    val subtleSurface: Color
)

private val LightExtraColors = YerliBakExtraColors(
    boycottAccent = BoycottRedLight,
    boycottContainer = BoycottContainerLight,
    onBoycottContainer = BoycottOnContainerLight,
    localAccent = LocalGreenLight,
    localContainer = LocalContainerLight,
    onLocalContainer = LocalOnContainerLight,
    warningAccent = WarningAmberLight,
    warningContainer = WarningContainerLight,
    cardBorder = HairlineLight,
    inputBorder = InputBorderLight,
    subtleSurface = SoftMintSurfaceLight
)

private val DarkExtraColors = YerliBakExtraColors(
    boycottAccent = BoycottRedDark,
    boycottContainer = BoycottContainerDark,
    onBoycottContainer = BoycottOnContainerDark,
    localAccent = LocalGreenDark,
    localContainer = LocalContainerDark,
    onLocalContainer = LocalOnContainerDark,
    warningAccent = WarningAmberDark,
    warningContainer = WarningContainerDark,
    cardBorder = HairlineDark,
    inputBorder = HairlineDark,
    subtleSurface = ElevatedDark
)

val LocalYerliBakColors = staticCompositionLocalOf { LightExtraColors }

private val DarkColorScheme = darkColorScheme(
    primary = MintLuminous,
    onPrimary = Color(0xFF042F22),
    primaryContainer = Color(0xFF0D4A38),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = MintSoft,
    onSecondary = Color(0xFF063728),
    secondaryContainer = ElevatedDark,
    onSecondaryContainer = InkPrimaryDark,
    tertiary = WarningAmberDark,
    background = ObsidianBg,
    onBackground = InkPrimaryDark,
    surface = CharcoalCardDark,
    onSurface = InkPrimaryDark,
    surfaceVariant = ElevatedDark,
    onSurfaceVariant = InkSecondaryDark,
    outline = HairlineDark,
    error = BoycottRedDark,
    errorContainer = BoycottContainerDark,
    onErrorContainer = BoycottOnContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = LocalContainerLight,
    onPrimaryContainer = LocalOnContainerLight,
    secondary = EmeraldVibrant,
    onSecondary = Color.White,
    secondaryContainer = SoftMintSurfaceLight,
    onSecondaryContainer = InkPrimaryLight,
    tertiary = WarningAmberLight,
    background = AlabasterBg,
    onBackground = InkPrimaryLight,
    surface = PureCardLight,
    onSurface = InkPrimaryLight,
    surfaceVariant = SoftMintSurfaceLight,
    onSurfaceVariant = InkSecondaryLight,
    outline = InputBorderLight,
    outlineVariant = HairlineLight,
    error = BoycottRedLight,
    errorContainer = BoycottContainerLight,
    onErrorContainer = BoycottOnContainerLight
)

val YerliBakShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YerliBakTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalYerliBakColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = YerliBakShapes,
            content = content
        )
    }
}
