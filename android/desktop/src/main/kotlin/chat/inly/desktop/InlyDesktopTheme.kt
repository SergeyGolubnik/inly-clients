// Тема десктопа: те же токены кита, что на Android (InlyColors, InlyTypography), поверх Material 3.
package chat.inly.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyTypography

private val LocalColors = staticCompositionLocalOf { InlyColors.dark }
private val LocalTypography = staticCompositionLocalOf { InlyTypography() }

/** Доступ к палитре и шрифтам кита внутри [InlyDesktopTheme]. */
object InlyDesktop {
    val colors: InlyColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val typography: InlyTypography @Composable @ReadOnlyComposable get() = LocalTypography.current
}

/** Тема по системе; схема Material — как в Android-ките (theme/InlyTheme.kt). */
@Composable
fun InlyDesktopTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) InlyColors.dark else InlyColors.light
    val typography = remember { InlyTypography() }
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = colors.accent, onPrimary = colors.onAccent,
        secondary = colors.accent, onSecondary = colors.onAccent,
        secondaryContainer = colors.controlFill, onSecondaryContainer = colors.textPrimary,
        background = colors.screenBackground, onBackground = colors.textPrimary,
        surface = colors.screenBackground, onSurface = colors.textPrimary,
        onSurfaceVariant = colors.textSecondary, error = colors.error,
        outline = colors.textSecondary, outlineVariant = colors.surfaceCardStroke,
    )
    CompositionLocalProvider(LocalColors provides colors, LocalTypography provides typography) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalContentColor provides colors.textPrimary, content = content)
        }
    }
}
