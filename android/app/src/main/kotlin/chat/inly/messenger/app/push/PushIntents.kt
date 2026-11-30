/*
 * PushIntents.kt
 * Inly Android · App · Пуши
 *
 * Что делает: интент касания уведомления (действие и место перехода в extra `inly_link`) и разбор места перехода из
 * интента в MainActivity — из этого extra или из ссылки `inly://<место>`.
 * Зачем: касание уведомления открывает приложение и ведёт в место перехода (PushLink); открытие из списка недавних
 * повторяет старый интент — это не касание.
 * Ссылка `inly://<место>` (интент VIEW из события Google Play, рекламы или браузера) ведёт в то же место.
 * Связи: MessagePushHandler (собирает), MainActivity (разбирает) → PushTaps.openLink; места — PushLink.
 */

package chat.inly.messenger.app.push

import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.MainActivity
import chat.inly.messenger.services.push.PushLink

/** Интенты перехода по ссылке приложения. */
object PushIntents {
    /** Действие «касание уведомления». */
    const val ACTION_OPEN_PUSH: String = "chat.inly.messenger.action.OPEN_PUSH"

    /** Место перехода в extra интента. */
    const val EXTRA_LINK: String = "inly_link"

    /**
     * Флаги открытия: своя задача, поверх неё — тот же экран с новым интентом; без `CLEAR_TOP` задача из фона выйдет
     * вперёд без `onNewIntent` (ERR-0018).
     */
    private const val OPEN_FLAGS: Int =
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

    /** Интент «открыть приложение в месте [link]». */
    fun open(context: Context, link: PushLink): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_PUSH)
            .putExtra(EXTRA_LINK, link.wire)
            .addFlags(OPEN_FLAGS)

    /** Место перехода из [intent]: extra касания или ссылка `inly://<место>`; `null` — места нет. */
    fun linkOf(intent: Intent?): PushLink? = when (intent?.action) {
        // Ссылка приложения: схему и место проверяет PushLink.
        Intent.ACTION_VIEW -> PushLink.fromUrl(intent.data?.scheme, intent.data?.host)
        // Касание уведомления: место — в extra.
        ACTION_OPEN_PUSH -> PushLink.fromWire(intent.getStringExtra(EXTRA_LINK))
        else -> null
    }
}
