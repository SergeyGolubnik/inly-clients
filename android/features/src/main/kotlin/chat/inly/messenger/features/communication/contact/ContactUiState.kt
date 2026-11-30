/*
 * ContactUiState.kt
 * Inly Android · Общение · Контакт · Состояние
 *
 * Что делает: описывает карточку контакта: имя, аватар, статус и открытые вопросы — «Как записать?»,
 * подтверждение блока и удаления.
 * Зачем: экран выбирает по состоянию, что показать; разовые вопросы — поля состояния (conventions §2).
 * Связи: строит ContactViewModel; показывает ContactScreen.
 */

package chat.inly.messenger.features.communication.contact

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.NamePrompt
import chat.inly.messenger.models.communication.AvatarPhoto

/**
 * Состояние карточки контакта.
 *
 * @property isFound контакт есть в списке: нет — карточка закрывается.
 * @property title имя: метка пользователя или «Контакт Inly».
 * @property initials инициалы для аватара без фото.
 * @property photo фото контакта.
 * @property status статус под именем: «Заблокирован», «Удалил данные» или «был в сети»; `null` — нечего показать.
 * @property isBlocked контакт заблокирован.
 * @property isDeleted собеседник удалил свои данные: блок и переименование недоступны.
 * @property canCall контакту можно позвонить: не заблокирован и не удалил данные.
 * @property isBusy идёт операция.
 * @property error текст ошибки последней операции.
 * @property renaming вопрос «Как записать?» («Переименовать»).
 * @property confirmsBlock открыт вопрос «Заблокировать?».
 * @property confirmsDelete открыт вопрос «Удалить контакт?».
 * @property isFinished карточку пора закрыть: контакт удалён.
 */
@Immutable
public data class ContactUiState(
    val isFound: Boolean = true,
    val title: UiText = UiText.Res(R.string.communication_contact_unnamed),
    val initials: String = "",
    val photo: AvatarPhoto? = null,
    val status: UiText? = null,
    val isBlocked: Boolean = false,
    val isDeleted: Boolean = false,
    val canCall: Boolean = true,
    val isBusy: Boolean = false,
    val error: UiText? = null,
    val renaming: NamePrompt? = null,
    val confirmsBlock: Boolean = false,
    val confirmsDelete: Boolean = false,
    val isFinished: Boolean = false,
)
