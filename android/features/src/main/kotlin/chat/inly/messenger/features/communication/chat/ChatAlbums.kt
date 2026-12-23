/*
 * ChatAlbums.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: открывает альбомы группы, отправляет изменения и показывает фото на весь экран.
 * Зачем: альбом ссылается на фото из чата, а новичку файлы заново отправляет участник (ADR-107).
 * Связи: ChatViewModel, ChatStateBuilder, MessagesService, shareAlbums, ChatAlbumsSheet.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.albums.AlbumPhoto
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.missingAlbums
import chat.inly.messenger.services.groups.shareAlbums
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Действия альбомов текущего чата.
 *
 * @property ctx состояние и зависимости этого чата.
 */
internal class ChatAlbums(private val ctx: ChatContext) {
    /** Идёт отправка новичку: второе касание не создаёт лишних копий. */
    private var sharing: Job? = null

    /** Моя обычная группа. Проверяем ещё раз в момент действия. */
    private fun entry(): GroupEntry? = ctx.deps.groups?.groups?.value.orEmpty()
        .firstOrNull { ctx.env.messagesEnabled() && it.group.chatKey == ctx.contactId && !it.group.isChannel }

    /** История этой группы. */
    private fun messages(): List<ChatMessage> = ctx.deps.messages.state.value.messages(ctx.contactId)

    /** Открыть альбомы, если группа ещё доступна. */
    fun open() {
        if (entry() != null) ctx.update { it.copy(albumsOpen = true) }
    }

    /** Вернуться к переписке. */
    fun dismiss() {
        ctx.update { it.copy(albumsOpen = false) }
    }

    /** Изменения сразу попадают в историю и в очередь отправки, даже без сети. */
    fun change(changes: List<AlbumChange>) {
        ctx.scope.launch {
            for (change in changes) {
                if (entry() == null) break
                ctx.deps.messages.changeAlbum(ctx.contactId, change)
            }
        }
    }

    /** Фото на весь экран, а если его нет на телефоне — сначала скачать. */
    fun show(photo: AlbumPhoto) {
        val file = photo.localFile
        val source = photo.source
        when {
            file != null -> ctx.update { it.copy(viewer = ChatUiState.Viewer(AttachmentKind.IMAGE, file)) }
            photo.canDownload && source != null ->
                ctx.scope.launch { ctx.deps.messages.download(source.id, ctx.contactId) }
        }
    }

    /** Открыть альбомы новым участникам: действия заново, фото свежими копиями. */
    fun share() {
        if (sharing?.isActive == true) return
        val share = entry()?.missingAlbums(messages()) ?: return
        sharing = ctx.scope.launch {
            ctx.deps.messages.shareAlbums(ctx.contactId, share, ctx.env.io) { entry() != null }
        }
    }

    /** Повторяем только неотправленные операции из этой группы. */
    fun retry() {
        val albums = GroupAlbums.from(messages())
        ctx.scope.launch {
            for (id in albums.failedIds) {
                if (entry() == null) break
                ctx.deps.messages.retry(id, ctx.contactId)
            }
        }
    }
}
