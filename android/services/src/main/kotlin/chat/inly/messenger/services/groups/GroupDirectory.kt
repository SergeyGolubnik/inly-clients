/*
 * GroupDirectory.kt
 * Inly Android · Services · Группы
 *
 * Что делает: держит мои группы и их участников (диск → память → сервер), выполняет действия экранов через
 * GroupsBackend и отдаёт шифрованию получателей группы и адрес отправителя (protocol/groups.md, ADR-071).
 * Зачем: отправка и расшифровка в группе знают, кому шифровать и чей это конверт, без запроса к серверу на каждое
 * сообщение; список групп виден сразу после запуска, без сети.
 * Связи: реализует GroupsService; пользуется SealedMessagesBackend (получатели, адрес); снимок — GroupSnapshotFile.
 */

package chat.inly.messenger.services.groups

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.e2e.E2eContent
import chat.inly.messenger.services.e2e.E2eEngine
import chat.inly.messenger.services.e2e.GroupRecipient
import chat.inly.messenger.services.messages.GroupTimerChange
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Снимок групп на диске (JSON); `null` — нет. */
internal interface GroupSnapshotFile {
    /** Прочитать. */
    fun read(): String?

    /** Записать. */
    fun write(text: String)
}

/** Снимок в файле [file] папки приложения. */
internal class FileGroupSnapshot(private val file: File) : GroupSnapshotFile {
    override fun read(): String? = runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()

    override fun write(text: String) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(text)
            tmp.renameTo(file)
        }.onFailure { AppLog.note("groups: снимок не записан (${it.javaClass.simpleName})") }
    }
}

/**
 * Каталог групп.
 *
 * @property backend маршруты `/v1/groups*`.
 * @property engine шифрование копии жалобы и её расшифровка; `null` — без жалоб.
 * @property snapshot снимок на диске.
 * @property newId id для `client_id`.
 */
