/*
 * ChatLocation.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: геопозиция сообщения: разовая точка или трансляция на срок; правила замены и завершения.
 * Зачем: координаты стираются по одним правилам у отправителя, получателя и на компьютере (C-0118, ADR-105).
 * Связи: поле ChatMessage.location; формат — protocol/e2e.md § «Геопозиция»; на iOS — ChatLocation.swift.
 */

package chat.inly.messenger.models.messages

import kotlin.math.round

/**
 * Геопозиция.
 *
 * @property latitude широта; `null` — координаты стёрты.
 * @property longitude долгота; `null` — координаты стёрты.
 * @property accuracy радиус точности, метры; `null` — неизвестен.
 * @property at когда получена точка, секунды Unix.
 * @property liveSeconds срок трансляции, секунды; `null` — разовая точка.
 * @property until когда трансляция кончится по часам этого устройства, секунды Unix.
 * @property ended трансляция завершена.
 */
public data class ChatLocation(
    val latitude: Double?,
    val longitude: Double?,
    val accuracy: Int?,
    val at: Long,
    val liveSeconds: Int? = null,
    val until: Long? = null,
    val ended: Boolean = false,
) {
    /** Трансляция, а не разовая точка. */
    public val isLive: Boolean get() = liveSeconds != null

    /** Есть что показать на карте. */
    public val hasPoint: Boolean get() = latitude != null && longitude != null

    /** Трансляция идёт в момент [now]. */
    public fun isRunning(now: Long): Boolean = isLive && !ended && (until == null || until > now)

    /** Пора завершить: срок вышел, а координаты ещё на устройстве. */
    public fun isOverdue(now: Long): Boolean = isLive && !ended && until != null && until <= now

    /** Завершённая трансляция без координат. */
    public fun finished(): ChatLocation = copy(latitude = null, longitude = null, accuracy = null, ended = true)

    /** Новая точка [next] той же трансляции: конец окончателен, старая точка новую не заменяет, срок прежний. */
    public fun updatedBy(next: ChatLocation): ChatLocation = when {
        !isLive || ended || !next.isLive -> this
        next.ended -> finished()
        next.at < at -> this
        else -> next.copy(liveSeconds = liveSeconds, until = until ?: next.until)
    }

    /** Значения протокола. */
    public companion object {
        /** Сроки трансляции на выбор, секунды: 15 минут, 1 час, 8 часов. */
        public val DURATIONS: List<Int> = listOf(900, 3_600, 28_800)

        /** Самый долгий срок, секунды. */
        public const val MAX_SECONDS: Int = 28_800

        /** Наибольший радиус точности, метры. */
        public const val MAX_ACCURACY: Int = 100_000
        private const val MAX_LATITUDE = 90.0
        private const val MAX_LONGITUDE = 180.0
        private const val DIGITS = 100_000.0

        /** Координаты в пределах WGS 84. */
        public fun isPoint(latitude: Double, longitude: Double): Boolean =
            latitude in -MAX_LATITUDE..MAX_LATITUDE && longitude in -MAX_LONGITUDE..MAX_LONGITUDE

        /** Округление до 5 знаков (около метра). */
        public fun rounded(value: Double): Double = round(value * DIGITS) / DIGITS
    }
}
