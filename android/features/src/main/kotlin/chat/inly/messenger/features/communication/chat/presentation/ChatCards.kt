/*
 * ChatCards.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: готовит карточки отметки «Я дома / доехал» и геопозиции: время, срок, свежесть и точность словами.
 * Зачем: те же правила, что на iOS (`ChatMessageRow+Cards`), и проверка тестом (C-0121, C-0118).
 * Связи: ChatRowBuilder, ArrivalMark и ChatLocation (:models), ChatFormat.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatArrivalUi
import chat.inly.messenger.features.communication.chat.model.ChatLocationUi
import chat.inly.messenger.features.communication.chat.model.ChatSosUi
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.SosKind
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Карточка отметки; обычное сообщение и удалённое — `null`. */
internal fun ChatMessage.arrivalCard(context: RowContext): ChatArrivalUi? {
    val mark = displayArrival ?: return null
    val time = sentTime(mark.sentAt, context) ?: return null
    return ChatArrivalUi(kind = mark.kind, phrase = mark.phrase, time = time)
}

/** Карточка SOS и отбоя (C-0117); обычное сообщение и удалённое — `null`. */
internal fun ChatMessage.sosCard(context: RowContext): ChatSosUi? {
    val mark = displaySos ?: return null
    val time = sentTime(mark.sentAt, context) ?: return null
    val ended = mark.kind == SosKind.ON && (outgoing to mark.id) in context.endedSos
    return ChatSosUi(mark.kind, ended, time)
}

/** Время нажатия [sentAt] по часам отправителя; записано неверно — `null`. */
private fun ChatMessage.sentTime(sentAt: String, context: RowContext): UiText? {
    val moment = runCatching { OffsetDateTime.parse(sentAt) }.getOrNull() ?: return null
    val local = moment.toLocalDateTime()
    // Отметка другого дня (долго ждала сети) показывается с датой.
    val sameDay = local.toLocalDate() == ChatFormat.day(createdAt, context.zone)
    val format = if (sameDay) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    } else {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    }
    val time = (if (disappearS != null) TIMER_MARK else "") + format.withLocale(context.locale).format(local)
    // Пояс отправителя другой: без пояснения время читалось бы как местное получателя.
    val foreign = context.zone.rules.getOffset(Instant.from(moment)) != moment.offset
    return if (foreign) UiText.Res(R.string.chat_arrival_localTime, time) else UiText.Raw(time)
}

/** Карточка геопозиции; обычное сообщение и удалённое — `null`. */
internal fun ChatMessage.locationCard(context: RowContext): ChatLocationUi? {
    val left = !outgoing && context.members?.contains(senderMemberId.orEmpty()) == false
    val place = displayLocation?.let { if (left && it.isLive) it.finished() else it } ?: return null
    val ended = place.isLive && place.ended
    val details = buildList {
        when {
            ended -> add(UiText.Res(R.string.chat_location_ended))
            place.isLive -> {
                place.until?.let { add(clock(R.string.chat_location_until, it, context)) }
                add(clock(R.string.chat_location_updated, place.at, context))
            }
            else -> Unit
        }
        if (!ended) place.accuracy?.let { add(UiText.Res(R.string.chat_location_accuracy, it)) }
    }
    return ChatLocationUi(
        live = place.isLive,
        ended = ended,
        latitude = place.latitude,
        longitude = place.longitude,
        accuracy = place.accuracy,
        at = place.at,
        title = UiText.Res(if (place.isLive) R.string.chat_location_live else R.string.chat_location_title),
        details = details,
    )
}

/** Подпись [text] со временем [seconds]. */
private fun clock(text: Int, seconds: Long, context: RowContext): UiText =
    UiText.Res(text, ChatFormat.time(seconds, context.locale, context.zone))

/** Значок таймера исчезающих (C-0068). */
private const val TIMER_MARK = "⏱ "
