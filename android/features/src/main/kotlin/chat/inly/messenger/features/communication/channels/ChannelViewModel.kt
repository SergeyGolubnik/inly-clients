/*
 * ChannelViewModel.kt
 * Inly Android · Общение · Каналы · ViewModel экрана
 *
 * Что делает: ведёт экран канала: лента постов и ожидание ключа из ChannelService, группа из GroupsService,
 * синхронизация при открытии, отметка прочитанного после показа, отправка и правка постов, удаление, закреп,
 * реакции, ветка комментариев и переключатель комментариев автора.
 * Зачем: C-0073 Ф5 (ADR-080, protocol/channels.md) — права и действия канала собраны в одном месте, экран только
 * показывает состояние; ответы сервера не затирают новый черновик и другую ветку.
 * Связи: ChannelUiState; ChannelService через узкий интерфейс ChannelActions (конструктор ядра internal);
 * GroupsService; показывает ChannelScreen. Тест — ChannelViewModelTest.
 */

package chat.inly.messenger.features.communication.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.groups.text
import chat.inly.messenger.services.channels.ChannelPost
import chat.inly.messenger.services.channels.ChannelService
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import chat.inly.messenger.services.messages.AttachmentFiles
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.PrepareOutcome
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * ViewModel экрана канала.
 *
 * @property groupId id канала.
 * @property channels действия ядра канала.
 * @property groups каталог групп: название, роль, подписчики и переключатель комментариев.
 * @property preparer подготовка фото к отправке.
 * @property files папка файлов вложений: путь подготовленного фото.
 * @property contactLabel метка моего контакта по его id: имя комментатора без `n` (C-0074).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress(
    "TooManyFunctions", // по действию на экран канала, как у групп
    "LargeClass", // фото и вложение — части того же экрана
)
public class ChannelViewModel(
    public val groupId: String,
    private val channels: ChannelActions,
    private val groups: GroupsService,
    private val preparer: AttachmentPreparer,
    private val files: AttachmentFiles,
    private val contactLabel: (String) -> String? = { null },
) : ViewModel() {
    /** Узкие действия ядра канала, нужные экрану (конструктор ChannelService internal). */
    public interface ChannelActions {
        /** Посты канала [groupId] по порядку `num`. */
        public fun posts(groupId: String): Flow<List<ChannelPost>>

        /** Комментарии поста [postId] канала [groupId] по порядку. */
        public fun comments(groupId: String, postId: String): Flow<List<ChannelPost>>

        /** Нет ключа текущей эпохи канала [groupId]. */
        public fun waitingKey(groupId: String): Flow<Boolean>

        /** Дотянуть ленту канала [groupId] с сервера. */
        public suspend fun sync(groupId: String): GroupResult<Unit>

        /** Открытие канала: хвост ленты заново (свежие `views`, C-0074), затем [sync]. */
        public suspend fun refresh(groupId: String): GroupResult<Unit> = sync(groupId)

        /** Отправить пост или комментарий с [parentId]. */
        public suspend fun send(
            groupId: String,
            text: String?,
            parentId: String?,
            attachmentId: String? = null,
        ): GroupResult<ChannelPost>

        /** Загрузить файл вложения поста канала; итог — id вложения для [send]. */
        public suspend fun uploadAttachment(
            groupId: String,
            file: File,
            mime: String,
            name: String? = null,
        ): GroupResult<String>

        /** Файл вложения поста по id; `null` — файл недоступен. */
        public suspend fun media(attachmentId: String): File?

        /** Изменить текст своего поста [postId]. */
        public suspend fun edit(groupId: String, postId: String, text: String): GroupResult<ChannelPost>

        /** Удалить пост или комментарий [postId]. */
        public suspend fun delete(groupId: String, postId: String): GroupResult<ChannelPost>

        /** Поставить или снять ([emoji] `null`) свою реакцию на [postId]. */
        public suspend fun react(groupId: String, postId: String, emoji: String?): GroupResult<ChannelPost>

        /** Закрепить или открепить пост [postId]. */
        public suspend fun pin(groupId: String, postId: String, pinned: Boolean): GroupResult<ChannelPost>

        /** Отметить прочитанным до [num]. */
        public suspend fun markRead(groupId: String, num: Long)

        /** Включить или выключить комментарии канала [groupId]. */
        public suspend fun setComments(groupId: String, on: Boolean): GroupResult<Unit>
    }

    /**
     * Часть состояния, которой владеет экран.
     *
     * @property draft черновик поста или правки.
     * @property error текст отказа последней операции.
     * @property openPostId пост с открытой веткой комментариев.
     * @property commentsDraft черновик комментария открытой ветки.
     * @property commentsError текст отказа открытой ветки.
     * @property editingId пост, который правится.
     * @property pendingPhoto выбранное фото нового поста; `null` — фото не приложено.
     * @property posting идёт подготовка, загрузка или отправка поста.
     * @property scrollToPostId успешно отправленный пост до подтверждения прокрутки.
     * @property media файлы вложений ленты: id → путь (`null` — недоступен).
     */
    private data class Local(
        val draft: String = "",
        val error: UiText? = null,
        val openPostId: String? = null,
        val commentsDraft: String = "",
        val commentsError: UiText? = null,
        val editingId: String? = null,
        val pendingPhoto: ChannelUiState.PendingPhoto? = null,
        val posting: Boolean = false,
        val scrollToPostId: String? = null,
        val media: Map<String, String?> = emptyMap(),
    )

    /** Комментарии ветки с id поста, которому они принадлежат. */
    private data class TaggedComments(val postId: String, val rows: List<ChannelPost>)

    /** События экрана: черновики, ветка, правка и ошибка. */
    private val local = MutableStateFlow(Local())

    /** Идёт отправка поста или комментария: повторное нажатие не шлёт второй запрос. */
    private var sendInFlight: Boolean = false

    /** Идёт подготовка выбранного фото: повторный выбор и отправка не запускаются. */
    private var preparingPhoto: Boolean = false

    /** Уже запрошенные файлы вложений: кэш в памяти VM без повторов. */
    private val mediaRequested: MutableSet<String> = mutableSetOf()

    /**
     * Комментарии открытой ветки; закрыта — пусто. Эмиссия помечается id ветки, а при смене ветки
     * строки сбрасываются в onStart: чужие комментарии не показываются, пока id не совпал.
     */
    private val commentsRows: Flow<TaggedComments?> = local
        .map { it.openPostId }
        .distinctUntilChanged()
        .flatMapLatest { postId ->
            if (postId == null) {
                flowOf(null)
            } else {
                channels.comments(groupId, postId)
                    .onStart { emit(emptyList()) }
                    .map { rows -> TaggedComments(postId, rows) }
            }
        }

    /** Состояние экрана канала. */
    public val uiState: StateFlow<ChannelUiState> = combine(
        channels.posts(groupId),
        channels.waitingKey(groupId),
        commentsRows,
        groups.groups,
        local,
    ) { posts, waiting, comments, entries, own -> stateOf(posts, waiting, comments, entries, own) }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        stateOf(emptyList(), false, null, groups.groups.value, local.value),
    )

    /** Экран открылся: канал синхронизируется с сервера. */
    public fun onAppear() {
        viewModelScope.launch {
            when (val result = channels.refresh(groupId)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> local.update { it.copy(error = result.failure.channelText()) }
            }
        }
    }

    /** Черновик поста или правки изменился. */
    public fun onDraftChange(text: String) {
        local.update { it.copy(draft = text, error = null) }
    }

    /** «Отправить»: правит пост, если идёт правка, иначе шлёт новый пост. */
    public fun onSend() {
        // Состояние на момент нажатия: что и с каким черновиком отправляется.
        val own = local.value
        val text = own.draft.trim()
        // Правящийся пост на момент нажатия; `null` — новый пост.
        val editing = own.editingId
        // Выбранное фото нового поста на момент нажатия.
        val pendingPhoto = own.pendingPhoto
        // Пустой черновик не шлётся; повторное нажатие, пока запрос в работе, второй запрос не шлёт.
        // Фото нового поста позволяет отправить пост без текста; правка фото не прикладывает.
        if (!canSendPost(text, editing, pendingPhoto)) return
        // Строка правящегося поста: править можно только свой живой и открытый пост.
        val target = editing?.let { id -> uiState.value.posts.firstOrNull { it.id == id } }
        if (editing != null && !canEditPost(target)) return
        // Новый пост пишет только автор канала.
        if (editing == null && !uiState.value.canPost) return
        // Черновик на момент нажатия: ответ очищает его, только если он не заменён.
        val sentDraft = own.draft
        sendInFlight = true
        local.update { it.copy(error = null, posting = true) }
        viewModelScope.launch {
            try {
                // Итог отправки или правки поста.
                if (editing != null) {
                    sendEdit(editing, text, sentDraft)
                } else {
                    sendNew(text, sentDraft, pendingPhoto)
                }
            } finally {
                sendInFlight = false
                local.update { it.copy(posting = false) }
            }
        }
    }

    /** Можно ли отправить пост: не занято и есть текст или фото нового поста. */
    private fun canSendPost(
        text: String,
        editing: String?,
        pendingPhoto: ChannelUiState.PendingPhoto?,
    ): Boolean = !sendInFlight && !preparingPhoto && (text.isNotEmpty() || (pendingPhoto != null && editing == null))

    /** Правка поста [editing] с текстом [text]; [sentDraft] — черновик на момент нажатия. */
    private suspend fun sendEdit(editing: String, text: String, sentDraft: String) {
        when (val result = channels.edit(groupId, editing, text)) {
            is GroupResult.Done -> local.update { current -> afterSend(current, sentDraft, editing) }
            is GroupResult.Failed -> local.update { it.copy(error = result.failure.channelText()) }
        }
    }

    /** Новый пост с текстом [text], черновиком [sentDraft] и выбранным фото [photo]. */
    private suspend fun sendNew(text: String, sentDraft: String, photo: ChannelUiState.PendingPhoto?) {
        // Id загруженного вложения; `null` — пост без фото.
        var attachmentId: String? = null
        if (photo != null) {
            // Файл подготовленного фото в папке вложений.
            val file = files.file(photo.localFile)
            when (val upload = channels.uploadAttachment(groupId, file, photo.mime, photo.name)) {
                is GroupResult.Failed -> {
                    local.update { it.copy(error = UiText.Res(R.string.channels_photo_failed)) }
                    return
                }
                is GroupResult.Done -> attachmentId = upload.value
            }
        }
        when (
            val result = channels.send(
                groupId = groupId,
                text = text.ifEmpty { null },
                parentId = null,
                attachmentId = attachmentId,
            )
        ) {
            is GroupResult.Done -> {
                local.update { current ->
                    afterSend(current, sentDraft, editing = null, sentPhoto = photo)
                        .copy(scrollToPostId = result.value.id)
                }
                photo?.localFile?.let(files::remove)
            }
            is GroupResult.Failed -> local.update { it.copy(error = result.failure.channelText()) }
        }
    }

    /** Лента дошла до [postId]. Позднее подтверждение не отменяет переход к следующему посту. */
    public fun onPostScrolled(postId: String) {
        local.update { if (it.scrollToPostId == postId) it.copy(scrollToPostId = null) else it }
    }

    /** Приложить выбранное фото [uri] к новому посту: подготовка и показ в композере. */
    public fun onPickPhoto(uri: String) {
        // Состояние на момент выбора: права автора, отсутствие правки и занятости.
        val own = local.value
        if (!uiState.value.canPost) return
        if (own.editingId != null) return
        if (sendInFlight || preparingPhoto || own.posting) return
        preparingPhoto = true
        local.update { it.copy(error = null, posting = true) }
        viewModelScope.launch {
            try {
                // Итог подготовки выбранного фото.
                val outcome = preparer.photo(uri, hd = false)
                when (outcome) {
                    is PrepareOutcome.Failed -> local.update {
                        it.copy(error = UiText.Res(R.string.channels_photo_failed))
                    }
                    is PrepareOutcome.Ready -> applyPrepared(outcome)
                }
            } finally {
                preparingPhoto = false
                local.update { it.copy(posting = false) }
            }
        }
    }

    /** Готовое фото [ready] становится выбранным; прежнее выбранное фото удаляется. */
    private fun applyPrepared(ready: PrepareOutcome.Ready) {
        // Готовое вложение и его файл в папке вложений.
        val attachment = ready.attachment
        val localFile = attachment.localFile
        if (localFile == null) {
            local.update { it.copy(error = UiText.Res(R.string.channels_photo_failed)) }
            return
        }
        // Прежнее выбранное фото удаляется перед заменой.
        local.value.pendingPhoto?.localFile?.let(files::remove)
        local.update {
            it.copy(
                pendingPhoto = ChannelUiState.PendingPhoto(
                    localFile = localFile,
                    mime = attachment.mime,
                    name = attachment.name,
                ),
            )
        }
    }

    /** Убрать выбранное фото из композера. */
    public fun onRemovePhoto() {
        // Выбранное фото на момент нажатия.
        val photo = local.value.pendingPhoto ?: return
        if (sendInFlight || preparingPhoto) return
        files.remove(photo.localFile)
        local.update { it.copy(pendingPhoto = null, error = null) }
    }

    /** Загрузить файл вложения [attachmentId] в ленту один раз; результат — в [ChannelUiState.media]. */
    public fun loadMedia(attachmentId: String) {
        // Уже запрошенный файл повторно не запрашивается.
        if (!mediaRequested.add(attachmentId)) return
        viewModelScope.launch {
            // Файл вложения с диска или после скачивания.
            val file = channels.media(attachmentId)
            local.update { current -> current.copy(media = current.media + (attachmentId to file?.absolutePath)) }
        }
    }

    /** Файл вложения [attachmentId] для просмотра на весь экран; `null` — не загружен или недоступен. */
    public fun mediaFile(attachmentId: String): File? =
        local.value.media[attachmentId]?.let(::File)?.takeIf(File::exists)

    /** Файл вложения по имени [name] в папке вложений (подготовленное фото). */
    public fun fileOf(name: String): File = files.file(name)

    /** «Изменить»: правится только свой живой и открытый пост. */
    public fun onEdit(postId: String) {
        if (sendInFlight || preparingPhoto) return
        // Строка поста на момент нажатия.
        val post = uiState.value.posts.firstOrNull { it.id == postId } ?: return
        if (!post.mine || post.deleted || post.locked) return
        // Выбранное фото нового поста убирается при переходе к правке.
        local.value.pendingPhoto?.localFile?.let(files::remove)
        local.update {
            it.copy(
                editingId = postId,
                draft = post.text.orEmpty(),
                error = null,
                pendingPhoto = null,
            )
        }
    }

    /** Правка отменена: поле очищается, если она шла. */
    public fun onCancelEdit() {
        local.update { own -> if (own.editingId == null) own else own.copy(editingId = null, draft = "") }
    }

    /** «Удалить» пост или комментарий [postId]. */
    public fun onDelete(postId: String) {
        // Состояние на момент нажатия: пост и мои права на удаление.
        val state = uiState.value
        val post = state.posts.firstOrNull { it.id == postId } ?: return
        if (post.deleted || !(state.canPost || post.mine)) return
        // Текст удаляемого поста: по нему видно, был ли черновик его правкой.
        val editedText = post.text.orEmpty()
        local.update { it.copy(error = null) }
        viewModelScope.launch {
            when (val result = channels.delete(groupId, postId)) {
                is GroupResult.Done -> local.update { current ->
                    if (current.editingId != postId) return@update current
                    // Черновик правки удалённого поста убирается, только если его не сменили.
                    val draft = if (current.draft == editedText) "" else current.draft
                    current.copy(editingId = null, draft = draft)
                }
                is GroupResult.Failed -> local.update { it.copy(error = result.failure.channelText()) }
            }
        }
    }

    /** Закрепить ([pinned] `true`) или открепить пост [postId]. */
    public fun onPin(postId: String, pinned: Boolean) {
        if (!uiState.value.canPost) return
        local.update { it.copy(error = null) }
        viewModelScope.launch {
            when (val result = channels.pin(groupId, postId, pinned)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> local.update { it.copy(error = result.failure.channelText()) }
            }
        }
    }

    /** Реакция [emoji] на пост [postId]; повторная та же снимается (`null`). */
    public fun onReact(postId: String, emoji: String) {
        // Пост на момент нажатия; удалённому реакция не ставится.
        val post = uiState.value.posts.firstOrNull { it.id == postId } ?: return
        if (post.deleted) return
        // Моя текущая реакция на пост.
        val mine = post.myReaction
        val next = if (mine == emoji) null else emoji
        local.update { it.copy(error = null) }
        viewModelScope.launch {
            when (val result = channels.react(groupId, postId, next)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> local.update { it.copy(error = result.failure.channelText()) }
            }
        }
    }

    /** Ветка комментариев поста [postId] открыта: комментарии читаются и лента догоняется. */
    public fun openComments(postId: String) {
        local.update { it.copy(openPostId = postId, commentsDraft = "", commentsError = null, error = null) }
        viewModelScope.launch {
            when (val result = channels.sync(groupId)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> local.update { current ->
                    // Отказ синхронизации не всплывает в уже открытой другой ветке.
                    if (current.openPostId != postId) {
                        current
                    } else {
                        current.copy(commentsError = result.failure.channelText())
                    }
                }
            }
        }
    }

    /** Ветка комментариев закрыта; черновик поста не трогается. */
    public fun closeComments() {
        local.update { own ->
            if (own.openPostId == null) own else own.copy(openPostId = null, commentsDraft = "", commentsError = null)
        }
    }

    /** Черновик комментария открытой ветки изменился. */
    public fun onCommentsDraftChange(text: String) {
        local.update { own ->
            if (own.openPostId == null) own else own.copy(commentsDraft = text, commentsError = null)
        }
    }

    /** «Отправить» комментарий в открытую ветку. */
    public fun onSendComment() {
        // Состояние на момент нажатия: ветка и её черновик.
        val own = local.value
        val postId = own.openPostId ?: return
        val text = own.commentsDraft.trim()
        // Под удалённым постом новый ответ не отправляется (ERR-0363).
        if (text.isEmpty() || uiState.value.commentsBranch?.readOnly == true) return
        // Повторное нажатие, пока запрос в работе, второй запрос не шлёт.
        if (sendInFlight) return
        // Черновик ветки на момент нажатия: ответ очищает его, только если ветка и текст те же.
        val sentDraft = own.commentsDraft
        sendInFlight = true
        local.update { it.copy(commentsError = null) }
        viewModelScope.launch {
            try {
                when (val result = channels.send(groupId, text, postId)) {
                    is GroupResult.Done -> local.update { current ->
                        // Черновик очищается, только пока открыта та же ветка и текст не заменён.
                        if (current.openPostId != postId || current.commentsDraft != sentDraft) {
                            current
                        } else {
                            current.copy(commentsDraft = "")
                        }
                    }
                    is GroupResult.Failed -> local.update { current ->
                        // Отказ ветки показывается в ней же и не всплывает в другой ветке.
                        if (current.openPostId != postId) {
                            current
                        } else {
                            current.copy(commentsError = result.failure.channelText())
                        }
                    }
                }
            } finally {
                sendInFlight = false
            }
        }
    }

    /** Автор включает или выключает комментарии канала. */
    public fun toggleComments() {
        // Текущее состояние: роль и переключатель комментариев.
        val state = uiState.value
        if (!state.canPost) return
        local.update { it.copy(error = null) }
        viewModelScope.launch {
            when (val result = channels.setComments(groupId, !state.comments)) {
                is GroupResult.Done -> Unit
                is GroupResult.Failed -> local.update { it.copy(error = result.failure.channelText()) }
            }
        }
    }

    /** Лента показана: последний пост [num] отмечается прочитанным. */
    public fun onPostsShown(num: Long) {
        if (num <= 0) return
        viewModelScope.launch { channels.markRead(groupId, num) }
    }

    /** Пост [post] можно править: он мой, не удалён и открыт ключом. */
    private fun canEditPost(post: ChannelUiState.Post?): Boolean =
        post != null && post.mine && !post.deleted && !post.locked

    /**
     * Состояние после успешной отправки: черновик и правка не затирают начатое заново.
     * Выбранное фото очищается, если его не заменили во время отправки.
     */
    private fun afterSend(
        current: Local,
        sentDraft: String,
        editing: String?,
        sentPhoto: ChannelUiState.PendingPhoto? = null,
    ): Local {
        // Черновик очищается, только если пользователь не начал писать новый.
        val draft = if (current.draft == sentDraft && current.editingId == editing) "" else current.draft
        // Правка завершается, если экран всё ещё правит тот же пост.
        val editingNow = if (current.editingId == editing) null else current.editingId
        // Выбранное фото очищается, если его не заменили во время отправки.
        val photo = if (current.pendingPhoto == sentPhoto) null else current.pendingPhoto
        return current.copy(draft = draft, editingId = editingNow, pendingPhoto = photo)
    }

    /** Состояние по ленте [posts], ожиданию ключа [waiting], комментариям [comments] и своим данным [own]. */
    private fun stateOf(
        posts: List<ChannelPost>,
        waiting: Boolean,
        comments: TaggedComments?,
        entries: List<GroupEntry>,
        own: Local,
    ): ChannelUiState {
        // Группа канала в каталоге: название, роль и участники (имя комментатора).
        val entry = entries.firstOrNull { it.group.id.equals(groupId, ignoreCase = true) }
        val group = entry?.group
        // Название канала: подпись поста без имени автора (C-0073).
        val channelTitle = group?.title.orEmpty()
        // Открытая ветка комментариев, если она есть; строки другой ветки игнорируются.
        val branch = own.openPostId?.let { postId ->
            val rows = comments?.takeIf { it.postId == postId }?.rows.orEmpty()
            ChannelUiState.CommentsBranch(
                postId = postId,
                rows = rows.sortedBy { it.num }.map { postRow(it, channelTitle, entry) }.toImmutableList(),
                draft = own.commentsDraft,
                error = own.commentsError,
                readOnly = posts.any { it.id == postId && it.deleted },
            )
        }
        return ChannelUiState(
            title = channelTitle,
            subscriberCount = group?.subscriberCount ?: 0,
            canPost = group?.myRole?.canManage == true,
            comments = group?.comments == true,
            waitingKey = waiting,
            posts = posts.sortedBy { it.num }.map { postRow(it, channelTitle, entry) }.toImmutableList(),
            draft = own.draft,
            error = own.error,
            commentsBranch = branch,
            editingId = own.editingId,
            pendingPhoto = own.pendingPhoto,
            posting = own.posting,
            scrollToPostId = own.scrollToPostId,
            media = own.media.toImmutableMap(),
        )
    }

    /**
     * Подпись автора [post]: имя из содержимого (`n`); у поста без него — название канала [channelTitle];
     * у своего комментария — «Вы», у чужого — метка контакта из [entry], имя или роль (C-0074, C-0076).
     */
    private fun authorOf(post: ChannelPost, channelTitle: String, entry: GroupEntry?): UiText {
        if (post.parentId != null && post.mine) return UiText.Res(R.string.groups_member_me)
        // Участник-автор по `member_id` и его метка у меня в контактах.
        val member = entry?.members?.firstOrNull { it.memberId.equals(post.authorMemberId, ignoreCase = true) }
        val label = member?.contactId?.let(contactLabel)?.takeIf { it.isNotBlank() }
        val written = post.authorName?.takeIf { it.isNotBlank() }
        return when {
            post.parentId == null && written != null -> UiText.Raw(written)
            post.parentId == null && channelTitle.isNotBlank() -> UiText.Raw(channelTitle)
            label != null -> UiText.Raw(label)
            written != null -> UiText.Raw(written)
            member != null && !member.role.canManage -> UiText.Res(R.string.channels_subscriber_role)
            else -> UiText.Res(R.string.channels_author_unknown)
        }
    }

    /** Строка поста [post] для экрана; [channelTitle] — подпись поста без имени автора, [entry] — участники. */
    private fun postRow(post: ChannelPost, channelTitle: String, entry: GroupEntry?): ChannelUiState.Post {
        // Счётчики реакций с отметкой моей; моя реакция есть, даже если сервер не прислал счётчик.
        val counts = post.reactions.filterValues { it > 0 }.map { (emoji, count) ->
            ChannelUiState.Reaction(emoji, count, emoji == post.myReaction)
        }.sortedByDescending { it.count }
        // Моя реакция строкой: сервер мог не прислать счётчик для неё.
        val myReaction = post.myReaction
        // Вложение поста: фото ленты и имя файла для подписи или заглушки.
        val attachment = post.attachment
        val photoId = attachment?.takeIf { it.mime.startsWith("image/") }?.id
        val attachmentName = attachment?.name
        val reactions: ImmutableList<ChannelUiState.Reaction> = if (
            myReaction != null && counts.none { it.emoji == myReaction }
        ) {
            (counts + ChannelUiState.Reaction(myReaction, 1, true)).toImmutableList()
        } else {
            counts.toImmutableList()
        }
        return ChannelUiState.Post(
            id = post.id,
            num = post.num,
            text = post.text,
            author = authorOf(post, channelTitle, entry),
            createdAt = post.createdAt,
            edited = post.editedAt != null,
            pinned = post.pinned,
            reactions = reactions,
            myReaction = post.myReaction,
            commentCount = post.commentCount,
            views = post.views,
            locked = post.locked,
            deleted = post.deleted,
            mine = post.mine,
            photoId = photoId,
            attachmentName = attachmentName,
        )
    }

    /**
     * Действия ядра через настоящий ChannelService.
     *
     * @property service сервис каналов приложения.
     */
    private class ServiceActions(private val service: ChannelService) : ChannelActions {
        /** Посты канала [groupId]. */
        override fun posts(groupId: String): Flow<List<ChannelPost>> = service.posts(groupId)

        /** Комментарии ветки поста [postId]. */
        override fun comments(groupId: String, postId: String): Flow<List<ChannelPost>> =
            service.comments(groupId, postId)

        /** Ожидание ключа канала [groupId]. */
        override fun waitingKey(groupId: String): Flow<Boolean> = service.waitingKey(groupId)

        /** Синхронизация ленты канала [groupId]. */
        override suspend fun sync(groupId: String): GroupResult<Unit> = service.sync(groupId)

        /** Хвост ленты заново и синхронизация. */
        override suspend fun refresh(groupId: String): GroupResult<Unit> = service.refresh(groupId)

        /** Отправка поста или комментария. */
        override suspend fun send(
            groupId: String,
            text: String?,
            parentId: String?,
            attachmentId: String?,
        ): GroupResult<ChannelPost> =
            service.send(groupId = groupId, text = text, attachmentId = attachmentId, parentId = parentId)

        /** Загрузка вложения поста. */
        override suspend fun uploadAttachment(
            groupId: String,
            file: File,
            mime: String,
            name: String?,
        ): GroupResult<String> = service.uploadAttachment(groupId, file, mime, name)

        /** Файл вложения поста. */
        override suspend fun media(attachmentId: String): File? = service.media(attachmentId)

        /** Правка своего поста. */
        override suspend fun edit(groupId: String, postId: String, text: String): GroupResult<ChannelPost> =
            service.edit(groupId, postId, text)

        /** Удаление поста или комментария. */
        override suspend fun delete(groupId: String, postId: String): GroupResult<ChannelPost> =
            service.delete(groupId, postId)

        /** Реакция на пост. */
        override suspend fun react(groupId: String, postId: String, emoji: String?): GroupResult<ChannelPost> =
            service.react(groupId, postId, emoji)

        /** Закреп поста. */
        override suspend fun pin(groupId: String, postId: String, pinned: Boolean): GroupResult<ChannelPost> =
            service.pin(groupId, postId, pinned)

        /** Отметка прочитанного. */
        override suspend fun markRead(groupId: String, num: Long) = service.markRead(groupId, num)

        /** Переключатель комментариев. */
        override suspend fun setComments(groupId: String, on: Boolean): GroupResult<Unit> =
            service.setComments(groupId, on)
    }

    /** Сборка ViewModel с настоящим сервисом каналов. */
    public companion object {
        /** ViewModel канала [groupId] поверх сервиса [service], каталога [groups] и меток контактов [contactLabel]. */
        public fun of(
            groupId: String,
            service: ChannelService,
            groups: GroupsService,
            preparer: AttachmentPreparer,
            files: AttachmentFiles,
            contactLabel: (String) -> String? = { null },
        ): ChannelViewModel = ChannelViewModel(groupId, ServiceActions(service), groups, preparer, files, contactLabel)

        /** Сколько держать подписку после ухода с экрана. */
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** Текст отказа операции с каналом: свои тексты каналов, остальное — как у групп. */
internal fun GroupFailure.channelText(): UiText = when (this) {
    GroupFailure.COMMENTS_OFF -> UiText.Res(R.string.channels_error_commentsOff)
    GroupFailure.NO_KEY -> UiText.Res(R.string.channels_error_noKey)
    GroupFailure.NEEDS_UPDATE -> UiText.Res(R.string.channels_error_needsUpdate)
    else -> text()
}
