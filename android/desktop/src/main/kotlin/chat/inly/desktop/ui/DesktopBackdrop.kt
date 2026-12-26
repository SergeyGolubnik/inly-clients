/*
 * DesktopBackdrop.kt
 * Inly · Десктоп · Фирменная подложка
 *
 * Что делает: фон, пятна акцента и узор «Контур» под чатом, каналом и пустым окном.
 * Зачем: десктоп узнаётся так же, как телефон (C-0124); плитка и рисование общие с Android.
 * Связи: InlyPattern (кит, токены), kit/inly_pattern.xml, ChatPane, ChannelPane, LinkScreen.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyPattern
import chat.inly.messenger.designsystem.tokens.drawInlyBackdrop

/** Плитка узора: XML читается один раз на приложение. */
private val patternVector by lazy { loadKitVector("inly_pattern") }

/** Фирменная подложка вместо плоского `screenBackground`; [pattern] — насколько виден узор. */
@Composable
fun Modifier.desktopBackdrop(pattern: InlyPattern = InlyPattern.SCREEN): Modifier {
    val colors = InlyDesktop.colors
    if (InlyDesktop.plainBackdrop) return background(colors.screenBackground)
    val tile = rememberVectorPainter(patternVector)
    return drawWithCache { drawInlyBackdrop(tile, colors.screenBackground, colors.accent, pattern) }
}
