/*
 * InlyTheme.kt
 * Inly Android · Кит «Sova» · Тема
 *
 * Что делает: задаёт тему приложения — палитру (тёмную или светлую по теме системы) и стили текста — и отдаёт их
 * экранам через `InlyTheme.colors` и `InlyTheme.typography`.
 * Зачем: единственное место, где живёт тема Material 3: экраны видят только токены кита (правило R3).
 * Связи: оборачивает всё содержимое Activity и каждое превью (InlyPreviewSurface); палитры — InlyColors, стили —
 * InlyTypography; остальные токены (InlySpacing, InlyRadius, InlySize…) от темы не зависят и берутся напрямую.
 */

package chat.inly.messenger.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyTypography

/** Палитра текущей темы; вне `InlyTheme` — тёмная, как на iOS. */
private val LocalSovaColors = staticCompositionLocalOf { InlyColors.dark }

/** Стили текста текущей темы. */
private val LocalSovaTypography = staticCompositionLocalOf { InlyTypography() }

/** Доступ к токенам темы: `InlyTheme.colors.accent`, `InlyTheme.typography.headline`. */
public object InlyTheme {
    /** Цвета текущей темы. */
    public val colors: InlyColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSovaColors.current

    /** Стили текста текущей темы. */
    public val typography: InlyTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalSovaTypography.current
}

/**
 * Тема приложения. `darkTheme` по умолчанию повторяет тему системы; цвет текста и иконок по умолчанию — основной
 * цвет текста палитры.
 */
@Composable
public fun InlyTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    // Палитра по теме системы.
    val colors = if (darkTheme) InlyColors.dark else InlyColors.light
    // Стили текста одни для обеих тем: создаются один раз.
    val typography = remember { InlyTypography() }
    CompositionLocalProvider(LocalSovaColors provides colors, LocalSovaTypography provides typography) {
        MaterialTheme(colorScheme = materialScheme(colors, darkTheme)) {
            CompositionLocalProvider(LocalContentColor provides colors.textPrimary, content = content)
        }
    }
}

/**
 * Схема Material 3 из палитры кита: компоненты Material внутри кита (кнопки, поля, переключатели) получают
 * цвета бренда, даже если компонент кита не задал их явно.
 */
private fun materialScheme(colors: InlyColors, darkTheme: Boolean): ColorScheme {
    // Основа — стандартная схема нужной яркости; роли, заметные в компонентах кита, заменены цветами палитры.
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        secondary = colors.accent,
        onSecondary = colors.onAccent,
        secondaryContainer = colors.controlFill,
        onSecondaryContainer = colors.textPrimary,
        background = colors.screenBackground,
        onBackground = colors.textPrimary,
        surface = colors.screenBackground,
        onSurface = colors.textPrimary,
        onSurfaceVariant = colors.textSecondary,
        error = colors.error,
        outline = colors.textSecondary,
        outlineVariant = colors.surfaceCardStroke,
    )
}

@InlyPreviews
@Composable
private fun InlyThemePreview() {
    InlyTheme {
        InlyText(text = InlyTheme.typography.fontFamily.toString(), color = InlyTheme.colors.accent)
    }
}
