package th.lotto.scan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Red40,
    onPrimary = Color.White,
    primaryContainer = Red90,
    onPrimaryContainer = Red10,
    secondary = Gold40,
    onSecondary = Color.White,
    secondaryContainer = Gold90,
    onSecondaryContainer = Gold10,
    tertiary = Gold40,
    onTertiary = Color.White,
    tertiaryContainer = Gold90,
    onTertiaryContainer = Gold10,
    background = Cream,
    onBackground = Ink,
    surface = Cream,
    onSurface = Ink,
    surfaceVariant = CreamVariant,
    onSurfaceVariant = InkVariant,
    // Material 3 cards, the navigation bar and dialogs take their colour from the surfaceContainer* roles;
    // without these they fall back to the baseline lavender-grey.
    surfaceDim = Color(0xFFE8D6D1),
    surfaceBright = Cream,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1EA),
    surfaceContainer = Color(0xFFFCEAE3),
    surfaceContainerHigh = Color(0xFFF7E4DD),
    surfaceContainerHighest = Color(0xFFF1DED7),
    outline = Color(0xFF857370),
    outlineVariant = Color(0xFFD8C2BE),
)

private val DarkColors = darkColorScheme(
    primary = Red80,
    onPrimary = Red20,
    primaryContainer = Red20,
    onPrimaryContainer = Red90,
    secondary = Gold80,
    onSecondary = Gold10,
    secondaryContainer = Gold40,
    onSecondaryContainer = Gold90,
    tertiary = Gold80,
    onTertiary = Gold10,
    tertiaryContainer = Gold40,
    onTertiaryContainer = Gold90,
    background = NightSurface,
    onBackground = NightOn,
    surface = NightSurface,
    onSurface = NightOn,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightOnVariant,
    surfaceDim = NightSurface,
    surfaceBright = Color(0xFF423735),
    surfaceContainerLowest = Color(0xFF150C0B),
    surfaceContainerLow = Color(0xFF231917),
    surfaceContainer = Color(0xFF271D1B),
    surfaceContainerHigh = Color(0xFF322826),
    surfaceContainerHighest = Color(0xFF3D3230),
    outline = Color(0xFFA08C89),
    outlineVariant = Color(0xFF534341),
)

/** App theme: fixed festive red/gold palette (no dynamic colour), follows the system light/dark setting. */
@Composable
fun LottoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = LottoTypography,
        content = content,
    )
}
