/*
 * UiTextResolver.kt
 * Inly Android · Кит «Sova» · Строки
 *
 * Что делает: превращает UiText в строку внутри Compose — на текущем языке приложения.
 * Зачем: ViewModel отдаёт тексты как UiText, а строку достаёт экран в момент показа: при смене языка текст
 * обновляется сам (.tech/conventions.md §7).
 * Связи: использует UiText.asString из :core; вызывают экраны и превью: `uiText.resolve()`.
 */

package chat.inly.messenger.designsystem.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalResources
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.core.l10n.asString
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews

/** Строка текста интерфейса на текущем языке; пересчитывается при смене языка и конфигурации. */
@Composable
@ReadOnlyComposable
public fun UiText.resolve(): String = asString(LocalResources.current)

@InlyPreviews
@Composable
private fun UiTextResolverPreview() {
    InlyPreviewSurface {
        InlyText(text = UiText.Res(R.string.chat_search_prompt).resolve())
        InlyText(text = UiText.Plural(R.plurals.wallet_tokens, count = 45).resolve())
        InlyText(text = UiText.Res(R.string.paywall_balance_value, UiText.Plural(R.plurals.wallet_tokens, 5)).resolve())
    }
}
