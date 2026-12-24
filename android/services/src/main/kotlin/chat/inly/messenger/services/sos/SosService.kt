/*
 * SosService.kt
 * Inly Android · Services · SOS
 *
 * Что делает: состояние и действия SOS близким (C-0117): кому, отсчёт, доставка каждому, отбой.
 * Зачем: экран SOS, простой режим и настройки видят одно состояние, отсчёт не зависит от экрана.
 * Связи: реализация — SosController; решения — ADR-108; на iOS — SosService.swift.
 */

package chat.inly.messenger.services.sos

import kotlinx.coroutines.flow.StateFlow

/** SOS этого телефона. */
public interface SosService {
    /** Состояние. */
    public val state: StateFlow<SosState>

    /** Выбирает или убирает контакт [contactId]; сверх [MAX_PEOPLE] не добавляет. */
    public fun choose(contactId: String, chosen: Boolean)

    /** Прикладывать точку. */
    public fun setWithPlace(enabled: Boolean)

    /** Сразу после SOS включать трансляцию местоположения; сильнее [setWithPlace]. */
    public fun setLive(enabled: Boolean)

    /** Показывать кнопку SOS в «Чатах». */
    public fun setButton(shown: Boolean)

    /** Начинает отсчёт [seconds] секунд; по его концу SOS уходит с текстами [texts]. */
    public fun arm(texts: SosTexts, seconds: Int)

    /** Отменяет отсчёт: ничего не ушло. */
    public fun disarm()

    /** Отбой с текстом [text] всем, кому уходил SOS. */
    public fun standDown(text: String)

    /** Повторяет всё, что не отправлено. */
    public fun retry()

    /** Убирает законченный SOS с экрана; идущий не трогает. */
    public fun finish()

    /** Пределы. */
    public companion object {
        /** Столько близких можно выбрать. */
        public const val MAX_PEOPLE: Int = 10

        /** Отсчёт после удержания, секунды. */
        public const val COUNTDOWN: Int = 5

        /** Отсчёт при программе чтения с экрана: удержания там нет, времени на отмену больше. */
        public const val COUNTDOWN_ACCESSIBLE: Int = 10
    }
}

/**
 * Тексты на языке отправителя.
 *
 * @property alert запасной текст SOS.
 * @property place запасной текст точки, без координат.
 * @property live запасной текст трансляции, без координат.
 */
public data class SosTexts(val alert: String, val place: String, val live: String)

/**
 * Состояние SOS.
 *
 * @property isLoaded настройки прочитаны.
 * @property people выбранные контакты, которым сейчас можно написать.
 * @property withPlace прикладывать точку.
 * @property secondsLeft осталось до отправки; `null` — отсчёта нет.
 * @property alert отправленный SOS; `null` — нет.
 * @property button показывать кнопку в «Чатах».
 * @property live сразу включать трансляцию местоположения.
 */
public data class SosState(
    val isLoaded: Boolean = false,
    val people: List<String> = emptyList(),
    val withPlace: Boolean = false,
    val secondsLeft: Int? = null,
    val alert: SosAlert? = null,
    val button: Boolean = true,
    val live: Boolean = false,
)

/**
 * Отправленный SOS.
 *
 * @property id номер.
 * @property at время нажатия, секунды Unix.
 * @property ended отбой дан: строки показывают доставку отбоя.
 * @property rows доставка каждому.
 * @property place что с точкой.
 */
public data class SosAlert(
    val id: String,
    val at: Long,
    val ended: Boolean,
    val rows: List<SosRow>,
    val place: SosPlace,
) {
    /** Есть что повторить вручную. */
    val canRetry: Boolean get() = rows.any { it.status == SosStatus.FAILED || it.status == SosStatus.WAITING }

    /** Хотя бы одному не ушло из-за сети. */
    val isOffline: Boolean get() = rows.any { it.status == SosStatus.WAITING }
}

/**
 * Доставка одному человеку.
 *
 * @property contactId контакт.
 * @property status состояние.
 */
public data class SosRow(val contactId: String, val status: SosStatus)

/** Состояние доставки. */
public enum class SosStatus {
    /** Отправляется. */
    SENDING,

    /** Ждёт сети, уйдёт само. */
    WAITING,

    /** Не отправлено, нужен повтор. */
    FAILED,

    /** На сервере. */
    SENT,

    /** На устройстве получателя. */
    DELIVERED,

    /** Прочитано. */
    READ,

    /** Сообщения больше нет в истории: удалено или исчезло. */
    GONE,
}

/** Что с точкой. */
public enum class SosPlace {
    /** Не прикладываем. */
    NONE,

    /** Ищем. */
    SEARCHING,

    /** Ушла следом за SOS. */
    ADDED,

    /** Идёт трансляция. */
    LIVE,

    /** Не нашли или нет разрешения. */
    MISSING,
}
