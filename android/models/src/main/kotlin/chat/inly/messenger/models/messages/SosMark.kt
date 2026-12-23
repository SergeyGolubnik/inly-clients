/*
 * SosMark.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: SOS или отбой из содержимого сообщения: вид, общий номер SOS и местное время нажатия.
 * Зачем: карточка в ленте рисуется одинаково у отправителя, получателя и на компьютере (C-0117, ADR-108).
 * Связи: поле ChatMessage.sos; формат — protocol/e2e.md § «SOS близким»; на iOS — SosMark.swift.
 */

package chat.inly.messenger.models.messages

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Вид сообщения SOS. [wire] — значение `k` в протоколе и открытого поля `sos`. */
public enum class SosKind(public val wire: String) {
    /** Нужна помощь. */
    ON("on"),

    /** Отбой. */
    OFF("off"),
    ;

    /** Разбор значений протокола. */
    public companion object {
        /** Вид по значению [wire]; неизвестный — `null`, остаётся текст. */
        public fun of(wire: String): SosKind? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * SOS или отбой.
 *
 * @property kind вид.
 * @property id номер этого SOS, один во всех чатах и в отбое.
 * @property sentAt время нажатия ISO 8601 со смещением пояса отправителя.
 */
public data class SosMark(val kind: SosKind, val id: String, val sentAt: String) {
    /** Местные дата и время отправителя; `null` — записано неверно. */
    public val localTime: LocalDateTime?
        get() = try {
            OffsetDateTime.parse(sentAt).toLocalDateTime()
        } catch (_: DateTimeException) {
            null
        }

    /** Годен для карточки. */
    public val isValid: Boolean get() = ID.matches(id) && localTime != null

    /** Создание. */
    public companion object {
        /** UUID в любом регистре. */
        private val ID = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")

        /** Отметка вида [kind] с номером [id] в момент [seconds] (секунды Unix) в поясе [zone]. */
        public fun at(kind: SosKind, id: String, seconds: Long, zone: ZoneId): SosMark {
            val moment = Instant.ofEpochSecond(seconds).atZone(zone).toOffsetDateTime().truncatedTo(ChronoUnit.SECONDS)
            return SosMark(kind, id.lowercase(), DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(moment))
        }

        /** Номера SOS, которым в ленте [messages] есть отбой той же стороны: `true` — моей. */
        public fun ended(messages: List<ChatMessage>): Set<Pair<Boolean, String>> =
            messages.mapNotNullTo(mutableSetOf()) { message ->
                message.displaySos?.takeIf { it.kind == SosKind.OFF }?.let { message.outgoing to it.id }
            }
    }
}
