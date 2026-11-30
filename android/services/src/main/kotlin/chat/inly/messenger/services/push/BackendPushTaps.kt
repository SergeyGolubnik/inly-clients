/*
 * BackendPushTaps.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: принимает касание пуша сервера: открытие — на сервер (один раз на отправку), событие — в аналитику,
 * место — в состояние, пока корень не перейдёт туда.
 * Зачем: доля открытий по кампаниям видна владельцу (`push.mjs stats`), а пуш «совет про переводчик» открывает
 * переводчик (ADR-0018 iOS). Ошибка сети при отметке открытия не мешает переходу.
 * Связи: PushTaps, PushBackend; касание приносит MainActivity, переход делает корень (:app).
 * Аналог на iOS — PushService.handleTap.
 */

package chat.inly.messenger.services.push

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Касания пушей сервера.
 *
 * @property backend сервер пушей: счёт открытий.
 * @property scope область приложения: отметка открытия переживает экран.
 */
internal class BackendPushTaps(
    private val backend: PushBackend,
    private val scope: CoroutineScope,
) : PushTaps {
    /** Изменяемое место перехода; наружу — только для чтения. */
    private val _link = MutableStateFlow<PushLink?>(null)

    /** Место, куда надо перейти. */
    override val link: StateFlow<PushLink?> = _link.asStateFlow()

    /** Открытие — на сервер, событие — в аналитику, место — корню. */
    override fun opened(tap: PushTap) {
        AppLog.note("пуши: касание ${tap.campaign ?: "?"} → ${tap.link?.wire ?: "приложение"}")
        tap.sendId?.let { id ->
            scope.launch {
                // Итог отметки; ошибка — только в журнал.
                val result = backend.pushOpened(id)
                if (result is BackendResult.Failure) AppLog.note("пуши: открытие не отмечено (${result.error})")
            }
        }
        tap.link?.let { _link.value = it }
    }

    /** Ссылка приложения: место — корню; пуша не было, поэтому на сервер и в аналитику ничего не уходит. */
    override fun openLink(link: PushLink) {
        AppLog.note("ссылка: ${PushLink.URL_SCHEME}://${link.wire}")
        _link.value = link
    }

    /** Переход сделан. */
    override fun linkHandled() {
        _link.value = null
    }
}
