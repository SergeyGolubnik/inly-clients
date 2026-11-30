/*
 * CallUiState.kt
 * Inly Android · Общение · Звонок · Состояние
 *
 * Что делает: описывает экран звонка: стадия, собеседник (имя, инициалы, фото), статус или таймер, ссылка-звонок,
 * панель (микрофон, звук, удержание), плашки, итог звонка и кнопки конца.
 * Зачем: экран не вычисляет ничего сам и не знает про движок; таймер приходит строкой «3:05», длительность в конце —
 * по сохранённой отметке конца, а не по «сейчас» (ERR-0217 iOS).
 * Связи: строит CallViewModel; рисуют CallScreen и views. Аналог на iOS — значения CallViewModel.
 */

package chat.inly.messenger.features.communication.call

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.services.call.CallRoute
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние экрана звонка.
 *
 * @property isIdle звонка нет: экран пора закрыть.
 * @property stage стадия.
 * @property name имя собеседника: метка контакта, «Сова», имя из ссылки или «Гость по ссылке».
 * @property initials инициалы для аватара без фото; пусто — значок человека.
 * @property photo фото контакта; `null` — инициалы.
 * @property status строка под именем, пока таймера нет; `null` — нечего показать.
 * @property elapsed таймер разговора «3:05»; `null` — до ответа.
 * @property linkUrl ссылка-звонок для QR и «Поделиться»; `null` — не звонок по ссылке.
 * @property shareText текст «Поделиться» со ссылкой; `null` — ссылки ещё нет.
 * @property isMuted микрофон выключен.
 * @property isOnHold я на удержании (сотовый поверх): плашка «Продолжить».
 * @property route звук сейчас; `null` — звук не идёт.
 * @property hasHeadset подключена гарнитура: пункт «Гарнитура» в меню «Звук».
 * @property reconnecting плашка «Связь восстанавливается».
 * @property warning предупреждение сервера: «Баланс заканчивается» или «Скоро предел звонка».
 * @property endReason пояснение причины конца или отказа; `null` — обычное завершение.
 * @property duration длительность разговора «Длительность: 3:05»; `null` — на звонок не ответили.
 * @property needsMicrophoneSettings отказ из-за микрофона: кнопка «Открыть настройки».
 * @property recallTitle подпись «Перезвонить»; `null` — перезванивать нельзя.
 * @property canBlockGuest можно заблокировать гостя по ссылке.
 * @property video видео: камеры, кадры собеседника, плашки (этап G).
 */
@Immutable
public data class CallUiState(
    val isIdle: Boolean = true,
    val stage: CallStage = CallStage.CONNECTING,
    val name: UiText = UiText.Res(R.string.call_incoming_unknownName),
    val initials: String = "",
    val photo: AvatarPhoto? = null,
    val status: UiText? = null,
    val elapsed: String? = null,
    val linkUrl: String? = null,
    val shareText: UiText? = null,
    val isMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val route: CallRoute? = null,
    val hasHeadset: Boolean = false,
    val reconnecting: Boolean = false,
    val warning: UiText? = null,
    val endReason: UiText? = null,
    val duration: UiText? = null,
    val needsMicrophoneSettings: Boolean = false,
    val recallTitle: UiText? = null,
    val canBlockGuest: Boolean = false,
    val video: CallVideoUi = CallVideoUi(),
) {
    /** Пункты меню «Звук» в порядке показа. */
    val routes: ImmutableList<CallRoute>
        get() = if (hasHeadset) {
            persistentListOf(CallRoute.EARPIECE, CallRoute.SPEAKER, CallRoute.HEADSET)
        } else {
            persistentListOf(CallRoute.EARPIECE, CallRoute.SPEAKER)
        }
}
