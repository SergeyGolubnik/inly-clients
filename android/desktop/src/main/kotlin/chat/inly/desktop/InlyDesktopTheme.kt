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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyTypography
import chat.inly.messenger.services.settings.ReadingSettings

private val LocalColors = staticCompositionLocalOf { InlyColors.dark }
private val LocalTypography = staticCompositionLocalOf { InlyTypography() }

/** Доступ к палитре и шрифтам кита внутри [InlyDesktopTheme]. */
/** «Высокий контраст»: фон без узора. */
private val LocalPlain = staticCompositionLocalOf { false }

object InlyDesktop {
    /** Фон без узора. */
    val plainBackdrop: Boolean @Composable @ReadOnlyComposable get() = LocalPlain.current
    val colors: InlyColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val typography: InlyTypography @Composable @ReadOnlyComposable get() = LocalTypography.current
}

/** Тема по системе; схема Material — как в Android-ките (theme/InlyTheme.kt). */
@Composable
fun InlyDesktopTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reading: ReadingSettings = ReadingSettings(),
    content: @Composable () -> Unit,
) {
    val colors = InlyColors.of(darkTheme, reading.highContrast)
    val typography = remember(reading.boldText) { InlyTypography(bold = reading.boldText) }
    // Режим чтения (C-0126): крупнее весь текст окна.
    val system = LocalDensity.current
    val density = Density(system.density, system.fontScale * reading.textSize.scale)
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
    CompositionLocalProvider(LocalColors provides colors, LocalTypography provides typography, LocalPlain provides reading.highContrast, LocalDensity provides density) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalContentColor provides colors.textPrimary, content = content)
        }
    }
}
