/*
 * ShareInbox.kt
 * Inly Android · App · Поделиться
 *
 * Что делает: держит содержимое, которое прислало другое приложение через «Поделиться», пока пользователь не выберет
 * контакт; корень видит, что оно есть, и открывает выбор получателя.
 * Зачем: интент приходит в Activity, а выбор и чат живут в навигации; нужен мост, который не теряет адреса файлов.
 * Связи: пишет MainActivity (ShareIntents); читает ShareRequestsViewModel.
 */

package chat.inly.messenger.app.share

import chat.inly.messenger.features.communication.chat.ChatShare
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Ящик присланного содержимого. */
class ShareInbox {
    /** Ждущее содержимое; `null` — ничего нет. */
    private val mutablePending = MutableStateFlow<ChatShare?>(null)

    /** Ждущее содержимое для подписчиков. */
    val pending: StateFlow<ChatShare?> = mutablePending

    /** Кладёт содержимое [share]; пустое пропускается. */
    fun offer(share: ChatShare) {
        if (!share.isEmpty) mutablePending.value = share
    }

    /** Забирает содержимое: ящик пустеет. */
    fun take(): ChatShare? = mutablePending.value.also { mutablePending.value = null }

    /** Содержимое стало лишним (передумали): ящик пустеет. */
    fun clear() {
        mutablePending.value = null
    }
}
