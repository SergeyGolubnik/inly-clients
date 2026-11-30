/*
 * IncomingLinkUiState.kt
 * Inly Android · Общение · Ссылка · Состояние
 *
 * Что делает: описывает экран открытой ссылки `https://inly.chat/c/<код>` или `inly://c/<код>`: проверка,
 * «Добавить в контакты?», отказ, «Как записать?» и «готово».
 * Зачем: ссылка ведёт на приглашение (блок D) или звонок по ссылке (блок E); по виду их не различить — приложение
 * спрашивает сервер (iOS IncomingLinkSheet). Звонок — «Ответить» / «Отклонить».
 * Связи: строит IncomingLinkViewModel; показывает IncomingLinkScreen.
 */

package chat.inly.messenger.features.communication.link

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.NamePrompt

/**
 * Состояние экрана ссылки.
 *
 * @property stage что показано: проверка, приглашение, звонок, отказ.
 * @property title заголовок: «Анна приглашает вас в контакты Inly», «Анна звонит вам через Сову» и т. п.
 * @property failure текст отказа, когда [stage] — [IncomingLinkStage.FAILED].
 * @property isBusy идёт добавление контакта.
 * @property namePrompt вопрос «Как записать?» после добавления.
 * @property isFinished экран пора закрыть.
 */
@Immutable
public data class IncomingLinkUiState(
    val stage: IncomingLinkStage = IncomingLinkStage.LOADING,
    val title: UiText = UiText.Res(R.string.incoming_loading),
    val failure: UiText? = null,
    val isBusy: Boolean = false,
    val namePrompt: NamePrompt? = null,
    val isFinished: Boolean = false,
)
