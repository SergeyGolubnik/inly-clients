/*
 * GroupLinkInbox.kt
 * Inly Android · App · Входы
 *
 * Что делает: хранит код ссылки группы `https://inly.chat/g/<код>` (или `inly://g/<код>`), с которой открыли
 * приложение, пока корень интерфейса не покажет экран вступления.
 * Зачем: ссылка приходит в интент раньше, чем готов навигатор; MainActivity кладёт код, корень забирает его и гасит
 * просьбу — как у кода приглашения в контакт (IncomingLinks из :services, который группы не знает).
 * Связи: пишет MainActivity; читает MainTabScaffold (переход AppRoute.GroupJoin); разбор адреса — InviteLinkParser.
 */

package chat.inly.messenger.app.entry

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Ящик кода ссылки группы. */
object GroupLinkInbox {
    /** Код, который ещё не показан экраном; `null` — ссылки нет. */
    private val pending = MutableStateFlow<String?>(null)

    /** Просьба для корня интерфейса. */
    val code: StateFlow<String?> = pending

    /** Приложение открыто по ссылке группы с кодом [value]. */
    fun offer(value: String) {
        pending.value = value
    }

    /** Корень показал экран вступления: просьба погашена. */
    fun clear() {
        pending.value = null
    }
}
