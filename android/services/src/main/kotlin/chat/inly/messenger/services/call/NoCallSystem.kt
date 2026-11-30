/*
 * NoCallSystem.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: системный звонок «никакой»: ничего не сообщает системе, исходящий и входящий идут без Telecom.
 * Зачем: тесты и сборки без телефонии (эмулятор без Telecom, ERR-0261 iOS: звонки на эмуляторе — без системной
 * телефонии); экран входящего тогда показывает само приложение.
 * Связи: подставляет граф сервисов, если приложение не дало системной части; тесты.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason

/** Системный звонок «никакой». */
public object NoCallSystem : CallSystem {
    /** Слушать некого. */
    override var listener: CallSystemListener? = null

    /** Системе не сообщается. */
    override fun reportOutgoing(key: String, name: String): Boolean = false

    /** Системе не сообщается. */
    override fun reportIncoming(key: String, name: String, video: Boolean): Boolean = false

    /** Системы нет — фокус не её. */
    override fun holdsAudioFocus(key: String): Boolean = false

    /** Системе не сообщается. */
    override fun reportActive(key: String): Unit = Unit

    /** Системе не сообщается. */
    override fun reportHold(key: String, onHold: Boolean): Unit = Unit

    /** Системе не сообщается. */
    override fun reportEnded(key: String, reason: CallEndReason, local: Boolean): Unit = Unit
}
