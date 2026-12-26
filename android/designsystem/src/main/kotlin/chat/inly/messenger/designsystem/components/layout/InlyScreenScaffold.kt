/*
 * InlyScreenScaffold.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: каркас экрана вкладки — фон экрана, прокручиваемый столбец с отступом 24, читаемая ширина, отступы
 * от системных панелей.
 * Зачем: экраны не собирают прокрутку, фон и отступы сами; при targetSdk 35+ экран рисуется под системными
 * панелями, и каркас сам отступает от них.
 * Связи: используют экраны «Разговор», «Перевод», «Баланс»; аналог iOS — InlyScreenScaffold.swift.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.text.InlyHeroTitle
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Каркас экрана вкладки: секции столбцом с промежутком `spacing` (24 у «Разговора», 20 у «Перевода») на фоне
 * экрана, с прокруткой.
 */
@Composable
public fun InlyScreenScaffold(
    modifier: Modifier = Modifier,
    spacing: Dp = InlySpacing.screen,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .inlyBackdrop()
            .statusBarScrim()
            .dismissesKeyboard()
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = InlySpacing.screenSide, vertical = InlySpacing.screenPadding)
                .inlyReadableWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/** Полоса цвета фона под часами телефона: прокрученный текст не накладывается на них (C-0126). */
@Composable
private fun Modifier.statusBarScrim(): Modifier {
    val color = InlyTheme.colors.screenBackground
    val insets = WindowInsets.safeDrawing
    return drawWithContent {
        drawContent()
        drawRect(color, size = Size(size.width, insets.getTop(this).toFloat()))
    }
}

@InlyPreviews
@Composable
private fun InlyScreenScaffoldPreview() {
    InlyTheme {
        InlyScreenScaffold {
            InlyHeroTitle(
                title = stringResource(R.string.chat_list_title),
                subtitle = stringResource(R.string.settings_profile_header),
            )
            InlyPrimaryButton(
                title = stringResource(R.string.chat_list_newChat),
                onClick = {},
                icon = InlyIcon.START,
            )
        }
    }
}
