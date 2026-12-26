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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyTypography

/** Палитра текущей темы; вне `InlyTheme` — тёмная, как на iOS. */
private val LocalSovaColors = staticCompositionLocalOf { InlyColors.dark }

/** Стили текста текущей темы. */
private val LocalSovaTypography = staticCompositionLocalOf { InlyTypography() }

/**
 * Режим чтения (C-0126, ADR-116): поверх системных настроек телефона.
 *
 * @property textScale во сколько раз крупнее системного размера; вместе с системным — не больше [MAX_SCALE].
 * @property highContrast контрастная палитра без узора на фоне.
 * @property boldText жирный текст.
 */
@Immutable
public data class InlyReading(
    val textScale: Float = 1f,
    val highContrast: Boolean = false,
    val boldText: Boolean = false,
) {
    /** Итоговый масштаб шрифта при системном [system]: своё увеличение не выходит за предел, системное не режется. */
    public fun fontScale(system: Float): Float = minOf(system * textScale, maxOf(system, MAX_SCALE))

    /** Предел. */
    public companion object {
        /** Крупнее раскладки не проверены: строки перестают помещаться. */
        public const val MAX_SCALE: Float = 2f
    }
}

/** Режим чтения текущей темы. */
private val LocalSovaReading = staticCompositionLocalOf { InlyReading() }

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

    /** Режим чтения. */
    public val reading: InlyReading
        @Composable
        @ReadOnlyComposable
        get() = LocalSovaReading.current
}

/**
 * Тема приложения. `darkTheme` по умолчанию повторяет тему системы; цвет текста и иконок по умолчанию — основной
 * цвет текста палитры. [reading] — режим чтения; вложенная тема (экран звонка) берёт его у внешней.
 */
@Composable
public fun InlyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reading: InlyReading = InlyTheme.reading,
    content: @Composable () -> Unit,
) {
    // Палитра по теме системы.
    val colors = InlyColors.of(darkTheme, reading.highContrast)
    // Стили текста одни для обеих тем.
    val typography = remember(reading.boldText) { InlyTypography(bold = reading.boldText) }
    // Масштаб уже применён внешней темой — второй раз не умножаем.
    val outer = LocalSovaReading.current
    val system = LocalDensity.current
    val fontScale = if (outer.textScale == reading.textScale) system.fontScale else reading.fontScale(system.fontScale)
    val density = Density(system.density, fontScale)
    CompositionLocalProvider(
        LocalSovaColors provides colors,
        LocalSovaTypography provides typography,
        LocalSovaReading provides reading,
        LocalDensity provides density,
    ) {
        MaterialTheme(colorScheme = materialScheme(colors, darkTheme)) {
            CompositionLocalProvider(LocalContentColor provides colors.textPrimary, content = content)
        }
    }
}

/**
 * Содержимое отдельного окна — листа, диалога, меню: система даёт такому окну свой масштаб шрифта, и размер из
 * режима чтения в нём терялся (C-0126). Оборачивает содержимое КАЖДОГО такого окна.
 */
@Composable
public fun InlyReadingWindow(content: @Composable () -> Unit) {
    val system = LocalDensity.current
    val density = Density(system.density, InlyTheme.reading.fontScale(system.fontScale))
    CompositionLocalProvider(LocalDensity provides density, content = content)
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
