/*
 * CallSystem.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: описывает системный звонок Android (Telecom, `ConnectionService`) со стороны движка: сообщить системе о
 * вызове, входящем, начале разговора, удержании и конце.
 * Зачем: система видит наш звонок как телефонный: гарнитура и Bluetooth-кнопка кончают звонок, входящий сотовый
 * ставит его на удержание, экран блокировки показывает входящий, процесс живёт столько, сколько звонок. Реализация —
 * в :app (`TelecomCallSystem`), движок и тесты о Telecom ничего не знают.
 * Связи: реализует :app; вызывает LiveCallEngine; обратные события приходят в CallSystemListener.
 * Аналог на iOS — CallSystemUI.swift (CallKit).
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallEndReason

/** Системный звонок. */
public interface CallSystem {
    /** Получатель событий системы: ответ, отбой, удержание. Ставит граф сервисов. */
    public var listener: CallSystemListener?

    /**
     * Исходящий звонок: система получает вызов [key] (имя собеседника — [name]).
     *
     * @return `false` — система отказала: звонок идёт без неё.
     */
    public fun reportOutgoing(key: String, name: String): Boolean

    /**
     * Входящий звонок: система и экран блокировки показывают вызов [key] от [name].
     *
     * @return `false` — система отказала (не беспокоить, уже идёт звонок): звонящему «не отвечает» без ожидания.
     */
    public fun reportIncoming(key: String, name: String, video: Boolean): Boolean

    /** Разговор начался (ответили): система переводит звонок в активный. */
    public fun reportActive(key: String)

    /**
     * Фокус звука за звонок [key] держит система: самоуправляемый звонок Telecom забирает его при `setActive`, поэтому
     * свой запрос фокуса получил бы отказ и звук не запустился бы.
     */
    public fun holdsAudioFocus(key: String): Boolean

    /** Звонок на удержании или снят с него по решению приложения (потеря фокуса звука). */
    public fun reportHold(key: String, onHold: Boolean)

    /** Звонок закончен: положил я ([local]) или причина [reason]. Звук к этому моменту уже остановлен (ERR-0205 iOS).
     * */
    public fun reportEnded(key: String, reason: CallEndReason, local: Boolean)
}
