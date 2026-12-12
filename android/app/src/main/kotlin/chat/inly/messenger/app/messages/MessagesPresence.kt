/*
 * MessagesPresence.kt
 * Inly Android · Сообщения
 *
 * Что делает: решает, нужен ли канал устройства и лента: пока на экране хоть одно окно приложения (главное, звонка,
 * группового звонка) или идёт групповой звонок — `activate`, иначе `deactivate`; повторных вызовов не делает.
 * Зачем: окно группового звонка — отдельная Activity; главное окно уходило в `onStop` и закрывало канал — ключи кадров
 * (`call_key`), кадры состава и конца звонка переставали приходить посреди звонка (ERR-0123, C-0071 Ф8). Свёрнутый
 * групповой звонок тоже ждёт ключи новичков.
 * Связи: MainActivity, GroupCallActivity, CallActivity (окна), AppContainer (состояние звонка),
 * MessagesService (activate/deactivate).
 */

package chat.inly.messenger.app.messages

/** Канал устройства по окнам на экране и идущему групповому звонку. Вызывать с главного потока. */
class MessagesPresence(private val activate: () -> Unit, private val deactivate: () -> Unit) {
    /** Окон приложения между `onStart` и `onStop`. */
    private var windows = 0

    /** Я в групповом звонке (подключаюсь или в комнате). */
    private var inGroupCall = false

    /** Канал сейчас включён. */
    private var active = false

    /** Хоть одно окно приложения на экране: пуш сообщения тогда не показывает уведомление. */
    val anyWindowShown: Boolean get() = windows > 0

    /** Окно появилось (`onStart`). */
    fun windowShown() {
        windows += 1
        update()
    }

    /** Окно скрыто (`onStop`). */
    fun windowHidden() {
        windows = (windows - 1).coerceAtLeast(0)
        update()
    }

    /** Групповой звонок начался или кончился. */
    fun groupCall(busy: Boolean) {
        inGroupCall = busy
        update()
    }

    private fun update() {
        val wanted = windows > 0 || inGroupCall
        if (wanted == active) return
        active = wanted
        if (wanted) activate() else deactivate()
    }
}
