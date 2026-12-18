/*
 * GroupCallIntents.kt
 * Inly Android · App · Групповые звонки
 *
 * Что делает: интенты окна группового звонка (C-0071): начать звонок в группе (голосом или видео), войти в идущий,
 * ответить на звон из уведомления; разбор действия, с которым открыто окно.
 * Зачем: окно звонка — отдельная activity (как 1:1), поверх экрана блокировки; микрофон и камера просятся у видимого
 * окна (Android 14 не даёт запись из фона), поэтому «Ответить» открывает окно, а не отвечает из уведомления.
 * Связи: пользуются ContactSheetsFactory (кнопки и плашка чата), GroupCallActivity, GroupCallRinger («Ответить»).
 */

package chat.inly.messenger.app.call

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Интенты группового звонка. */
object GroupCallIntents {
    /** Действие: начать звонок в группе (или войти в идущий — решает сервер). */
    const val ACTION_START = "chat.inly.messenger.app.call.group.START"

    /** Действие: войти в идущий звонок по его id. */
    const val ACTION_JOIN = "chat.inly.messenger.app.call.group.JOIN"

    /** Действие: ответить на звон группового звонка (кнопка «Ответить» уведомления). */
    const val ACTION_ANSWER = "chat.inly.messenger.app.call.group.ANSWER"

    /** id группы в интенте «начать звонок». */
    const val EXTRA_GROUP_ID = "inly_group_call_group_id"

    /** id звонка в интенте входа и ответа. */
    const val EXTRA_CALL_ID = "inly_group_call_id"

    /** Видеозвонок: `true` — включаем и камеру. */
    const val EXTRA_VIDEO = "inly_group_call_video"

    /** Начать звонок в группе [groupId]; [video] — с камерой. */
    fun start(context: Context, groupId: String, video: Boolean): Intent = screen(context, ACTION_START)
        .putExtra(EXTRA_GROUP_ID, groupId)
        .putExtra(EXTRA_VIDEO, video)

    /** Войти в идущий звонок [callId] (плашка «Идёт звонок»). */
    fun join(context: Context, callId: String): Intent = screen(context, ACTION_JOIN).putExtra(EXTRA_CALL_ID, callId)

    /** Вернуть окно живой комнаты без повторного входа, ответа и запроса разрешений. */
    fun openScreen(context: Context, code: Int): PendingIntent =
        PendingIntent.getActivity(context, code, screen(context, CallIntents.ACTION_OPEN), FLAGS)

    /** Кнопка «Ответить» уведомления: окно откроется, спросит микрофон и примет звонок. */
    fun answer(context: Context, callId: String): PendingIntent = PendingIntent.getActivity(
        context,
        (callId + ACTION_ANSWER).hashCode(),
        join(context, callId).setAction(ACTION_ANSWER),
        FLAGS,
    )

    /** Что просит открывшее окно интент [intent]; `null` — просто показать идущий звонок. */
    fun launchOf(intent: Intent?): Launch? = when (intent?.action) {
        ACTION_START -> {
            // Группа из интента: без неё начинать нечего.
            val groupId = intent.getStringExtra(EXTRA_GROUP_ID) ?: return null
            Launch.Start(groupId, intent.getBooleanExtra(EXTRA_VIDEO, false))
        }
        ACTION_JOIN, ACTION_ANSWER -> {
            val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: return null
            if (intent.action == ACTION_ANSWER) Launch.Answer(callId) else Launch.Join(callId)
        }
        else -> null
    }

    /** Интент окна звонка с действием [action]. */
    private fun screen(context: Context, action: String): Intent = Intent(context, GroupCallActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Обновляемый, неизменяемый интент: действие и окно известны заранее. */
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    /** Что сделать при открытии окна. */
    sealed interface Launch {
        /** Начать звонок в группе [groupId]; [video] — с камерой. */
        data class Start(val groupId: String, val video: Boolean) : Launch

        /** Войти в идущий звонок [callId]. */
        data class Join(val callId: String) : Launch

        /** Ответить на звон [callId]: звон гаснет, вход в комнату. */
        data class Answer(val callId: String) : Launch
    }
}
