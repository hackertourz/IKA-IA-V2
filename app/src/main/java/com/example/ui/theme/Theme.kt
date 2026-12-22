package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IkaDarkColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = ObsidianBlack,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldBright,
    secondary = GoldBright,
    onSecondary = ObsidianBlack,
    secondaryContainer = UserBubbleSurface,
    onSecondaryContainer = IvoryText,
    tertiary = GoldDeep,
    onTertiary = IvoryText,
    background = ObsidianBlack,
    onBackground = IvoryText,
    surface = CharcoalSurface,
    onSurface = IvoryText,
    surfaceVariant = ElevatedSurface,
    onSurfaceVariant = WarmMutedText,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DrawerSurface,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = InputDockSurface,
    surfaceContainerHighest = UserBubbleSurface,
    outline = GoldHairline,
    outlineVariant = GoldOutlineSubtle,
    error = TerracottaError,
    onError = ObsidianBlack,
    errorContainer = TerracottaContainer,
    onErrorContainer = IvoryText
)

private val IkaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun IkaIaTheme(
    largeText: Boolean = false,
    content: @Composable () -> Unit
) {
    val scale = if (largeText) 1.18f else 1.0f
    MaterialTheme(
        colorScheme = IkaDarkColorScheme,
        typography = buildIkaTypography(scale),
        shapes = IkaShapes,
        content = content
    )
}
