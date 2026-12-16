/*
 * ChannelService.kt
 * Inly Android · Services · Каналы
 *
 * Что делает: ядро каналов (C-0073, ADR-080, protocol/channels.md): лента постов по курсору `seq`, отправка, правка,
 * удаление, реакции, закреп, «прочитано»; пост шифруется один раз ключом эпохи (ChannelCipher). Ключи: подписчик
 * без ключа просит его (`key-requests`); устройство автора при запуске, по кадру/пушу `channel_key_needed` и по
 * `channel_rekey` раздаёт все эпохи (`channel_key`) и при нужде заводит новую эпоху.
 * Зачем: экраны (Ф5) получают готовые расшифрованные посты; раздача ключей не зависит от открытого экрана.
 * Связи: ChannelsBackend, GroupDirectory (канал, роли, состав), ChannelKeyChannel, ChannelPostStore, AttachmentKeys.
 */

package chat.inly.messenger.services.channels

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.e2e.AttachmentKeys
import chat.inly.messenger.services.e2e.LinkPreviewDto
import chat.inly.messenger.services.e2e.StickerDto
import chat.inly.messenger.services.groups.GroupDirectory
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.messages.AttachmentsBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Каналы устройства. */
@Suppress("TooManyFunctions") // по функции на действие канала, как у GroupsService
public class ChannelService internal constructor(
    private val backend: ChannelsBackend,
    private val groups: GroupDirectory,
    private val keys: ChannelKeyChannel,
    private val store: ChannelPostStore,
    private val attachmentKeys: AttachmentKeys?,
    private val myName: () -> String?,
    private val scope: CoroutineScope,
    private val attachments: AttachmentsBackend? = null,
    private val mediaDir: File? = null,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val media = ChannelMedia(attachments, attachmentKeys, mediaDir)
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val registered = ConcurrentHashMap.newKeySet<String>()
    private val serving = Mutex()
    private val syncing = ConcurrentHashMap<String, Mutex>()

    @Volatile
    private var watching = false

    /** Для списка чатов: id канала → время последнего поста в секундах Unix (C-0076). */
    public val lastPostTimes: Flow<Map<String, Long>> = store.lastPostTimes(
        groups.groups.map { entries -> entries.filter { it.group.isChannel }.map { it.group.id } },
    )

    /** Посты канала [groupId] (без комментариев) по порядку `num`, расшифрованные. */
    public fun posts(groupId: String): Flow<List<ChannelPost>> =
        view(groupId).map { list -> list.filter { it.parentId == null } }.distinctUntilChanged()

    /** Комментарии к посту [postId] канала [groupId] по порядку. */
    public fun comments(groupId: String, postId: String): Flow<List<ChannelPost>> =
        view(groupId).map { list -> list.filter { it.parentId == postId } }.distinctUntilChanged()

    /** Нет ключа текущей эпохи: писать нельзя, новые посты не откроются — «Ждём ключ от автора канала». */
    public fun waitingKey(groupId: String): Flow<Boolean> =
        combine(groups.groups, keys.store.changes) { entries, _ ->
            val ep = entries.firstOrNull { it.group.id == groupId }?.group?.channelEp ?: 0
            ep >= 1 && !keys.store.has(groupId, ep)
        }.distinctUntilChanged()

    /** Канал устройства открыт (кадр hello): ленты всех каналов, обязанности автора, слежка за `channel_rekey`. */
    public fun onConnected() {
        scope.launch {
            watch()
            for (entry in channels()) {
                serve(entry.group.id)
                sync(entry.group.id)
            }
        }
    }

    /** Кадр или пуш `channel_post`: лента канала изменилась. */
    public fun onPostChanged(groupId: String) {
        scope.launch { sync(groupId.lowercase()) }
    }

    /** Кадр или пуш `channel_key_needed`: кому-то нужен ключ — раздать (если я автор). */
    public fun onKeyNeeded(groupId: String) {
        scope.launch { serve(groupId.lowercase()) }
    }

    /** Новый канал [title]; контакты [contactIds] — подписчики. Ключ первой эпохи заводит это устройство. */
    public suspend fun createChannel(title: String, contactIds: List<String>): GroupResult<String> {
        val created = groups.createChannel(title, contactIds)
        if (created !is GroupResult.Done) return created
        val id = created.value
        val ep = groups.entry(id)?.group?.channelEp?.takeIf { it >= 1 } ?: 1
        keys.store.put(id, mapOf(ep to ChannelCipher.newKey()))
        serve(id)
        return created
    }

    /** Переключатель комментариев канала (owner/admin). */
    public suspend fun setComments(groupId: String, on: Boolean): GroupResult<Unit> = groups.setComments(groupId, on)

    /**
     * Открытие канала: одна страница хвоста `after = seq − PAGE` заново — `read` не двигает `seq`, и свежие `views`
     * иначе не приходят (channels.md, C-0074); затем обычная [sync].
     */
    public suspend fun refresh(groupId: String): GroupResult<Unit> {
        val seq = store.log(groupId).seq
        if (seq > 0) {
            val reply = backend.posts(groupId, maxOf(0L, seq - PAGE), PAGE)
            if (reply is BackendResult.Success) store.merge(groupId, reply.value.posts, seq)
        }
        return sync(groupId)
    }

    /** Лента канала с сервера с моего курсора; ключи недостающих эпох — запросить. */
    public suspend fun sync(groupId: String): GroupResult<Unit> =
        syncing.getOrPut(groupId) { Mutex() }.withLock {
            var after = store.log(groupId).seq
            while (true) {
                val page = when (val reply = backend.posts(groupId, after, PAGE)) {
                    is BackendResult.Failure -> return@withLock fail(reply.error)
                    is BackendResult.Success -> reply.value
                }
                val top = page.posts.maxOfOrNull { it.seq } ?: after
                store.merge(groupId, page.posts, top)
                after = top
                if (!page.hasMore || page.posts.isEmpty()) break
            }
            val missing = store.log(groupId).posts.filter { it.body != null && !keys.store.has(groupId, it.ep) }
            for (ep in missing.map { it.ep }.distinct()) askKey(groupId, ep)
            GroupResult.Done(Unit)
        }

    /**
     * Пост (или комментарий при [parentId]): текст, вложение [attachmentId] (уже загружено в группу, ключ — у
     * устройства), стикер, превью, ответ на [replyTo]. Шифр — ключом текущей эпохи; эпоха сменилась — один повтор.
     */
    public suspend fun send(
        groupId: String,
        text: String?,
        attachmentId: String? = null,
        sticker: ChatSticker? = null,
        linkPreview: LinkPreview? = null,
        replyTo: Long? = null,
        parentId: String? = null,
    ): GroupResult<ChannelPost> {
        val attachment = attachmentId?.let { id ->
            attachmentKeys?.get(id) ?: return GroupResult.Failed(GroupFailure.OTHER)
        }
        val content = ChannelContentDto(
            text = text?.takeIf { it.isNotEmpty() && sticker == null } ?: sticker?.emoji,
            attachment = attachment,
            st = sticker?.let(StickerDto::of),
            lp = LinkPreviewDto.sent(linkPreview, text, attachment),
            n = myName()?.takeIf { it.isNotBlank() },
            r = replyTo,
        )
        val clientId = newId()
        return withEpoch(groupId) { ep, key ->
            val body = ChannelCipher.seal(key, groupId, ep, clientId, encode(content))
            backend.create(groupId, ChannelPostCreateDto(clientId, ep, body, parentId, attachmentId?.let(::listOf)))
        }
    }

    /** Загружает файл [file] вложения поста канала [groupId]; итог — id для [send] (ChannelMedia). */
    public suspend fun uploadAttachment(
        groupId: String,
        file: File,
        mime: String,
        name: String? = null,
    ): GroupResult<String> = media.upload(groupId, file, mime, name)

    /** Файл вложения [attachmentId] поста на телефоне (скачан и расшифрован один раз); `null` — нет. */
    public suspend fun media(attachmentId: String): File? = media.file(attachmentId)

    /** Правка своего поста [postId]: новый текст, прочее содержимое прежнее; шифр — ключом текущей эпохи. */
    public suspend fun edit(groupId: String, postId: String, text: String): GroupResult<ChannelPost> {
        val old = store.log(groupId).posts.firstOrNull { it.id == postId }
            ?: return GroupResult.Failed(GroupFailure.NOT_FOUND)
        val content = open(groupId, old) ?: return GroupResult.Failed(GroupFailure.OTHER)
        val edited = encode(content.copy(text = text))
        return withEpoch(groupId) { ep, key ->
            backend.edit(
                groupId,
                postId,
                ChannelPostEditDto(ep, ChannelCipher.seal(key, groupId, ep, old.clientId, edited)),
            )
        }
    }

    /** Удалить пост или комментарий [postId]. */
    public suspend fun delete(groupId: String, postId: String): GroupResult<ChannelPost> =
        applied(groupId, backend.delete(groupId, postId))

    /** Моя реакция на [postId]; `null` — снять. */
    public suspend fun react(groupId: String, postId: String, emoji: String?): GroupResult<ChannelPost> =
        applied(groupId, backend.react(groupId, postId, emoji))

    /** Закрепить/открепить пост [postId] (owner/admin). */
    public suspend fun pin(groupId: String, postId: String, pinned: Boolean): GroupResult<ChannelPost> =
        applied(groupId, backend.pin(groupId, postId, pinned))

    /** Прочитано до [num]: только вверх; сервер считает по нему просмотры. */
    public suspend fun markRead(groupId: String, num: Long) {
        if (store.markRead(groupId, num)) backend.read(groupId, num)
    }

    /** Прочитано до `num` в канале [groupId] (непрочитанные — `num` последнего поста минус это). */
    public suspend fun readUpTo(groupId: String): Long = store.log(groupId).read

    /**
     * Обязанности устройства автора канала [groupId]: новая эпоха по `channel_rekey`, затем — все ключи тем, кто
     * просил (`key-requests`). Подписчику и автору без ключа текущей эпохи — попросить ключ.
     */
    internal suspend fun serve(groupId: String): Unit = serving.withLock {
        groups.refresh(groupId)
        val entry = groups.entry(groupId)?.takeIf { it.group.isChannel } ?: return@withLock
        if (!entry.group.myRole.canManage) {
            if (entry.group.channelEp >= 1) askKey(groupId, entry.group.channelEp)
            return@withLock
        }
        val current = if (entry.group.channelRekey) rotate(entry) ?: return@withLock else entry
        val ep = current.group.channelEp
        val mine = keys.store.keys(groupId)
        if (ep >= 1 && ep !in mine) {
            askKey(groupId, ep)
            return@withLock
        }
        val wanted = (backend.keyRequests(groupId) as? BackendResult.Success)?.value.orEmpty()
        if (wanted.isEmpty()) return@withLock
        val active = current.members.map { it.memberId }.toSet()
        val targets = wanted.filter { it in active }
        if (!keys.send(groupId, mine, targets)) {
            AppLog.note("канал: ключи не ушли (${targets.size})")
            return@withLock
        }
        backend.clearKeyRequests(groupId, wanted)
        AppLog.note("канал: ключи разосланы (${targets.size})")
    }

    /** Новая эпоха: ключ, `POST epoch`, раздача всем; другой автор успел — ждать его ключ. Итог — свежий канал. */
    private suspend fun rotate(entry: GroupEntry): GroupEntry? {
        val groupId = entry.group.id
        val key = ChannelCipher.newKey()
        when (val reply = backend.epoch(groupId, entry.group.channelEp + 1)) {
            is BackendResult.Failure -> {
                AppLog.note("канал: новая эпоха не заведена (${reply.error})")
                groups.refresh(groupId)
                return null
            }
            is BackendResult.Success -> keys.store.put(groupId, mapOf(reply.value to key))
        }
        groups.refresh(groupId)
        val fresh = groups.entry(groupId) ?: return null
        keys.send(groupId, keys.store.keys(groupId), fresh.members.map { it.memberId })
        return fresh
    }

    /** Попросить ключ эпохи [ep] у авторов — один раз за запуск. */
    private suspend fun askKey(groupId: String, ep: Int) {
        if (keys.store.has(groupId, ep) || !asked.add("$groupId:$ep")) return
        if (backend.requestKey(groupId) is BackendResult.Failure) asked.remove("$groupId:$ep")
    }

    /** Следить за каналами: новая эпоха нужна или ключа текущей нет — раздать или попросить. */
    private fun watch() {
        if (watching) return
        watching = true
        scope.launch {
            groups.groups
                .map { list ->
                    list.filter { it.group.isChannel }
                        .map { Triple(it.group.id, it.group.channelEp, it.group.channelRekey) }
                }
                .distinctUntilChanged()
                .collect { list ->
                    for ((id, ep, rekey) in list) {
                        if (rekey || (ep >= 1 && !keys.store.has(id, ep))) serve(id)
                    }
                }
        }
    }

    /** Отправка с ключом текущей эпохи; `409 channel_epoch_stale` — канал заново и один повтор. */
    private suspend fun withEpoch(
        groupId: String,
        send: suspend (Int, ByteArray) -> BackendResult<ChannelPostDto>,
    ): GroupResult<ChannelPost> {
        repeat(2) { attempt ->
            val ep = groups.entry(groupId)?.group?.channelEp ?: return GroupResult.Failed(GroupFailure.NOT_FOUND)
            val key = keys.store.key(groupId, ep)
            if (key == null) {
                askKey(groupId, ep)
                return GroupResult.Failed(GroupFailure.NO_KEY)
            }
            val reply = send(ep, key)
            val stale = (reply as? BackendResult.Failure)?.error.let { it as? BackendError.Http }?.code ==
                BackendErrorCode.CHANNEL_EPOCH_STALE
            if (!stale || attempt == 1) return applied(groupId, reply)
            groups.refresh(groupId)
        }
        error("unreachable")
    }

    /** Ответ с постом — в ленту и моделью. */
    private suspend fun applied(groupId: String, reply: BackendResult<ChannelPostDto>): GroupResult<ChannelPost> =
        when (reply) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> {
                store.merge(groupId, listOf(reply.value), 0)
                GroupResult.Done(model(groupId, reply.value, groups.entry(groupId)?.group?.myMemberId))
            }
        }

    private fun channels(): List<GroupEntry> = groups.groups.value.filter { it.group.isChannel }

    private fun view(groupId: String): Flow<List<ChannelPost>> =
        combine(store.logs, keys.store.changes, groups.groups) { logs, _, entries ->
            val me = entries.firstOrNull { it.group.id == groupId }?.group?.myMemberId
            logs[groupId]?.posts.orEmpty().map { model(groupId, it, me) }
        }

    private fun model(groupId: String, dto: ChannelPostDto, me: String?): ChannelPost {
        val deleted = dto.deletedAt != null || dto.body == null
        val content = if (deleted) null else open(groupId, dto)
        val key = content?.attachment?.takeIf { it.id in dto.attachmentIds }
        if (key != null && registered.add(key.id)) attachmentKeys?.put(key)
        val sticker = content?.st?.model()
        return ChannelPost(
            id = dto.id,
            num = dto.num,
            seq = dto.seq,
            authorMemberId = dto.authorMemberId.lowercase(),
            parentId = dto.parentId?.lowercase(),
            ep = dto.ep,
            createdAt = dto.createdAt,
            editedAt = dto.editedAt,
            deleted = deleted,
            pinned = dto.pinned,
            commentCount = dto.commentCount,
            views = dto.views,
            reactions = dto.reactions.counts,
            myReaction = dto.reactions.mine,
            text = content?.text,
            attachment = key?.let { ChannelAttachment(it.id, it.mime, it.name, it.size) },
            sticker = sticker,
            linkPreview = content?.lp?.takeIf { sticker == null }?.received(content.text, key != null),
            authorName = content?.n,
            replyTo = content?.r,
            locked = !deleted && content == null,
            mine = me != null && dto.authorMemberId.equals(me, ignoreCase = true),
        )
    }

    private fun open(groupId: String, dto: ChannelPostDto): ChannelContentDto? {
        val body = dto.body ?: return null
        val key = keys.store.key(groupId, dto.ep) ?: return null
        val plain = ChannelCipher.open(key, groupId, dto.ep, dto.clientId, body) ?: return null
        return runCatching { JSON.decodeFromString(ChannelContentDto.serializer(), plain.decodeToString()) }.getOrNull()
    }

    private fun encode(content: ChannelContentDto): ByteArray =
        JSON.encodeToString(ChannelContentDto.serializer(), content).toByteArray()

    private fun fail(error: BackendError): GroupResult.Failed {
        val code = (error as? BackendError.Http)?.code
        return GroupResult.Failed(
            when (code) {
                BackendErrorCode.CHANNEL_COMMENTS_OFF -> GroupFailure.COMMENTS_OFF
                BackendErrorCode.CHANNEL_EPOCH_STALE -> GroupFailure.NO_KEY
                BackendErrorCode.CHANNEL_POST_NOT_FOUND -> GroupFailure.NOT_FOUND
                else -> GroupFailure.from(error)
            },
        )
    }

    private companion object {
        /** Постов за запрос ленты (сервер — до 200). */
        const val PAGE = 200
        val JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }
}
