/*
 * CallForegroundService.kt
 * Inly Android · App · Звонки
 *
 * Что делает: foreground-сервис идущего звонка (типы `phoneCall` и `microphone`): держит процесс и микрофон, пока
 * звонок идёт, в том числе при выключенном экране, и показывает уведомление «Идёт звонок» с «Завершить».
 * Зачем: без сервиса Android останавливает запись в фоне; тип `phoneCall` — для самоуправляемых звонков (Telecom).
 * Если система не дала `phoneCall` (нет живого вызова Telecom), сервис берёт только `microphone`.
 * Связи: запускают и останавливают CallCoordinator и GroupCallRinger; уведомление — CallNotifications; не путать с
 * LiveSessionService (разговор с ассистентом и перевод).
 */

package chat.inly.messenger.app.call

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog

/** Foreground-сервис идущего звонка. */
class CallForegroundService : Service() {
    /** Сервис не привязывается. */
    override fun onBind(intent: Intent?): IBinder? = null

    /** Интент запуска поднимает сервис в foreground с именем собеседника. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Имя собеседника из интента запуска.
        val name = intent?.getStringExtra(EXTRA_NAME).orEmpty()
        promote(name, isGroup = intent?.getBooleanExtra(EXTRA_GROUP, false) == true)
        // Процесс убит — без звонка сервис не нужен.
        return START_NOT_STICKY
    }

    /** Сервис остановлен: уведомление уходит вместе с ним. */
    override fun onDestroy() {
        AppLog.note("сервис звонка остановлен")
        super.onDestroy()
    }

    /** Поднимает сервис в foreground; отказ системы не роняет звонок. */
    private fun promote(name: String, isGroup: Boolean) {
        // Готовое уведомление.
        val notification = CallNotifications.ongoing(this, name, isGroup)
        try {
            startWith(notification, withPhoneCall = true)
        } catch (failure: SecurityException) {
            AppLog.note("сервис звонка: тип phoneCall не дан (${failure.javaClass.simpleName}) — только микрофон")
            retryMicrophoneOnly(notification)
        } catch (failure: IllegalStateException) {
            AppLog.note("сервис звонка не запущен: система отказала (${failure.javaClass.simpleName})")
            stopSelf()
        }
    }

    /** Повторный запуск только с типом «микрофон». */
    private fun retryMicrophoneOnly(notification: Notification) {
        try {
            startWith(notification, withPhoneCall = false)
        } catch (failure: SecurityException) {
            AppLog.note("сервис звонка не запущен: ${failure.javaClass.simpleName}")
            stopSelf()
        } catch (failure: IllegalStateException) {
            AppLog.note("сервис звонка не запущен: ${failure.javaClass.simpleName}")
            stopSelf()
        }
    }

    /** `startForeground` с типами: микрофон всегда, `phoneCall` — если просили (Android 14+ требует его для звонков).
     * */
    private fun startWith(notification: Notification, withPhoneCall: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            startForeground(NotificationIds.CALL_ONGOING_NOTIFICATION, notification)
            return
        }
        // Типы сервиса: `phoneCall` появился в Android 14 (API 34).
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (withPhoneCall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        }
        startForeground(NotificationIds.CALL_ONGOING_NOTIFICATION, notification, types)
    }

    /** Запуск и остановка сервиса. */
    companion object {
        /** Ключ имени собеседника в интенте запуска. */
        private const val EXTRA_NAME = "name"

        /** Какой экран открывать из уведомления общей службы. */
        private const val EXTRA_GROUP = "group"

        /**
         * Запускает сервис для звонка с [name]. Вызывать с видимого экрана или из ответа на нажатие уведомления.
         *
         * @return `false` — система отказала; звонок тогда идёт, пока приложение на экране.
         */
        fun start(context: Context, name: String, isGroup: Boolean = false): Boolean = try {
            context.startForegroundService(
                Intent(context, CallForegroundService::class.java)
                    .putExtra(EXTRA_NAME, name)
                    .putExtra(EXTRA_GROUP, isGroup),
            )
            true
        } catch (failure: IllegalStateException) {
            AppLog.note("сервис звонка не запущен: приложение не на экране (${failure.javaClass.simpleName})")
            false
        }

        /** Останавливает сервис: звонок закончен. */
        fun stop(context: Context) {
            context.stopService(Intent(context, CallForegroundService::class.java))
        }
    }
}
