/*
 * BackendPushTaps.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: принимает место перехода по ссылке приложения (`inly://<место>` или касание уведомления) и держит его,
 * пока корень не перейдёт.
 * Зачем: ссылка из события Google Play, рекламы или касания уведомления открывает нужное место (ADR-0018 iOS), а
 * переход делает корень интерфейса, когда покажет вкладки.
 * Связи: PushTaps, PushLink; ссылку приносит MainActivity, переход делает корень (:app).
 * Аналог на iOS — AppNavigation.open.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Переходы по ссылке приложения. */
internal class BackendPushTaps : PushTaps {
    /** Изменяемое место перехода; наружу — только для чтения. */
    private val _link = MutableStateFlow<PushLink?>(null)

    /** Место, куда надо перейти. */
    override val link: StateFlow<PushLink?> = _link.asStateFlow()

    /** Место — корню. */
    override fun openLink(link: PushLink) {
        AppLog.note("ссылка: ${PushLink.URL_SCHEME}://${link.wire}")
        _link.value = link
    }

    /** Переход сделан. */
    override fun linkHandled() {
        _link.value = null
    }
}
