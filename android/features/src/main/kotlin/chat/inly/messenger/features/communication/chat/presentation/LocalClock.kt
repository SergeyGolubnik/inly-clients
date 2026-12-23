/*
 * LocalClock.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: запоминает момент и часовой пояс показанного экрана.
 * Зачем: даты в списке не должны разойтись между собой, а после поездки их нужно пересчитать.
 * Связи: ChatCalendarSheet.
 */

package chat.inly.messenger.features.communication.chat.presentation

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Местные часы экрана.
 *
 * @property now момент последнего показа, секунды Unix.
 * @property zone часовой пояс телефона.
 */
internal data class LocalClock(val now: Long, val zone: ZoneId) {
    /** Сегодня по этому поясу. */
    val today: LocalDate get() = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()

    /** Чтение часов. */
    companion object {
        /** Сейчас в поясе телефона. */
        fun read(): LocalClock = Instant.now().let { LocalClock(it.epochSecond, ZoneId.systemDefault()) }
    }
}
