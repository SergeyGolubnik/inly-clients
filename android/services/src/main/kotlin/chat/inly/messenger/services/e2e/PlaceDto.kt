/*
 * PlaceDto.kt
 * Inly Android · Services · Сквозное шифрование
 *
 * Что делает: поля `ar` (отметка о прибытии) и `loc` (геопозиция) содержимого, истории и пакета переноса; проверяет их.
 * Зачем: неверное поле не роняет сообщение — остаётся запасной текст (protocol/e2e.md, C-0121, C-0118).
 * Связи: E2eContent, StoredMessage, HistoryMessage, MessageRow; модели — ArrivalMark и ChatLocation.
 */

package chat.inly.messenger.services.e2e

import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ArrivalMark
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import kotlinx.serialization.Serializable

/**
 * Отметка в содержимом (`ar`).
 *
 * @property k вид.
 * @property p фраза.
 * @property t время нажатия ISO 8601.
 */
@Serializable
internal data class ArrivalDto(val k: String = "", val p: String = "", val t: String = "") {
    /** Модель; `null` — поле неверное. */
    fun model(): ArrivalMark? = ArrivalMark(ArrivalKind.of(k), p.trim(), t).takeIf(ArrivalMark::isValid)

    /** Преобразование из модели. */
    companion object {
        /** Запись отметки [mark]. */
        fun of(mark: ArrivalMark): ArrivalDto = ArrivalDto(mark.kind.wire, mark.phrase, mark.sentAt)
    }
}

/**
 * SOS в содержимом (`sos`, C-0117).
 *
 * @property k вид.
 * @property i номер SOS.
 * @property t время нажатия ISO 8601.
 */
@Serializable
internal data class SosDto(val k: String = "", val i: String = "", val t: String = "") {
    /** Модель; `null` — поле неверное, остаётся текст. */
    fun model(): SosMark? = SosKind.of(k)?.let { SosMark(it, i.lowercase(), t) }?.takeIf(SosMark::isValid)

    /** Преобразование из модели. */
    companion object {
        /** Запись [mark]. */
        fun of(mark: SosMark): SosDto = SosDto(mark.kind.wire, mark.id, mark.sentAt)
    }
}

/**
 * Геопозиция в содержимом (`loc`).
 *
 * @property lat широта.
 * @property lon долгота.
 * @property acc точность, метры.
 * @property at когда получена точка.
 * @property live трансляция; нет — разовая точка.
 * @property until местный срок на устройстве: только в истории, в конверт не пишется.
 */
@Serializable
internal data class LocationDto(
    val lat: Double? = null,
    val lon: Double? = null,
    val acc: Int? = null,
    val at: Long = 0,
    val live: LiveDto? = null,
    val until: Long? = null,
) {
    /**
     * Трансляция (`live`).
     *
     * @property d срок, секунды.
     * @property end завершена.
     */
    @Serializable
    internal data class LiveDto(val d: Int = 0, val end: Boolean? = null)

    /** Модель; `null` — поле неверное. */
    fun model(): ChatLocation? {
        val seconds = live?.d
        val ended = live?.end == true
        val point = lat != null && lon != null && ChatLocation.isPoint(lat, lon)
        val valid = at > 0 && (seconds == null || seconds in 1..ChatLocation.MAX_SECONDS) && (ended || point)
        if (!valid) return null
        return ChatLocation(
            latitude = lat.takeUnless { ended },
            longitude = lon.takeUnless { ended },
            accuracy = acc?.takeIf { !ended && it in 0..ChatLocation.MAX_ACCURACY },
            at = at,
            liveSeconds = seconds,
            until = until,
            ended = ended,
        )
    }

    /** Преобразование из модели. */
    companion object {
        /** Запись для истории на устройстве: с местным сроком. */
        fun of(location: ChatLocation): LocationDto = LocationDto(
            lat = location.latitude,
            lon = location.longitude,
            acc = location.accuracy,
            at = location.at,
            live = location.liveSeconds?.let { LiveDto(it, true.takeIf { location.ended }) },
            until = location.until,
        )

        /** Запись для конверта: координаты округлены, местного срока нет. */
        fun sent(location: ChatLocation): LocationDto = of(location).copy(
            lat = location.latitude?.let(ChatLocation::rounded),
            lon = location.longitude?.let(ChatLocation::rounded),
            until = null,
        )

        /** Запись для пакета истории: живая точка не переносится (history-package.md). */
        fun packed(location: ChatLocation): LocationDto = sent(if (location.isLive) location.finished() else location)
    }
}
