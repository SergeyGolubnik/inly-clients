/*
 * InlyBackdrop.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: фирменная подложка экрана — фон, пятна акцента и узор «Контур».
 * Зачем: приложение узнаётся с первого взгляда, пустой экран не выглядит пустым; рисунок не мешает чтению.
 * Связи: InlyPattern (рисование), InlyScreenScaffold, экраны чата и канала; аналог iOS — InlyBackdrop.swift.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import chat.inly.messenger.designsystem.R
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyPattern
import chat.inly.messenger.designsystem.tokens.drawInlyBackdrop

/**
 * Подложка переписки: узор ярче, а полосы под системными панелями ровные — они продолжают шапку и поле ввода.
 */
@Composable
public fun Modifier.inlyChatBackdrop(): Modifier {
    val bar = InlyTheme.colors.screenBackground
    val insets = WindowInsets.safeDrawing
    return inlyBackdrop(InlyPattern.CHAT).drawBehind {
        val bottom = insets.getBottom(this).toFloat()
        drawRect(bar, size = Size(size.width, insets.getTop(this).toFloat()))
        drawRect(bar, topLeft = Offset(0f, size.height - bottom), size = Size(size.width, bottom))
    }
}

/** Фирменная подложка вместо плоского `screenBackground`; [pattern] — насколько виден узор. */
@Composable
public fun Modifier.inlyBackdrop(pattern: InlyPattern = InlyPattern.SCREEN): Modifier {
    // Палитра темы и плитка узора.
    val colors = InlyTheme.colors
    // «Высокий контраст»: ровный фон без узора.
    if (InlyTheme.reading.highContrast) return background(colors.screenBackground)
    val tile = painterResource(R.drawable.inly_pattern)
    return drawWithCache { drawInlyBackdrop(tile, colors.screenBackground, colors.accent, pattern) }
}
