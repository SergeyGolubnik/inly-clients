/*
 * ChannelKeyChannel.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: мост ключей эпох `svc: "channel_key"` между шифрованием сообщений и каналами: принятые (уже сверенные:
 * отправитель — автор канала) кладёт в ChannelKeyStore, исходящие — адресным тихим сообщением группы пачками.
 * Зачем: ключи идут по сеансам libsignal (`/v1/messages` silent + only), но мимо ленты и истории.
 * Связи: SealedMessagesBackend (отправка и приём), ChannelService (раздача автором), ServicesGraph (один на
 * приложение).
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.services.storage.SecureStore

/** Ключи эпох каналов: хранилище и отправка. */
public class ChannelKeyChannel internal constructor(internal val store: ChannelKeyStore) {
    /** Канал поверх защищённого хранилища [secure]. */
    internal constructor(secure: SecureStore) : this(ChannelKeyStore(secure))

    /** Отправка: ставит шифрование сообщений — `ks` каналу, участникам `member_id` (свой — моим устройствам). */
    @Volatile
    internal var sender: (suspend (String, Map<Int, ByteArray>, List<String>) -> Boolean)? = null

    /** Ключи от автора канала [groupId]; `true` — появилось новое. */
    internal fun receive(groupId: String, keys: Map<Int, ByteArray>): Boolean = store.put(groupId, keys)

    /** Все ключи [keys] канала [groupId] участникам [members]; `false` — не ушло. */
    internal suspend fun send(groupId: String, keys: Map<Int, ByteArray>, members: List<String>): Boolean =
        members.isEmpty() || keys.isEmpty() || sender?.invoke(groupId, keys, members) == true
}
