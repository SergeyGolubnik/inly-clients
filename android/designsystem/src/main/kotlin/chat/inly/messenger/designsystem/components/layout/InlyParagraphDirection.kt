/*
 * InlyParagraphDirection.kt
 * Inly Android · Кит «Sova» · Компоненты · Раскладка
 *
 * Что делает: задаёт содержимому направление раскладки по письму текста: реплика на арабском в русском интерфейсе
 * выравнивается вправо, английская в арабском — влево.
 * Зачем: реплики переводчика и фраза для собеседника бывают на другом письме, чем интерфейс; абзац живёт по своему
 * письму (интерфейс на 21 языке). Рисунки и числа этим не зеркалятся — они на координатах.
 * Связи: ScriptDirection (:core) решает направление; используют строки субтитров и фраза для собеседника (:features).
 * Аналог на iOS — View.inlyParagraphDirection.
 */

package chat.inly.messenger.designsystem.components.layout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import chat.inly.messenger.core.util.ScriptDirection
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews

/** Направление раскладки для абзаца [text]: справа налево, если он так пишется, иначе слева направо. */
public fun paragraphLayoutDirection(text: String): LayoutDirection =
    if (ScriptDirection.isRightToLeft(text)) LayoutDirection.Rtl else LayoutDirection.Ltr

/** Показывает [content] с направлением раскладки по письму [text]; выравнивание «в начало» идёт по этому письму. */
@Composable
public fun InlyParagraphDirection(text: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides paragraphLayoutDirection(text), content = content)
}

@InlyPreviews
@Composable
private fun InlyParagraphDirectionPreview() {
    InlyPreviewSurface {
        // Реплики на двух письмах: арабская уходит вправо, английская остаётся слева.
        listOf("مرحبا، كيف حالك؟", "Hello, how are you?").forEach { line ->
            InlyParagraphDirection(text = line) {
                Column(modifier = Modifier.fillMaxWidth()) { InlyText(text = line) }
            }
        }
    }
}
