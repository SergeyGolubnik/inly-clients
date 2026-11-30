/*
 * InlyMessagingService.kt
 * Inly Android · App · Пуши
 *
 * Что делает: принимает сообщения FCM: пуш сервера Inly показывает уведомлением, регистрацию устройства в FCM
 * передаёт сервису пушей (адрес — Firebase Installation ID — уходит на сервер с профилем).
 * Зачем: пуши (план, Фаза 6). С Firebase Messaging 25.1 устройство регистрируется по Firebase Installation ID:
 * `onNewToken` устарел, вместо него — `onRegistered` (ERR-0027). Контейнер приложения сервис сам не создаёт: процесс,
 * поднятый пушем, не должен регистрироваться на сервере в режиме, который выбирают флаги экрана, — адрес заберёт
 * следующий запуск приложения (PushService.start).
 * Связи: ServerPush (разбор), PushNotification (показ), InlyApplication.containerOrNull → PushService.refresh;
 * объявлен в AndroidManifest.xml. Аналог на iOS — AppDelegate (токен APNs) и UNUserNotificationCenter.
 */

package chat.inly.messenger.app.push

import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.push.ServerPush
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Приём сообщений FCM. */
class InlyMessagingService : FirebaseMessagingService() {
    /** Сообщение сервера: пуш Inly — уведомлением; чужие данные — пропуск. */
    override fun onMessageReceived(message: RemoteMessage) {
        // Пуш звонка (входящий, пропущенный): уведомление строится сразу, пока процесс жив.
        val container = (application as InlyApplication).container
        AppLog.note("пуши: получен ${message.data["type"] ?: message.data.keys.joinToString(",")}")
        if (container.callPush.onData(message.data)) return
        // Пуш сообщения: лента забирается, уведомление — если приложение скрыто.
        if (container.messagePush.onData(message.data)) return
        // Пуш сервера Inly; `null` — в данных нет текста.
        val push = ServerPush.fromData(message.data) ?: return
        AppLog.note("пуши: пришёл пуш ${push.tap.campaign ?: "?"}")
        PushNotification.show(this, push)
    }

    /** Устройство зарегистрировано в FCM: профиль с адресом — на сервер, если приложение уже запущено. */
    override fun onRegistered(installationId: String) {
        AppLog.note("пуши: устройство зарегистрировано в FCM")
        (application as InlyApplication).containerOrNull?.services?.push?.refresh()
    }

    /** Регистрация снята: новый адрес придёт с новой регистрацией. */
    override fun onUnregistered(installationId: String) {
        AppLog.note("пуши: регистрация в FCM снята")
    }
}
