/*
 * CallSystemEvents.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: передаёт события системного звонка движку — «Ответить», «Завершить» / «Отклонить», удержание — только
 * для того вызова, который сейчас ведёт движок.
 * Зачем: под Telecom кнопки гарнитуры, экрана блокировки и входящий сотовый приходят сюда, а не мимо движка;
 * запоздавшее событие прежнего звонка (старый ключ) нового звонка не трогает.
 * Связи: реализует CallSystemListener; вызывает TelecomCallSystem (:app); управляет LiveCallEngine.
 */

package chat.inly.messenger.services.call

import kotlinx.coroutines.launch

/**
 * События системного звонка для движка.
 *
 * @property engine движок звонка.
 */
internal class CallSystemEvents(private val engine: LiveCallEngine) : CallSystemListener {
    /** «Ответить» вызову [key]: ответ идёт в области приложения. */
    override fun onAnswer(key: String) {
        if (engine.systemKey != key) return
        engine.scope.launch { engine.answerIncoming() }
    }

    /** «Завершить» или «Отклонить» вызов [key]. */
    override fun onDisconnect(key: String) {
        if (engine.systemKey != key) return
        engine.hangUp()
    }

    /** Удержание вызова [key]: система поставила или сняла. */
    override fun onHold(key: String, onHold: Boolean) {
        if (engine.systemKey != key) return
        engine.perform(CallControl.Hold(onHold))
    }
}