@Suppress("TooManyFunctions") // по действию на экран группы + доступ шифрования
internal class GroupDirectory(
    private val backend: GroupsBackend,
    private val engine: E2eEngine?,
    private val snapshot: GroupSnapshotFile?,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : GroupsService {
    private val state = MutableStateFlow(load())
    override val groups: StateFlow<List<GroupEntry>> = state.asStateFlow()

    /** Заявки не входят в GroupEntry, поэтому одинаковый снимок тоже важен. */
    override val refreshed = MutableSharedFlow<String?>()

    /** Сброс плашки и незавершённых запросов при смене членства. */
    var onMembershipChanged: ((String) -> Unit)? = null

    /** Таймер исчезающих группы сменился (C-0068): графы пишут строку в ленту группы. */
    @Volatile
    var onTimerChanged: ((GroupTimerChange) -> Unit)? = null

    /** Таймер исчезающих группы [groupId] из памяти, секунды; группы нет — `0`. */
    fun timer(groupId: String): Int = find(groupId)?.group?.disappearS ?: 0

    /** Один refresh за раз: два кадра group_changed подряд не перемешивают список. */
    private val lock = Mutex()

    // ---- для шифрования ----

    /** Группа из памяти; нет — с сервера. */
    suspend fun entry(groupId: String): GroupEntry? =
        find(groupId) ?: run {
            refresh(groupId)
            find(groupId)
        }

    /** Получатели сообщения группы: все участники, кроме меня; `null` — группы нет. */
    suspend fun recipients(groupId: String): List<GroupRecipient>? =
        entry(groupId)?.members?.filterNot { it.me }?.map { GroupRecipient(it.memberId, it.contactId) }

    /** Адрес libsignal отправителя [memberId]; участника не знаем — перечитать группу (новый участник). */
    suspend fun senderAddress(groupId: String, memberId: String): String? {
        val known = find(groupId)?.member(memberId) ?: run {
            refresh(groupId)
            find(groupId)?.member(memberId)
        }
        return known?.let { GroupRecipient(it.memberId, it.contactId).address(groupId) }
    }

    private fun find(groupId: String): GroupEntry? = state.value.firstOrNull { it.group.id == groupId }

    // ---- GroupsService ----

    override suspend fun refresh(): GroupResult<Unit> = lock.withLock {
        val list = when (val reply = backend.list()) {
            is BackendResult.Failure -> return@withLock fail(reply.error)
            is BackendResult.Success -> reply.value
        }
        val entries = list.mapNotNull { dto -> loadListedGroup(dto) }
        currentCoroutineContext().ensureActive()
        publish(entries)
        GroupResult.Done(Unit)
    }.also { result ->
        if (result is GroupResult.Done) refreshed.emit(null)
    }

    /** Список подтвердил членство. При обрыве запроса состава берём прежних участников только для того же членства. */
    private suspend fun loadListedGroup(dto: GroupDto): GroupEntry? {
        currentCoroutineContext().ensureActive()
        return when (val details = backend.get(dto.id)) {
            is BackendResult.Success -> entryOf(details.value)
            is BackendResult.Failure -> {
                if (details.error != BackendError.Network) return null
                // Роль и идентификатор участника берём из свежего списка.
                val group = dto.toGroup()
                find(group.id)?.takeIf { it.group.myMemberId == group.myMemberId }?.copy(group = group)
            }
        }
    }

    override suspend fun refresh(groupId: String): GroupResult<Unit> = lock.withLock {
        when (val reply = backend.get(groupId)) {
            is BackendResult.Success -> {
                val fresh = entryOf(reply.value)
                publish(state.value.filterNot { it.group.id == groupId } + fresh)
                GroupResult.Done(Unit)
            }
            is BackendResult.Failure -> {
                // Меня удалили или группы нет: из списка убрать, история чата остаётся на телефоне.
                if ((reply.error as? BackendError.Http)?.code == BackendErrorCode.GROUP_NOT_FOUND) {
                    publish(state.value.filterNot { it.group.id == groupId })
                }
                fail(reply.error)
            }
        }
    }.also { result ->
        // Вне lock: подписчик может сам обратиться к каталогу.
        if (result is GroupResult.Done) refreshed.emit(groupId)
    }

    override suspend fun create(title: String, contactIds: List<String>): GroupResult<String> =
        when (val reply = backend.create(newId(), title, contactIds)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> {
                val id = reply.value.id.lowercase()
                refresh(id)
                GroupResult.Done(id)
            }
        }

    /** Новый канал (C-0073): добавленные контакты — подписчики. */
    suspend fun createChannel(title: String, contactIds: List<String>): GroupResult<String> =
        when (val reply = backend.createChannel(newId(), title, contactIds)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> {
                val id = reply.value.id.lowercase()
                refresh(id)
                GroupResult.Done(id)
            }
        }

    /** Переключатель комментариев канала (C-0073). */
    suspend fun setComments(groupId: String, on: Boolean): GroupResult<Unit> =
        after(groupId, backend.setComments(groupId, on))

    override suspend fun rename(groupId: String, title: String): GroupResult<Unit> =
        after(groupId, backend.update(groupId, title = title))

    override suspend fun setJoinApproval(groupId: String, approval: Boolean): GroupResult<Unit> =
        after(groupId, backend.update(groupId, joinApproval = approval))

    override suspend fun setDisappear(groupId: String, seconds: Int): GroupResult<Unit> =
        after(groupId, backend.update(groupId, disappearS = seconds))

    override suspend fun setMuted(groupId: String, muted: Boolean): GroupResult<Unit> =
        after(groupId, backend.update(groupId, muted = muted))

    override suspend fun setPhoto(groupId: String, jpeg: ByteArray?): GroupResult<Unit> =
        after(groupId, backend.setPhoto(groupId, jpeg))

    override suspend fun addMembers(groupId: String, contactIds: List<String>): GroupResult<Unit> =
        after(groupId, backend.addMembers(groupId, contactIds))

    override suspend fun removeMember(groupId: String, memberId: String): GroupResult<Unit> =
        after(groupId, backend.removeMember(groupId, memberId))

    override suspend fun leave(groupId: String): GroupResult<Unit> {
        val me = find(groupId)?.group?.myMemberId ?: return GroupResult.Failed(GroupFailure.NOT_FOUND)
        return when (val reply = backend.removeMember(groupId, me)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> {
                lock.withLock { publish(state.value.filterNot { it.group.id == groupId }) }
                GroupResult.Done(Unit)
            }
        }
    }

    override suspend fun setRole(groupId: String, memberId: String, role: GroupRole): GroupResult<Unit> =
        after(groupId, backend.setRole(groupId, memberId, role.wire))

    override suspend fun delete(groupId: String): GroupResult<Unit> = when (val reply = backend.delete(groupId)) {
        is BackendResult.Failure -> fail(reply.error)
        is BackendResult.Success -> {
            lock.withLock { publish(state.value.filterNot { it.group.id == groupId }) }
            GroupResult.Done(Unit)
        }
    }

    override suspend fun createInvite(groupId: String): GroupResult<String> =
        when (val reply = backend.invite(groupId)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success ->
                reply.value?.let { GroupResult.Done(it.url) } ?: GroupResult.Failed(GroupFailure.OTHER)
        }

    override suspend fun revokeInvite(groupId: String): GroupResult<Unit> =
        when (val reply = backend.invite(groupId, revoke = true)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> GroupResult.Done(Unit)
        }

    override suspend fun preview(code: String): GroupResult<GroupInvitePreview> =
        when (val reply = backend.preview(code)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> with(reply.value) {
                GroupResult.Done(toPreview())
            }
        }

    override suspend fun join(code: String): GroupResult<GroupJoin> = when (val reply = backend.join(code)) {
        is BackendResult.Failure -> fail(reply.error)
        is BackendResult.Success -> {
            val joined = reply.value.group?.id?.lowercase()
            if (joined != null) {
                refresh(joined)
                GroupResult.Done(GroupJoin.Joined(joined))
            } else {
                GroupResult.Done(GroupJoin.Pending(reply.value.groupId.orEmpty().lowercase()))
            }
        }
    }

    override suspend fun requests(groupId: String): GroupResult<List<GroupJoinRequest>> =
        when (val reply = backend.requests(groupId)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> GroupResult.Done(
                reply.value.map { GroupJoinRequest(it.id.lowercase(), it.contactId?.lowercase(), it.createdAt) },
            )
        }

    override suspend fun decide(groupId: String, requestId: String, approve: Boolean): GroupResult<Unit> =
        after(groupId, backend.decide(groupId, requestId, approve))

    override suspend fun report(groupId: String, messageId: String, text: String?, reason: String): GroupResult<Unit> {
        val engine = engine ?: return GroupResult.Failed(GroupFailure.OTHER)
        val entry = entry(groupId) ?: return GroupResult.Failed(GroupFailure.NOT_FOUND)
        val admins = entry.members
            .filter { !it.me && it.role.canManage }
            .map { GroupRecipient(it.memberId, it.contactId) }
        val plain = JSON.encodeToString(E2eContent.serializer(), E2eContent(text = text, g = groupId)).toByteArray()
        // Копия — только владельцу и админам; свои другие устройства её не получают (сервер их не ждёт).
        val envelopes = engine.sealGroup(groupId, admins, plain)?.filter { it.memberId != null }
            ?: return GroupResult.Failed(GroupFailure.NETWORK)
        return when (val reply = backend.report(groupId, messageId, reason, envelopes)) {
            is BackendResult.Failure -> fail(reply.error)
            is BackendResult.Success -> GroupResult.Done(Unit)
        }
    }

    override suspend fun reports(groupId: String): GroupResult<List<GroupReport>> {
        val list = when (val reply = backend.reports(groupId)) {
            is BackendResult.Failure -> return fail(reply.error)
            is BackendResult.Success -> reply.value
        }
        return GroupResult.Done(
            list.map { dto ->
                val address = senderAddress(groupId, dto.reporterMemberId.lowercase())
                val plain = dto.envelope?.let { env -> address?.let { engine?.open(it, false, env) } }
                val text = plain?.let {
                    runCatching { JSON.decodeFromString(E2eContent.serializer(), it.decodeToString()).text }.getOrNull()
                }
                GroupReport(
                    id = dto.id.lowercase(),
                    messageId = dto.messageId.lowercase(),
                    senderMemberId = dto.senderMemberId?.lowercase(),
                    reporterMemberId = dto.reporterMemberId.lowercase(),
                    reason = dto.reason,
                    text = text,
                )
            },
        )
    }

    override suspend fun resolve(groupId: String, reportId: String, action: String): GroupResult<Unit> =
        after(groupId, backend.resolve(groupId, reportId, action))

    // ---- внутреннее ----

    /** Итог изменения: удалось — перечитать группу. */
    private suspend fun after(groupId: String, reply: BackendResult<*>): GroupResult<Unit> = when (reply) {
        is BackendResult.Failure -> fail(reply.error)
        is BackendResult.Success -> {
            refresh(groupId)
            GroupResult.Done(Unit)
        }
    }

    private fun fail(error: BackendError): GroupResult.Failed = GroupResult.Failed(GroupFailure.from(error))

    private fun entryOf(view: GroupViewDto): GroupEntry =
        GroupEntry(view.group.toGroup(), view.members.map { it.toMember() })

    /**
     * Новый список — в память и на диск (по времени создания). Таймер исчезающих сменился (C-0068) — [onTimerChanged]:
     * строка в ленте группы; группа, которую я ещё не знал, — только если таймер включён.
     */
    private fun publish(entries: List<GroupEntry>) {
        val sorted = entries.sortedBy { it.group.createdAt }
        val before = state.value.associate { it.group.id to it.group.disappearS }
        // До публикации нового каталога сбрасываем старые комнаты, в том числе при полной синхронизации.
        val current = sorted.mapTo(mutableSetOf()) { it.group.id }
        for (id in before.keys) if (id !in current) onMembershipChanged?.invoke(id)
        for (id in current) if (id !in before) onMembershipChanged?.invoke(id)
        for (entry in sorted) {
            val group = entry.group
            if (group.disappearS == (before[group.id] ?: 0)) continue
            val mine = group.disappearBy != null && group.disappearBy == group.myMemberId
            onTimerChanged?.invoke(GroupTimerChange(group.id, group.disappearS, group.disappearBy, mine))
        }
        state.update { sorted }
        snapshot?.write(JSON.encodeToString(ListSerializer(SnapshotDto.serializer()), sorted.map(SnapshotDto::of)))
    }

    /** Снимок с диска; битый или нет — пусто. */
    private fun load(): List<GroupEntry> {
        val text = snapshot?.read() ?: return emptyList()
        return runCatching { JSON.decodeFromString(ListSerializer(SnapshotDto.serializer()), text).map { it.entry() } }
            .getOrElse { emptyList() }
    }

    /** Группа на диске: те же DTO, что у сервера. */
    @Serializable
    private data class SnapshotDto(val group: GroupDto, val members: List<GroupMemberDto>) {
        fun entry(): GroupEntry = GroupEntry(group.toGroup(), members.map { it.toMember() })

        companion object {
            fun of(e: GroupEntry): SnapshotDto = SnapshotDto(
                group = GroupDto(
                    id = e.group.id,
                    title = e.group.title,
                    photoVersion = e.group.photoVersion,
                    myRole = e.group.myRole.wire,
                    myMemberId = e.group.myMemberId,
                    joinApproval = e.group.joinApproval,
                    muted = e.group.muted,
                    memberCount = e.group.memberCount,
                    createdAt = e.group.createdAt,
                    disappearS = e.group.disappearS,
                    disappearBy = e.group.disappearBy,
                ),
                members = e.members.map {
                    GroupMemberDto(it.memberId, it.role.wire, it.contactId, it.me, it.avatarVersion, it.devices)
                },
            )
        }
    }

    private companion object {
        private val JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}
