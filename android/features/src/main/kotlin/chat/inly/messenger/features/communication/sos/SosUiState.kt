/*
 * SosUiState.kt
 * Inly Android · Экраны · SOS
 *
 * Что делает: состояние экрана SOS близким (C-0117).
 * Зачем: экран рисует только готовые имена и состояния.
 * Связи: собирает SosViewModel, рисует SosScreen.
 */

package chat.inly.messenger.features.communication.sos

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.sos.SosPlace
import chat.inly.messenger.services.sos.SosStatus

/**
 * Состояние экрана SOS.
 *
 * @property isLoaded настройки прочитаны.
 * @property choices контакты для выбора.
 * @property withPlace прикладывать точку.
 * @property placeDenied точка нужна, но разрешения нет.
 * @property secondsLeft отсчёт; `null` — не идёт.
 * @property alert отправленный SOS; `null` — нет.
 * @property button показывать кнопку в «Чатах».
 * @property live сразу включать трансляцию местоположения.
 */
@Immutable
public data class SosUiState(
    val isLoaded: Boolean = false,
    val choices: List<Person> = emptyList(),
    val withPlace: Boolean = false,
    val placeDenied: Boolean = false,
    val secondsLeft: Int? = null,
    val alert: Alert? = null,
    val button: Boolean = true,
    val live: Boolean = false,
) {
    /** Кто получит. */
    val chosen: List<Person> get() = choices.filter { it.chosen }

    /** Идёт отсчёт или SOS без отбоя. */
    val isActive: Boolean get() = secondsLeft != null || alert?.ended == false

    /** Кнопка в «Чатах»: есть кому слать или SOS не закрыт. Идущий SOS виден и с выключенной кнопкой: нужен отбой. */
    val isReady: Boolean get() = isActive || (button && (chosen.isNotEmpty() || alert != null))

    /**
     * Контакт.
     *
     * @property id контакт.
     * @property name имя.
     * @property chosen получает SOS.
     */
    @Immutable
    public data class Person(val id: String, val name: UiText, val chosen: Boolean)

    /**
     * Отправленный SOS.
     *
     * @property ended отбой дан.
     * @property title что происходит сейчас.
     * @property isOffline показать совет для связи.
     * @property canRetry есть что повторить.
     * @property place что с точкой.
     * @property rows доставка каждому.
     */
    @Immutable
    public data class Alert(
        val ended: Boolean,
        val title: UiText,
        val isOffline: Boolean,
        val canRetry: Boolean,
        val place: SosPlace,
        val rows: List<Row>,
    )

    /**
     * Доставка одному человеку.
     *
     * @property id контакт.
     * @property name имя.
     * @property status состояние.
     */
    @Immutable
    public data class Row(val id: String, val name: UiText, val status: SosStatus)
}
