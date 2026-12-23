/*
 * DesktopAlbums.kt
 * Inly Android · Десктоп · Состояние
 *
 * Что делает: отправляет изменения альбомов открытой группы и открывает фото новым участникам.
 * Зачем: группу могли сменить или покинуть, пока фото по одному уходят на сервер.
 * Связи: AppState, AlbumsPane, MessagesService, shareAlbums (C-0116, ADR-107).
 */
package chat.inly.desktop.ui

import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.missingAlbums
import chat.inly.messenger.services.groups.shareAlbums
import chat.inly.messenger.services.messages.ChatServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Действия альбомов. Ключ группы передаёт панель.
 *
 * @property chat сервисы чатов.
 * @property scope область приложения.
 * @property open группа открытого чата сейчас; `null` — личный чат или доступа больше нет.
 */
class DesktopAlbums(
    private val chat: ChatServices,
    private val scope: CoroutineScope,
    private val open: () -> GroupEntry?,
) {
    /** Идёт отправка новичку: второе нажатие не создаёт лишних копий. */
    private var sharing: Job? = null

    /** Открытая обычная группа с ключом [key]. */
    private fun entry(key: String): GroupEntry? = open()?.takeIf { it.group.chatKey == key && !it.group.isChannel }

    /** Есть участник, который не видит прежние фото. */
    fun canShare(key: String, messages: List<ChatMessage>): Boolean =
        entry(key)?.missingAlbums(messages)?.isEmpty == false

    /** Изменения сразу попадают в историю и очередь отправки, даже без сети. */
    fun change(key: String, changes: List<AlbumChange>) {
        scope.launch {
            for (change in changes) if (entry(key) != null) chat.messages.changeAlbum(key, change)
        }
    }

    /** Повторить альбомы и загрузить их фото для новых участников. */
    fun share(key: String) {
        if (sharing?.isActive == true) return
        val share = entry(key)?.missingAlbums(chat.messages.state.value.messages(key)) ?: return
        sharing = scope.launch {
            chat.messages.shareAlbums(key, share, Dispatchers.IO) { entry(key) != null }
        }
    }

    /** Повтор ожидающих операций с теми же client_id. */
    fun retry(key: String, ids: List<String>) {
        scope.launch {
            for (id in ids) if (entry(key) != null) chat.messages.retry(id, key)
        }
    }
}
