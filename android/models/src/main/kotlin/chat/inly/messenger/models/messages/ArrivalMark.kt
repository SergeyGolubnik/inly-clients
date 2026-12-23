/*
 * ArrivalMark.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: отметка «Я дома / доехал» из содержимого сообщения: вид, фраза и местное время отправителя.
 * Зачем: карточка в ленте рисуется одинаково у отправителя, получателя и на компьютере (C-0121, ADR-104).
 * Связи: поле ChatMessage.arrivalMark; формат — protocol/e2e.md § «Отметки»; на iOS — ArrivalMark.swift.
 */

package chat.inly.messenger.models.messages

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Вид отметки. [wire] — значение `k` в протоколе. */
public enum class ArrivalKind(public val wire: String) {
    /** «Я дома». */
    HOME("home"),

    /** «Я доехал(а)»; им же показываем неизвестный вид. */
    ARRIVED("arrived"),
    ;

    /** Разбор значений протокола. */
    public companion object {
        /** Вид по значению [wire]. */
        public fun of(wire: String): ArrivalKind = entries.firstOrNull { it.wire == wire } ?: ARRIVED
    }
}

/**
 * Отметка о прибытии.
 *
 * @property kind вид: от него зависит значок.
 * @property phrase фраза на языке отправителя, без времени.
 * @property sentAt время нажатия ISO 8601 со смещением пояса отправителя.
 */
public data class ArrivalMark(val kind: ArrivalKind, val phrase: String, val sentAt: String) {
    /** Местные дата и время отправителя: пояс получателя их не меняет; `null` — записано неверно. */
    public val localTime: LocalDateTime?
        get() = try {
            OffsetDateTime.parse(sentAt).toLocalDateTime()
        } catch (_: DateTimeException) {
            null
        }

    /** Годна для карточки. */
    public val isValid: Boolean get() = phrase.isNotBlank() && phrase.length <= PHRASE_MAX && localTime != null

    /** Создание отметки. */
    public companion object {
        /** Предел фразы, единиц UTF-16. */
        public const val PHRASE_MAX: Int = 80

        /** Отметка в момент [seconds] (Unix) в поясе [zone]. */
        public fun at(kind: ArrivalKind, phrase: String, seconds: Long, zone: ZoneId): ArrivalMark = ArrivalMark(
            kind = kind,
            phrase = phrase,
            sentAt = Instant.ofEpochSecond(seconds).atZone(zone).toOffsetDateTime()
                // toString() опускает нулевые секунды, а протокол их требует.
                .truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
        )
    }
}
