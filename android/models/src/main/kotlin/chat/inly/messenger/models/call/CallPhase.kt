/*
 * CallPhase.kt
 * Inly Android · Models · Звонки
 *
 * Что делает: описывает фазу звонка на этом телефоне: нет звонка, создаётся, входящий звонит, вызываем, идёт
 * разговор, связь восстанавливается, звонок закончен.
 * Зачем: переходы ведёт сервер (`state` в реле), приложение только отражает их; экран, уведомление и система выбирают
 * вид по фазе.
 * Связи: хранит CallState (:services); читают CallViewModel и системная часть звонка. Аналог на iOS —
 * CallPhase.swift.
 */

package chat.inly.messenger.models.call

/** Фаза звонка. */
public sealed interface CallPhase {
    /** Звонок идёт или готовится: экран и звук заняты. */
    public val isLive: Boolean
        get() = this !is Idle && this !is Ended

    /** Звонка нет. */
    public data object Idle : CallPhase

    /** Создаём звонок на сервере и подключаем реле, либо отвечаем на входящий. */
    public data object Starting : CallPhase

    /** Входящий звонит: ждём «Ответить» или «Отклонить». */
    public data object Incoming : CallPhase

    /** Вызов идёт (контакту) или ссылка ждёт собеседника. */
    public data object Ringing : CallPhase

    /** Разговор. */
    public data object Active : CallPhase

    /** Реле оборвалось, переподключаемся. */
    public data object Reconnecting : CallPhase

    /**
     * Звонок закончен; экран конца ждёт «Закрыть».
     *
     * @property reason причина.
     */
    public data class Ended(val reason: CallEndReason) : CallPhase
}
