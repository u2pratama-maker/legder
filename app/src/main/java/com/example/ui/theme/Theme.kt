package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class LedgerSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val cardBorder: Color,
)

private val LightSemanticColors = LedgerSemanticColors(
    income = IncomeSemanticLight,
    incomeContainer = ForestContainer,
    expense = ExpenseSemanticLight,
    expenseContainer = TerracottaContainer,
    warning = WarningAmberLight,
    cardBorder = OutlineSubtleLight,
)

private val DarkSemanticColors = LedgerSemanticColors(
    income = IncomeSemanticDark,
    incomeContainer = JadeContainerDark,
    expense = ExpenseSemanticDark,
    expenseContainer = CoralContainerDark,
    warning = WarningAmberDark,
    cardBorder = OutlineSubtleDark,
)

val LocalLedgerColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = ForestContainer,
    onPrimaryContainer = OnForestContainer,
    secondary = SlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = OnSlateContainer,
    tertiary = TerracottaAccent,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = OnTerracottaContainer,
    background = AlabasterBg,
    onBackground = InkPrimary,
    surface = PureCard,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PureCard,
    surfaceContainerLow = SoftSageSurface,
    surfaceContainer = SurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineSubtleLight,
    error = TerracottaAccent,
    onError = Color.White,
    errorContainer = TerracottaContainer,
    onErrorContainer = OnTerracottaContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary = JadePrimaryDark,
    onPrimary = OnJadeDark,
    primaryContainer = JadeContainerDark,
    onPrimaryContainer = OnJadeContainerDark,
    secondary = MistSecondaryDark,
    onSecondary = Color(0xFF10201A),
    secondaryContainer = MistContainerDark,
    onSecondaryContainer = OnMistContainerDark,
    tertiary = CoralAccentDark,
    onTertiary = OnCoralDark,
    tertiaryContainer = CoralContainerDark,
    onTertiaryContainer = OnCoralContainerDark,
    background = ObsidianBg,
    onBackground = ChalkInk,
    surface = CharcoalCard,
    onSurface = ChalkInk,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = MutedMossInk,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CharcoalCard,
    surfaceContainer = ElevatedMoss,
    outline = OutlineDark,
    outlineVariant = OutlineSubtleDark,
    error = CoralAccentDark,
    onError = OnCoralDark,
    errorContainer = CoralContainerDark,
    onErrorContainer = OnCoralContainerDark,
)

val LedgerlyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LedgerlyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalLedgerColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LedgerlyTypography,
            shapes = LedgerlyShapes,
            content = content,
        )
    }
}

object LedgerTheme {
    val colors: LedgerSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLedgerColors.current
}
