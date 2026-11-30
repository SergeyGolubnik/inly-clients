/*
 * PushIntents.kt
 * Inly Android · App · Пуши
 *
 * Что делает: интент касания уведомления пуша сервера (действие и поля `sova_*`) и его разбор в MainActivity.
 * Зачем: касание открывает приложение и ведёт в место пуша (PushLink), а открытие засчитывается на сервере; поля
 * касания проверяет PushTap (идентификатор отправки — только UUID). Открытие из списка недавних повторяет старый
 * интент — это не касание.
 * Ссылка `inly://<место>` (интент VIEW из события Google Play, рекламы или браузера) — не касание: ведёт в то же
 * место, но открытие пуша не засчитывается (`linkOf`).
 * Связи: PushNotification (собирает), MainActivity (разбирает) → PushTaps.opened / openLink; ServerPush (имена полей).
 */

package chat.inly.messenger.app.push

import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.MainActivity
import chat.inly.messenger.services.push.PushLink
import chat.inly.messenger.services.push.PushTap
import chat.inly.messenger.services.push.ServerPush

/** Интенты касания пуша. */
object PushIntents {
    /** Действие «касание пуша сервера». */
    const val ACTION_OPEN_PUSH: String = "chat.inly.messenger.action.OPEN_PUSH"

    /**
     * Флаги открытия: своя задача, поверх неё — тот же экран с новым интентом; без `CLEAR_TOP` задача из фона выйдет
     * вперёд без `onNewIntent` (ERR-0018).
     */
    private const val OPEN_FLAGS: Int =
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

    /** Интент «открыть приложение по касанию [tap]». */
    fun open(context: Context, tap: PushTap): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_PUSH)
            .putExtra(ServerPush.SEND, tap.sendId)
            .putExtra(ServerPush.CAMPAIGN, tap.campaign)
            .putExtra(ServerPush.LINK, tap.link?.wire)
            .addFlags(OPEN_FLAGS)

    /** Место по ссылке `inly://<место>` из [intent]; `null` — интент не ссылка приложения или место неизвестно. */
    fun linkOf(intent: Intent?): PushLink? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        // Адрес ссылки: схему и место проверяет PushLink.
        val uri = intent.data ?: return null
        return PushLink.fromUrl(uri.scheme, uri.host)
    }

    /** Касание из [intent]; `null` — интент не касание пуша или повтор из списка недавних. */
    fun tapOf(intent: Intent?): PushTap? {
        if (intent?.action != ACTION_OPEN_PUSH) return null
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        return PushTap.of(
            send = intent.getStringExtra(ServerPush.SEND),
            campaign = intent.getStringExtra(ServerPush.CAMPAIGN),
            link = intent.getStringExtra(ServerPush.LINK),
        )
    }
}
