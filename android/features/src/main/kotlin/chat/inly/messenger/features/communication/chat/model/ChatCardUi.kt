/*
 * ChatCardUi.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: данные карточек ленты: отметка «Я дома / доехал» (C-0121) и геопозиция (C-0118).
 * Зачем: формат времени и правила готовит ChatRowBuilder, экран только рисует.
 * Связи: ChatMessageRow; рисуют ChatArrivalCard, ChatLocationCard и ChatLocationViewer.
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.SosKind

/**
 * Карточка отметки.
 *
 * @property kind вид: значок.
 * @property phrase фраза отправителя на его языке.
 * @property time местное время отправителя.
 */
@Immutable
public data class ChatArrivalUi(val kind: ArrivalKind, val phrase: String, val time: UiText)

/**
 * Карточка SOS (C-0117).
 *
 * @property kind SOS или отбой.
 * @property ended по этому SOS пришёл отбой.
 * @property time местное время отправителя.
 */
@Immutable
public data class ChatSosUi(val kind: SosKind, val ended: Boolean, val time: UiText)

/**
 * Карточка геопозиции.
 *
 * @property live трансляция, а не разовая точка.
 * @property ended трансляция закончилась: координат нет.
 * @property latitude широта; `null` — показывать нечего.
 * @property longitude долгота.
 * @property accuracy радиус точности, метры.
 * @property at когда получена точка, секунды Unix.
 * @property title «Геопозиция» или «Трансляция геопозиции».
 * @property details строки под названием: срок, свежесть, точность.
 */
@Immutable
public data class ChatLocationUi(
    val live: Boolean,
    val ended: Boolean,
    val latitude: Double?,
    val longitude: Double?,
    val accuracy: Int?,
    val at: Long,
    val title: UiText,
    val details: List<UiText>,
) {
    /** Есть что показать на карте. */
    val hasPoint: Boolean get() = latitude != null && longitude != null
}
