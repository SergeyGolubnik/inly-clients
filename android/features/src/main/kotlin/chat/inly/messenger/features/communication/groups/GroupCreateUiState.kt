/*
 * GroupCreateUiState.kt
 * Inly Android · Общение · Группы · Состояние создания
 *
 * Что делает: описывает создание группы: мои контакты с отметками, шаг (контакты или название), введённое название,
 * занятость и отказ.
 * Зачем: экран выбирает по состоянию, какой шаг показать, и не знает про сервер и шифрование (conventions §2).
 * Связи: строит GroupCreateViewModel; показывает GroupCreateScreen.
 */

package chat.inly.messenger.features.communication.groups

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние создания группы.
 *
 * @property contacts мои контакты для выбора: заблокированные и удалившие данные не показываются.
 * @property step текущий шаг: выбор контактов или название.
 * @property title название группы, как его вводят.
 * @property isChannel создаётся канал (C-0073), а не группа.
 * @property canChooseChannel переключатель «Канал» доступен: сервис каналов есть в сборке.
 * @property isBusy идёт создание на сервере.
 * @property error текст отказа последней операции; `null` — ошибки нет.
 * @property chatKey ключ чата созданной группы; `null` — группы ещё нет.
 */
@Immutable
public data class GroupCreateUiState(
    val contacts: ImmutableList<Choice> = persistentListOf(),
    val step: Step = Step.MEMBERS,
    val title: String = "",
    val isChannel: Boolean = false,
    val canChooseChannel: Boolean = false,
    val isBusy: Boolean = false,
    val error: UiText? = null,
    val chatKey: String? = null,
) {
    /** «Далее» доступно всегда: группа или канал без участников — остальные приходят по ссылке (как на iOS). */
    public val canContinue: Boolean get() = true

    /** Название введено и создание не идёт: «Создать» доступно. */
    public val canCreate: Boolean get() = title.isNotBlank() && !isBusy

    /**
     * Контакт в списке выбора.
     *
     * @property id идентификатор контакта.
     * @property title имя: метка телефона или «Контакт Inly».
     * @property initials инициалы для аватара без фото.
     * @property selected контакт отмечен.
     */
    @Immutable
    public data class Choice(val id: String, val title: UiText, val initials: String, val selected: Boolean)

    /** Шаг создания группы. */
    public enum class Step {
        /** Выбор контактов. */
        MEMBERS,

        /** Название группы. */
        TITLE,
    }
}
