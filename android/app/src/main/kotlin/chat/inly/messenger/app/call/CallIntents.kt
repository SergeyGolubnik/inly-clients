/*
 * CallIntents.kt
 * Inly Android · App · Звонки
 *
 * Что делает: интенты звонка — открыть экран звонка (в том числе поверх экрана блокировки), «Ответить» из
 * уведомления, «Отклонить» и «Завершить» из уведомления; разбор действия, с которым открыт экран.
 * Зачем: одно место для действий, имён и PendingIntent уведомлений; «Ответить» открывает экран и отвечает в нём —
 * микрофон просится у видимого окна (Android 14 не даёт запись из фона).
 * Связи: пользуются CallNotifications, CallActivity, CallActionReceiver, CallCoordinator.
 */

package chat.inly.messenger.app.call

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Интенты звонка. */
object CallIntents {
    /** Действие: открыть экран звонка. */
    const val ACTION_OPEN = "chat.inly.messenger.app.call.OPEN"

    /** Действие: открыть экран звонка и ответить на входящий. */
    const val ACTION_ANSWER = "chat.inly.messenger.app.call.ANSWER"

    /** Действие: отклонить входящий (кнопка уведомления). */
    const val ACTION_DECLINE = "chat.inly.messenger.app.call.DECLINE"

    /** Действие: завершить идущий звонок (кнопка уведомления). */
    const val ACTION_HANG_UP = "chat.inly.messenger.app.call.HANG_UP"

    /** Интент экрана звонка с действием [action]. */
    fun screen(context: Context, action: String = ACTION_OPEN): Intent =
        Intent(context, CallActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Нажатие на уведомление открывает экран звонка. */
    fun openScreen(context: Context, action: String = ACTION_OPEN, code: Int = 0): PendingIntent =
        PendingIntent.getActivity(context, code, screen(context, action), FLAGS)

    /** Кнопка уведомления «Отклонить» или «Завершить»: интент уходит приёмнику, экран не открывается. */
    fun broadcast(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        code,
        Intent(context, CallActionReceiver::class.java).setAction(action),
        FLAGS,
    )

    /** Интент открыл экран, чтобы ответить на входящий. */
    fun asksToAnswer(intent: Intent?): Boolean = intent?.action == ACTION_ANSWER

    /** Обновляемый, неизменяемый интент: действие и экран известны заранее. */
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}
