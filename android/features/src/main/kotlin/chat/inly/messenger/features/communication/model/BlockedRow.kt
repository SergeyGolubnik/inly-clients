/*
 * BlockedRow.kt
 * Inly Android · Общение · Модель
 *
 * Что делает: описывает строку «Заблокированных»: контакт или гость по ссылке (блок на 24 часа).
 * Зачем: экран показывает гостей отдельной строкой «Гость по ссылке · блок на 24 ч» (политика UGC Google Play).
 * Связи: строит BlockedViewModel; рисует BlockedScreen.
 */

package chat.inly.messenger.features.communication.model

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText

/**
 * Строка блока.
 *
 * @property blockId идентификатор блока; по нему блок снимается.
 * @property title имя контакта или «Гость по ссылке».
 * @property subtitle вторая строка гостя: «дата · блок на 24 ч»; у контакта `null`.
 * @property initials инициалы для аватара; у гостя пустые.
 */
@Immutable
public data class BlockedRow(
    val blockId: String,
    val title: UiText,
    val subtitle: UiText?,
    val initials: String,
)
