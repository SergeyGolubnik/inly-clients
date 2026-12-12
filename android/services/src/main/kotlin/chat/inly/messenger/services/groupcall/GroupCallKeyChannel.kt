/*
 * GroupCallKeyChannel.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: канал ключей кадров `svc: "call_key"` между шифрованием сообщений и менеджером звонка: входящие ключи —
 * потоком, исходящие — адресным тихим сообщением группы (protocol/group-calls.md § E2EE кадров).
 * Зачем: ключи идут по сеансам libsignal, но мимо ленты и истории — только в память звонка.
 * Связи: SealedMessagesBackend (отправка и приём), GroupCallManager (подписчик).
 */

package chat.inly.messenger.services.groupcall

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Ключи кадров групповых звонков. */
public class GroupCallKeyChannel {
    private val received = MutableSharedFlow<GroupCallKey>(extraBufferCapacity = BUFFER)

    /** Отправка: ставит шифрование сообщений (адресное тихое, `only`). */
    @Volatile
    internal var sender: (suspend (GroupCallKey, List<String>) -> Boolean)? = null

    /** Ключи, пришедшие от участников (уже сверенные: identity начинается с member_id отправителя). */
    public val incoming: SharedFlow<GroupCallKey> = received.asSharedFlow()

    /** Ключ из ленты. */
    internal fun receive(key: GroupCallKey) {
        received.tryEmit(key)
    }

    /** Мой ключ [key] участникам [members] (member_id); `false` — не ушло. */
    public suspend fun send(key: GroupCallKey, members: List<String>): Boolean =
        members.isEmpty() || sender?.invoke(key, members) == true

    private companion object {
        const val BUFFER = 64
    }
}
