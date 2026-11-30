/*
 * FakeCallSystem.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: заменяет Telecom в тестах движка: записывает, что движок сообщил системе, и в какой момент относительно
 * остановки звука (ERR-0205 iOS), и позволяет тесту «нажать» кнопки системы.
 * Зачем: «звук останавливается раньше, чем система узнаёт о конце» проверяется без телефона.
 * Связи: подменяет CallSystem; используют тесты LiveCallEngine*.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason

/**
 * Системный звонок в памяти.
 *
 * @property audioStops сколько раз к этому моменту остановлен звук: для проверки порядка «звук → система».
 */
internal class FakeCallSystem(private val audioStops: () -> Int = { 0 }) : CallSystem {
    /** Получатель событий системы. */
    override var listener: CallSystemListener? = null

    /** Система принимает исходящий. */
    var acceptsOutgoing = true

    /** Система принимает входящий. */
    var acceptsIncoming = true

    /** События для движка по порядку: `outgoing:<имя>`, `incoming:<имя>`, `active`, `hold:<вкл>`,
     * `ended:<причина>:<локально>`. */
    val events = mutableListOf<String>()

    /** Ключ последнего вызова. */
    var lastKey: String? = null
        private set

    /** Сколько раз был остановлен звук, когда система узнала о конце. */
    var audioStopsAtEnd: Int = -1
        private set

    /** Исходящий. */
    override fun reportOutgoing(key: String, name: String): Boolean {
        events += "outgoing:$name"
        if (acceptsOutgoing) lastKey = key
        return acceptsOutgoing
    }

    /** Входящий. */
    override fun reportIncoming(key: String, name: String, video: Boolean): Boolean {
        events += "incoming:$name"
        if (acceptsIncoming) lastKey = key
        return acceptsIncoming
    }

    /** Система держит фокус звука (звонок Telecom активен). */
    var holdsFocus = false

    /** Фокус звука держит система, если тест так задал. */
    override fun holdsAudioFocus(key: String): Boolean = holdsFocus

    /** Разговор начался. */
    override fun reportActive(key: String) {
        events += "active"
    }

    /** Удержание. */
    override fun reportHold(key: String, onHold: Boolean) {
        events += "hold:$onHold"
    }

    /** Конец. */
    override fun reportEnded(key: String, reason: CallEndReason, local: Boolean) {
        audioStopsAtEnd = audioStops()
        events += "ended:${reason.raw}:$local"
    }
}
