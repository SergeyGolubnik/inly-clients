/*
 * InlyReadableWidth.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: модификатор читаемой ширины — содержимое занимает всю ширину, но не шире 720 dp, и стоит по центру.
 * Зачем: на планшете и раскрытом складном телефоне карточки не растягиваются на весь экран.
 * Связи: используют InlyScreenScaffold и InlySheetScaffold; аналог iOS — `.inlyReadableWidth()`.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.tokens.InlySize

/** Колонка шириной до 720 dp по центру широкого экрана; на телефоне — вся ширина. */
public fun Modifier.inlyReadableWidth(): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = InlySize.readableWidth)
    .fillMaxWidth()
