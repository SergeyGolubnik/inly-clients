/*
 * GroupAlbumShare.kt
 * Inly Android · Services · Группы
 *
 * Что делает: находит альбомы и фото, которых не видел новый участник, и отправляет их заново.
 * Зачем: сервер не отдаёт новичку прежние сообщения, поэтому фото ему открывает любой участник (ADR-107).
 * Связи: GroupAlbums.missing, GroupMember.joinedAt, MessageSender.changeAlbum; ChatAlbums и альбомы десктопа.
 */

package chat.inly.messenger.services.groups

import chat.inly.messenger.models.albums.AlbumShare
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.messages.MessagesService
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Чего не видел последний вступивший участник. */
public fun GroupEntry.missingAlbums(messages: List<ChatMessage>): AlbumShare {
    // Себя не считаем: свои альбомы я вижу.
    val joinedAt = members.filterNot { it.me }.maxOfOrNull { it.joinedAt }
    return joinedAt?.let { GroupAlbums.missing(messages, it) } ?: AlbumShare(emptyList(), emptyList())
}

/**
 * Отправляет [share] в чат [contactId]: сначала действия, затем фото по одному. [allowed] проверяется перед каждой
 * отправкой: из группы могли удалить. Файл копируется в [io], чтобы очередь пережила удаление исходного сообщения.
 */
public suspend fun MessagesService.shareAlbums(
    contactId: String,
    share: AlbumShare,
    io: CoroutineDispatcher,
    allowed: () -> Boolean,
) {
    for (change in share.changes) if (allowed()) changeAlbum(contactId, change)
    for (copy in share.copies) {
        val attachment = copy.photo.source?.attachment?.takeIf { allowed() }
        val file = attachment?.localFile?.let { name -> withContext(io) { files.duplicate(name) } }
        if (file == null) continue
        changeAlbum(contactId, copy.change, attachment.copy(localFile = file, serverId = null, available = false))
    }
}
