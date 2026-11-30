/*
 * MessageIntents.kt
 * Inly Android · App · Сообщения
 *
 * Что делает: строит и разбирает интенты уведомления сообщения: «открыть чат с контактом» и «ответить из уведомления»
 * (поле ввода RemoteInput).
 * Зачем: касание уведомления должно открывать нужный чат (`inly_contact_id`), а не вкладку «Чаты» (iOS: открытие чата
 * по касанию пуша, ответ из уведомления); интенты нужны и MessagePushHandler, и MainActivity, и приёмнику ответа.
 * Связи: пользуются MessagePushHandler, MainActivity, MessageReplyReceiver; результат касания — ChatOpenInbox.
 */

package chat.inly.messenger.app.messages

import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.MainActivity

/** Интенты уведомления сообщения. */
object MessageIntents {
    /** Действие «открыть чат из уведомления». */
    const val ACTION_OPEN_CHAT: String = "chat.inly.messenger.action.OPEN_CHAT"

    /** Действие «ответ из уведомления» (приёмник без экрана). */
    const val ACTION_REPLY: String = "chat.inly.messenger.action.REPLY_MESSAGE"

    /** Ключ текста ответа в RemoteInput. */
    const val KEY_REPLY: String = "inly_reply_text"

    /** Поле интента: контакт чата. */
    const val EXTRA_CONTACT: String = "inly_contact_id"

    /**
     * Флаги открытия: как у касания пуша — свой экран поверх задачи, из фона с `onNewIntent` (ERR-0018).
     */
    private const val OPEN_FLAGS: Int =
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

    /** Интент «открыть чат с контактом [contactId]». */
    fun openChat(context: Context, contactId: String): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_CHAT)
            .putExtra(EXTRA_CONTACT, contactId)
            .addFlags(OPEN_FLAGS)

    /** Интент приёмнику ответа для контакта [contactId]. */
    fun reply(context: Context, contactId: String): Intent =
        Intent(context, MessageReplyReceiver::class.java)
            .setAction(ACTION_REPLY)
            .putExtra(EXTRA_CONTACT, contactId)

    /** Контакт чата из интента [intent]; `null` — интент не «открыть чат», повтор из недавних или контакт пуст. */
    fun contactOf(intent: Intent?): String? {
        if (intent?.action != ACTION_OPEN_CHAT) return null
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        return intent.getStringExtra(EXTRA_CONTACT)?.takeIf { it.isNotBlank() }
    }
}
