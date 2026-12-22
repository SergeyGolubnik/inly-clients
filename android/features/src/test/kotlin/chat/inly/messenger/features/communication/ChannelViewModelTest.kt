/*
 * ChannelViewModelTest.kt
 * Inly Android · Тесты · Общение · Каналы
 *
 * Что делает: проверяет состояние и действия экрана канала: подписчику писать нельзя, автор отправляет пост через
 * ядро, повторная та же реакция снимает её, отказ комментариев показывается текстом, ветка комментариев тянется с
 * сервера, а поздний ответ не затирает новый черновик или другую ветку.
 * Зачем: права канала (protocol/channels.md), реакции и комментарии — основа Ф5; ответы сервера приходят позже
 * действий пользователя, и черновик не должен теряться.
 * Связи: ChannelViewModel; действия ядра — фейк ChannelActions в этом файле, каталог групп — PreviewGroups.
 */

package chat.inly.messenger.features.communication

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.channels.ChannelViewModel
import chat.inly.messenger.features.communication.preview.PreviewGroups
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.channels.ChannelAttachment
import chat.inly.messenger.services.channels.ChannelPost
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.testing.FakeAttachmentFiles
import chat.inly.messenger.services.testing.FakeAttachmentPreparer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Тесты ViewModel экрана канала. */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass") // тесты всех действий экрана канала собраны в одном файле
class ChannelViewModelTest {
    /** Действия ядра канала в памяти. */
    private val actions = FakeChannels()

    /** Подготовка фото в памяти. */
    private val preparer = FakeAttachmentPreparer()

    /** Папка вложений в памяти. */
    private val files = FakeAttachmentFiles()

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Подписчику писать нельзя: canPost ложно, комментарии и число подписчиков берутся из группы. */
    @Test
    fun subscriberCannotPost() = runTest {
        // ViewModel подписчика канала с включёнными комментариями.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Тогда: поле ввода не показывается, а число подписчиков и комментарии видны.
        val state = viewModel.uiState.value
        assertFalse(state.canPost)
        assertTrue(state.comments)
        assertEquals(5, state.subscriberCount)
        assertEquals("News", state.title)
    }

    /** Автор отправляет пост через ядро; черновик очищается после успеха. */
    @Test
    fun authorSendsPost() = runTest {
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: набран текст и нажато «Отправить».
        viewModel.onDraftChange("Привет")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()

        // Тогда: ядро получило пост, а поле ввода очищено.
        assertEquals(listOf("send Привет parent=null"), actions.calls)
        assertEquals("new", viewModel.uiState.value.scrollToPostId)
        assertEquals("", viewModel.uiState.value.draft)
        assertNull(viewModel.uiState.value.error)
    }

    /** История, в том числе свои посты, и входящие не заменяют цель отправки и не повторяют её. */
    @Test
    fun scrollWaitsForSentPostAndIsConsumedOnce() = runTest {
        // Канал открывается со старой публикацией автора.
        val history = post(id = "old").copy(mine = true)
        actions.posts.value = listOf(history)
        // Автор начинает с чтения своей истории.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)
        assertNull(viewModel.uiState.value.scrollToPostId)

        viewModel.onDraftChange("Новый")
        viewModel.onSend()
        advanceUntilIdle()
        viewModel.onPostScrolled("old")
        advanceUntilIdle()
        assertEquals("new", viewModel.uiState.value.scrollToPostId)

        // Ответ пришёл раньше ленты, а в ней после своего уже есть чужой пост.
        actions.posts.value = listOf(history, post("new", num = 9).copy(mine = true), post("other", num = 10))
        advanceUntilIdle()
        assertEquals("new", viewModel.uiState.value.scrollToPostId)
        viewModel.onPostScrolled("new")
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.scrollToPostId)

        viewModel.onAppear()
        actions.posts.value += post("incoming", num = 11)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.scrollToPostId)
    }

    /** Обновление ленты до ответа само не вызывает переход. */
    @Test
    fun scrollFollowsSuccessfulSendEvenWhenPostIsAlreadyVisible() = runTest {
        actions.sendGate = CompletableDeferred()
        // Отправка началась до появления поста в ленте.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)
        viewModel.onDraftChange("Пост")
        viewModel.onSend()
        advanceUntilIdle()
        actions.posts.value = listOf(post("new", num = 9).copy(mine = true))
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.scrollToPostId)
        actions.sendGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals("new", viewModel.uiState.value.scrollToPostId)
    }

    /** Правка старого поста сохраняет позицию чтения. */
    @Test
    fun editingDoesNotRequestScroll() = runTest {
        actions.posts.value = listOf(post("old").copy(mine = true))
        // Автор правит свою предыдущую публикацию.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)
        viewModel.onEdit("old")
        viewModel.onDraftChange("Исправление")
        viewModel.onSend()
        advanceUntilIdle()
        assertEquals(listOf("edit old Исправление"), actions.calls)
        assertNull(viewModel.uiState.value.scrollToPostId)
    }

    /** Поздний ответ отправки не затирает новый черновик, набранный до его прихода. */
    @Test
    fun newDraftSurvivesSendResult() = runTest {
        // Ответ ядра задерживается до явного разрешения.
        actions.sendGate = CompletableDeferred()
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: отправлен старый текст, затем начат новый черновик.
        viewModel.onDraftChange("старый")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()
        viewModel.onDraftChange("новый")
        advanceUntilIdle()
        actions.sendGate?.complete(Unit)
        advanceUntilIdle()

        // Тогда: новый черновик на месте.
        assertEquals("новый", viewModel.uiState.value.draft)
    }

    /** Повторная та же реакция снимает её: эмодзи уходит в ядро как null. */
    @Test
    fun repeatedReactionRetracts() = runTest {
        actions.posts.value = listOf(post(id = "p1"))
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = false)

        // Когда: дважды нажата одна и та же реакция.
        viewModel.onReact("p1", "👍")
        advanceUntilIdle()
        viewModel.onReact("p1", "👍")
        advanceUntilIdle()

        // Тогда: первая ставит реакцию, вторая снимает её.
        assertEquals(listOf("react p1 👍", "react p1 null"), actions.calls)
        assertNull(viewModel.uiState.value.error)
    }

    /** Отказ «комментарии выключены» показывается своим текстом в ветке. */
    @Test
    fun commentsOffShowsOwnText() = runTest {
        actions.comments.value = listOf(post(id = "c1", parentId = "p1"))
        actions.sendFailure = GroupFailure.COMMENTS_OFF
        // ViewModel подписчика открытого канала с комментариями.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: комментарий отправлен.
        viewModel.openComments("p1")
        advanceUntilIdle()
        viewModel.onCommentsDraftChange("текст")
        advanceUntilIdle()
        viewModel.onSendComment()
        advanceUntilIdle()

        // Тогда: виден текст отказа комментариев в ветке, черновик не потерян.
        assertEquals(UiText.Res(R.string.channels_error_commentsOff), viewModel.uiState.value.commentsBranch?.error)
        assertNull(viewModel.uiState.value.error)
        assertEquals("текст", viewModel.uiState.value.commentsBranch?.draft)
    }

    /** Поздний отказ первой ветки не всплывает в уже открытой второй. */
    @Test
    fun branchErrorDoesNotLeakToAnotherBranch() = runTest {
        actions.comments.value = listOf(post(id = "c1", parentId = "p1"))
        actions.commentFlows["p2"] = MutableStateFlow(emptyList())
        actions.sendFailure = GroupFailure.COMMENTS_OFF
        actions.sendGate = CompletableDeferred()
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: комментарий отправлен в первую ветку, затем открыта вторая, а ответ пришёл позже.
        viewModel.openComments("p1")
        advanceUntilIdle()
        viewModel.onCommentsDraftChange("старый")
        advanceUntilIdle()
        viewModel.onSendComment()
        advanceUntilIdle()
        viewModel.openComments("p2")
        advanceUntilIdle()
        actions.sendGate?.complete(Unit)
        advanceUntilIdle()

        // Тогда: у второй ветки нет чужого отказа.
        assertEquals("p2", viewModel.uiState.value.commentsBranch?.postId)
        assertNull(viewModel.uiState.value.commentsBranch?.error)
        assertNull(viewModel.uiState.value.error)
    }

    /** Открытие ветки тянет комментарии из ядра и запускает синхронизацию канала. */
    @Test
    fun openCommentsLoadsAndSyncs() = runTest {
        actions.comments.value = listOf(post(id = "c1", parentId = "p1", num = 2))
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)
        actions.calls.clear()

        // Когда: открыта ветка поста.
        viewModel.openComments("p1")
        advanceUntilIdle()

        // Тогда: ветка с комментарием и синхронизация запрошены.
        val branch = viewModel.uiState.value.commentsBranch
        assertEquals("p1", branch?.postId)
        assertEquals(listOf("c1"), branch?.rows?.map { it.id })
        assertTrue("sync" in actions.calls)
    }

    /** Под удалённым постом чужие ответы видны, а новый ответ не отправляется (ERR-0363). */
    @Test
    fun deletedPostBranchIsReadOnly() = runTest {
        actions.posts.value = listOf(post(id = "p1").copy(deleted = true, text = null, commentCount = 1))
        actions.comments.value = listOf(post(id = "c1", parentId = "p1", num = 2))
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: открыта ветка удалённого поста и отправлен черновик.
        viewModel.openComments("p1")
        viewModel.onCommentsDraftChange("ответ")
        advanceUntilIdle()
        viewModel.onSendComment()
        advanceUntilIdle()

        // Тогда: сохранившийся ответ виден, запроса на отправку нет.
        val branch = viewModel.uiState.value.commentsBranch
        assertEquals(true, branch?.readOnly)
        assertEquals(listOf("c1"), branch?.rows?.map { it.id })
        assertFalse(actions.calls.any { it.startsWith("send") })
    }

    /** При смене ветки до ответа потока строки предыдущей ветки не показываются в новой. */
    @Test
    fun branchDoesNotShowPreviousComments() = runTest {
        actions.comments.value = listOf(post(id = "c1", parentId = "p1"))
        // Вторая ветка ещё не ответила: её поток молчит.
        actions.commentFlows["p2"] = MutableSharedFlow<List<ChannelPost>>()
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: открыта первая ветка, затем вторая.
        viewModel.openComments("p1")
        advanceUntilIdle()
        assertEquals(listOf("c1"), viewModel.uiState.value.commentsBranch?.rows?.map { it.id })
        viewModel.openComments("p2")
        advanceUntilIdle()

        // Тогда: во второй ветке строк первой нет.
        val branch = viewModel.uiState.value.commentsBranch
        assertEquals("p2", branch?.postId)
        assertTrue(branch?.rows?.isEmpty() == true)
    }

    /** Повторное нажатие «Отправить», пока запрос в работе, второй запрос не шлёт. */
    @Test
    fun repeatedSendWhileInFlightSendsOnce() = runTest {
        actions.sendGate = CompletableDeferred()
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: отправка ещё не завершилась, а кнопка нажата повторно.
        viewModel.onDraftChange("раз")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()
        actions.sendGate?.complete(Unit)
        advanceUntilIdle()

        // Тогда: в ядро ушла одна отправка, черновик очищен.
        assertEquals(1, actions.calls.count { it.startsWith("send ") })
        assertEquals("", viewModel.uiState.value.draft)
    }

    /** Повторная отправка комментария, пока запрос в работе, тоже не дублируется. */
    @Test
    fun repeatedCommentWhileInFlightSendsOnce() = runTest {
        actions.comments.value = listOf(post(id = "c1", parentId = "p1"))
        actions.sendGate = CompletableDeferred()
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: комментарий ещё отправляется, а кнопка нажата повторно.
        viewModel.openComments("p1")
        advanceUntilIdle()
        viewModel.onCommentsDraftChange("раз")
        advanceUntilIdle()
        viewModel.onSendComment()
        advanceUntilIdle()
        viewModel.onSendComment()
        advanceUntilIdle()
        actions.sendGate?.complete(Unit)
        advanceUntilIdle()

        // Тогда: в ядро ушла одна отправка комментария.
        assertEquals(1, actions.calls.count { it.startsWith("send ") })
        assertNull(viewModel.uiState.value.scrollToPostId)
    }

    /** Комментарий уходит с parentId; поздний ответ не затирает черновик открытой уже другой ветки. */
    @Test
    fun commentDraftSurvivesBranchSwitch() = runTest {
        actions.comments.value = listOf(post(id = "c1", parentId = "p1"))
        actions.sendGate = CompletableDeferred()
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: комментарий отправлен в первую ветку, затем открыта вторая и набран новый текст.
        viewModel.openComments("p1")
        advanceUntilIdle()
        viewModel.onCommentsDraftChange("старый")
        advanceUntilIdle()
        viewModel.onSendComment()
        advanceUntilIdle()
        viewModel.openComments("p2")
        viewModel.onCommentsDraftChange("новый")
        advanceUntilIdle()
        actions.sendGate?.complete(Unit)
        advanceUntilIdle()

        // Тогда: новая ветка сохранила свой черновик.
        assertEquals("p2", viewModel.uiState.value.commentsBranch?.postId)
        assertEquals("новый", viewModel.uiState.value.commentsBranch?.draft)
    }

    /** Пост без имени автора подписан названием канала, комментарий — «Автор» (C-0073). */
    @Test
    fun postWithoutAuthorNameUsesChannelTitle() = runTest {
        actions.posts.value = listOf(post(id = "p1", authorName = null))
        actions.comments.value = listOf(post(id = "c1", parentId = "p1", authorName = null))
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: смотрим ленту и открываем ветку комментариев.
        val postAuthor = viewModel.uiState.value.posts.single().author
        viewModel.openComments("p1")
        advanceUntilIdle()
        // Автор комментария без имени остаётся обезличенным.
        val commentAuthor = viewModel.uiState.value.commentsBranch?.rows?.single()?.author

        // Тогда: пост подписан названием канала, комментарий — как раньше.
        assertEquals(UiText.Raw("News"), postAuthor)
        assertEquals(UiText.Res(R.string.channels_author_unknown), commentAuthor)
    }

    /** Собственный комментарий всегда «Вы», а у самого поста остаётся имя автора (ERR-0137). */
    @Test
    fun ownCommentOverridesWrittenNameAndContactLabelForOwnerAndSubscriber() = runTest {
        actions.posts.value = listOf(post(id = "p1", authorName = "Аня").copy(mine = true))
        actions.comments.value = listOf(
            post(id = "c1", parentId = "p1", authorMemberId = "me").copy(mine = true),
        )
        for (role in listOf(GroupRole.OWNER, GroupRole.SUBSCRIBER)) {
            // Участник с меткой и именем в содержимом — приоритет всё равно у mine.
            val viewModel = collect(
                role = role,
                comments = true,
                members = listOf(member("me", "self")),
                labels = mapOf("self" to "Контакт"),
            )
            viewModel.openComments("p1")
            advanceUntilIdle()
            // Заголовок поста и подпись комментария различаются.
            val state = viewModel.uiState.value
            assertEquals(UiText.Raw("Аня"), state.posts.single().author)
            assertEquals(UiText.Res(R.string.groups_member_me), state.commentsBranch?.rows?.single()?.author)
        }
    }

    /** Комментарий без `n`: метка моего контакта по участнику, иначе «Подписчик» по роли (C-0074). */
    @Test
    fun commentWithoutNameUsesContactLabel() = runTest {
        actions.posts.value = listOf(post(id = "p1"))
        actions.comments.value = listOf(
            post(id = "c1", parentId = "p1", authorName = null, authorMemberId = "friend"),
            post(id = "c2", parentId = "p1", num = 2, authorName = null, authorMemberId = "stranger"),
        )
        // Подписчики: один — мой контакт, другой — нет.
        val members = listOf(member("friend", "contact-1"), member("stranger", null))
        // ViewModel владельца: «friend» у меня в контактах как «Кира».
        val viewModel = collect(
            role = GroupRole.OWNER,
            comments = true,
            members = members,
            labels = mapOf("contact-1" to "Кира"),
        )

        // Когда: открываем ветку комментариев.
        viewModel.openComments("p1")
        advanceUntilIdle()
        val authors = viewModel.uiState.value.commentsBranch?.rows?.map { it.author }

        // Тогда: мой контакт — по метке, чужой подписчик — «Подписчик».
        assertEquals(listOf(UiText.Raw("Кира"), UiText.Res(R.string.channels_subscriber_role)), authors)
    }

    /** Прочитанным помечается последний показанный пост; автор переключает комментарии через ядро. */
    @Test
    fun readAndCommentsToggleGoThroughKernel() = runTest {
        // ViewModel автора канала с выключенными комментариями.
        val viewModel = collect(role = GroupRole.ADMIN, comments = false)

        // Когда: лента показана и переключатель комментариев нажат.
        viewModel.onPostsShown(7)
        viewModel.toggleComments()
        advanceUntilIdle()

        // Тогда: ядро получило отметку прочитанного и включение комментариев.
        assertTrue("read 7" in actions.calls)
        assertTrue("comments true" in actions.calls)
    }

    /** Фото и текст уходят в ядро: сначала загрузка вложения, затем пост с id вложения. */
    @Test
    fun photoAndTextUploadsThenSends() = runTest {
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: выбрано фото, набран текст и нажато «Отправить».
        viewModel.onPickPhoto("content://photo")
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.pendingPhoto)
        viewModel.onDraftChange("Привет")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()

        // Тогда: фото подготовлено, вложение загружено, пост ушёл с его id, черновик и фото очищены.
        assertEquals(listOf("photo:content://photo:false"), preparer.calls)
        assertTrue(actions.calls.any { it.startsWith("upload prepared-1 image/jpeg") })
        assertTrue(actions.calls.contains("send Привет parent=null attachment=att-1"))
        assertEquals("", viewModel.uiState.value.draft)
        assertNull(viewModel.uiState.value.pendingPhoto)
        assertNull(viewModel.uiState.value.error)
    }

    /** Пост только из фото без текста тоже отправляется. */
    @Test
    fun photoOnlyPostSends() = runTest {
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: выбрано фото и сразу нажато «Отправить» с пустым полем.
        viewModel.onPickPhoto("content://photo")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()

        // Тогда: в ядро ушла загрузка и пост с вложением без текста.
        assertTrue(actions.calls.any { it.startsWith("upload ") })
        assertTrue(actions.calls.contains("send  parent=null attachment=att-1"))
        assertEquals("new", viewModel.uiState.value.scrollToPostId)
        assertNull(viewModel.uiState.value.pendingPhoto)
        assertNull(viewModel.uiState.value.error)
    }

    /** Ошибка загрузки фото: ошибка в состоянии, черновик и фото сохранены, send не вызван. */
    @Test
    fun uploadFailureShowsErrorAndKeepsDraft() = runTest {
        actions.uploadFailure = GroupFailure.OTHER
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: выбрано фото, набран текст и нажато «Отправить», а загрузка не удалась.
        viewModel.onPickPhoto("content://photo")
        advanceUntilIdle()
        viewModel.onDraftChange("Черновик")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()

        // Тогда: показан текст ошибки фото, черновик и фото на месте, пост не отправлен.
        assertEquals(UiText.Res(R.string.channels_photo_failed), viewModel.uiState.value.error)
        assertEquals("Черновик", viewModel.uiState.value.draft)
        assertNotNull(viewModel.uiState.value.pendingPhoto)
        assertTrue(actions.calls.none { it.startsWith("send ") })
        assertFalse(viewModel.uiState.value.posting)
    }

    /** Ошибка отправки после загрузки фото не теряет черновик и выбранное фото. */
    @Test
    fun sendFailureKeepsDraftAndPhoto() = runTest {
        actions.sendFailure = GroupFailure.OTHER
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: фото и текст отправлены, а сервер отказал в посте.
        viewModel.onPickPhoto("content://photo")
        advanceUntilIdle()
        viewModel.onDraftChange("Черновик")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()

        // Тогда: ошибка в состоянии, черновик и фото сохранены для повтора.
        assertNull(viewModel.uiState.value.scrollToPostId)
        assertNotNull(viewModel.uiState.value.error)
        assertEquals("Черновик", viewModel.uiState.value.draft)
        assertNotNull(viewModel.uiState.value.pendingPhoto)
        assertFalse(viewModel.uiState.value.posting)
    }

    /** Повторное нажатие «Отправить», пока идёт загрузка фото, не запускает вторую загрузку и отправку. */
    @Test
    fun repeatedSendWhileUploadingUploadsOnce() = runTest {
        actions.uploadGate = CompletableDeferred()
        // ViewModel автора канала.
        val viewModel = collect(role = GroupRole.OWNER, comments = true)

        // Когда: загрузка ещё идёт, а кнопка нажата повторно.
        viewModel.onPickPhoto("content://photo")
        advanceUntilIdle()
        viewModel.onDraftChange("раз")
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()
        viewModel.onSend()
        advanceUntilIdle()
        actions.uploadGate?.complete(Unit)
        advanceUntilIdle()

        // Тогда: загрузка и отправка ушли по одному разу.
        assertEquals(1, actions.calls.count { it.startsWith("upload ") })
        assertEquals(1, actions.calls.count { it.startsWith("send ") })
        assertEquals("", viewModel.uiState.value.draft)
    }

    /** Строка ленты с фото получает id вложения, а не-фото — имя файла. */
    @Test
    fun postAttachmentMarksPhoto() = runTest {
        actions.posts.value = listOf(
            post(id = "p1", attachment = ChannelAttachment("att-1", "image/jpeg", "photo.jpg", 10)),
            post(id = "p2", num = 2, attachment = ChannelAttachment("doc-1", "application/pdf", "doc.pdf", 20)),
        )
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Тогда: у фото есть id, у документа — только имя файла.
        val photo = viewModel.uiState.value.posts.first { it.id == "p1" }
        val document = viewModel.uiState.value.posts.first { it.id == "p2" }
        assertEquals("att-1", photo.photoId)
        assertEquals("photo.jpg", photo.attachmentName)
        assertNull(document.photoId)
        assertEquals("doc.pdf", document.attachmentName)
    }

    /** Файл вложения ленты запрашивается один раз даже при параллельных и повторных вызовах. */
    @Test
    fun mediaLoadedOnceForRepeatedCalls() = runTest {
        actions.mediaGate = CompletableDeferred()
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: загрузка запрошена дважды до ответа и ещё раз после ответа.
        viewModel.loadMedia("att-1")
        viewModel.loadMedia("att-1")
        advanceUntilIdle()
        actions.mediaGate?.complete(Unit)
        advanceUntilIdle()
        viewModel.loadMedia("att-1")
        advanceUntilIdle()

        // Тогда: ядро получило один запрос, а путь файла есть в состоянии.
        assertEquals(listOf("att-1"), actions.mediaCalls)
        assertEquals(File("/media/att-1").absolutePath, viewModel.uiState.value.media["att-1"])
    }

    /** Недоступное вложение кэшируется как `null` и повторно не запрашивается. */
    @Test
    fun unavailableMediaCachedOnce() = runTest {
        actions.mediaFiles["att-gone"] = null
        // ViewModel подписчика канала.
        val viewModel = collect(role = GroupRole.SUBSCRIBER, comments = true)

        // Когда: файл недоступного вложения запрошен дважды.
        viewModel.loadMedia("att-gone")
        advanceUntilIdle()
        viewModel.loadMedia("att-gone")
        advanceUntilIdle()

        // Тогда: запрос один, а в состоянии ключ есть со значением `null` (заглушка).
        assertEquals(listOf("att-gone"), actions.mediaCalls)
        assertTrue(viewModel.uiState.value.media.containsKey("att-gone"))
        assertNull(viewModel.uiState.value.media["att-gone"])
    }

    /** ViewModel с подпиской на состояние: поток живёт, пока идёт тест. */
    private fun TestScope.collect(
        role: GroupRole,
        comments: Boolean,
        members: List<GroupMember> = emptyList(),
        labels: Map<String, String> = emptyMap(),
    ): ChannelViewModel {
        // Группа канала с нужной ролью и переключателем комментариев.
        val group = Group(
            id = GROUP_ID,
            title = "News",
            photoVersion = null,
            myRole = role,
            myMemberId = "me",
            joinApproval = false,
            muted = false,
            memberCount = 2,
            createdAt = 0,
            kind = GroupKind.CHANNEL,
            comments = comments,
            subscriberCount = 5,
            channelEp = 1,
        )
        // Каталог групп на заглушке.
        val groups = PreviewGroups(GroupEntry(group, members))
        // ViewModel под проверкой.
        val viewModel = ChannelViewModel(GROUP_ID, actions, groups, preparer, files) { id -> labels[id] }
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        return viewModel
    }

    /** Значения тестов. */
    private companion object {
        /** id канала. */
        const val GROUP_ID = "a1b2"
    }

    /** Подписчик [memberId] канала; [contactId] — мой контакт или `null`. */
    private fun member(memberId: String, contactId: String?): GroupMember = GroupMember(
        memberId = memberId,
        role = GroupRole.SUBSCRIBER,
        contactId = contactId,
        me = false,
        avatarVersion = null,
        devices = emptyList(),
    )

    /** Пост или комментарий канала для фейка. */
    private fun post(
        id: String,
        parentId: String? = null,
        num: Long = 1,
        myReaction: String? = null,
        reactions: Map<String, Int> = emptyMap(),
        authorName: String? = "Аня",
        attachment: ChannelAttachment? = null,
        authorMemberId: String = "author",
    ): ChannelPost = ChannelPost(
        id = id,
        num = num,
        seq = num,
        authorMemberId = authorMemberId,
        parentId = parentId,
        ep = 1,
        createdAt = 1_700_000_000,
        editedAt = null,
        deleted = false,
        pinned = false,
        commentCount = 0,
        views = 0,
        reactions = reactions,
        myReaction = myReaction,
        text = "текст",
        attachment = attachment,
        sticker = null,
        linkPreview = null,
        authorName = authorName,
        replyTo = null,
        locked = false,
        mine = false,
    )

    /** Действия ядра канала в памяти: записывают вызовы и меняют посты для проверок. */
    private inner class FakeChannels : ChannelViewModel.ChannelActions {
        /** Лента постов. */
        val posts = MutableStateFlow<List<ChannelPost>>(emptyList())

        /** Комментарии открытой ветки. */
        val comments = MutableStateFlow<List<ChannelPost>>(emptyList())

        /** Потоки комментариев по id поста; по умолчанию [comments]. */
        val commentFlows: MutableMap<String, Flow<List<ChannelPost>>> = mutableMapOf()

        /** Ожидание ключа. */
        val waiting = MutableStateFlow(false)

        /** Вызовы по порядку. */
        val calls: MutableList<String> = mutableListOf()

        /** Заданный отказ отправки. */
        var sendFailure: GroupFailure? = null

        /** Заданный отказ загрузки вложения. */
        var uploadFailure: GroupFailure? = null

        /** Задержка ответа отправки и комментария; `null` — сразу. */
        var sendGate: CompletableDeferred<Unit>? = null

        /** Задержка ответа загрузки вложения; `null` — сразу. */
        var uploadGate: CompletableDeferred<Unit>? = null

        /** Файлы вложений ленты по id; нет ключа — `/media/<id>`. */
        val mediaFiles: MutableMap<String, File?> = mutableMapOf()

        /** Запросы файлов вложений по порядку. */
        val mediaCalls: MutableList<String> = mutableListOf()

        /** Задержка ответа файла вложения; `null` — сразу. */
        var mediaGate: CompletableDeferred<Unit>? = null

        /** Лента постов канала [groupId]. */
        override fun posts(groupId: String): Flow<List<ChannelPost>> = posts

        /** Комментарии поста [postId]. */
        override fun comments(groupId: String, postId: String): Flow<List<ChannelPost>> =
            commentFlows[postId] ?: if (postId == "нет") flowOf(emptyList()) else comments

        /** Ожидание ключа канала [groupId]. */
        override fun waitingKey(groupId: String): Flow<Boolean> = waiting

        /** Синхронизация ленты [groupId]. */
        override suspend fun sync(groupId: String): GroupResult<Unit> {
            calls += "sync"
            return GroupResult.Done(Unit)
        }

        /** Отправка поста или комментария. */
        override suspend fun send(
            groupId: String,
            text: String?,
            parentId: String?,
            attachmentId: String?,
        ): GroupResult<ChannelPost> {
            // Строка вызова для проверки: с вложением id добавляется в конец.
            val call = if (attachmentId == null) {
                "send ${text.orEmpty()} parent=$parentId"
            } else {
                "send ${text.orEmpty()} parent=$parentId attachment=$attachmentId"
            }
            calls += call
            sendGate?.await()
            sendFailure?.let { return GroupResult.Failed(it) }
            return GroupResult.Done(post(id = "new", parentId = parentId, num = 9))
        }

        /** Загрузка вложения поста. */
        override suspend fun uploadAttachment(
            groupId: String,
            file: File,
            mime: String,
            name: String?,
        ): GroupResult<String> {
            calls += "upload ${file.name} $mime ${name.orEmpty()}"
            uploadGate?.await()
            uploadFailure?.let { return GroupResult.Failed(it) }
            return GroupResult.Done("att-1")
        }

        /** Файл вложения поста. */
        override suspend fun media(attachmentId: String): File? {
            mediaCalls += attachmentId
            mediaGate?.await()
            return if (mediaFiles.containsKey(attachmentId)) mediaFiles[attachmentId] else File("/media/$attachmentId")
        }

        /** Правка поста [postId]. */
        override suspend fun edit(groupId: String, postId: String, text: String): GroupResult<ChannelPost> {
            calls += "edit $postId $text"
            return GroupResult.Done(post(id = postId))
        }

        /** Удаление поста [postId]. */
        override suspend fun delete(groupId: String, postId: String): GroupResult<ChannelPost> {
            calls += "delete $postId"
            return GroupResult.Done(post(id = postId))
        }

        /** Реакция на пост [postId]. */
        override suspend fun react(groupId: String, postId: String, emoji: String?): GroupResult<ChannelPost> {
            calls += "react $postId $emoji"
            posts.value = posts.value.map { item ->
                if (item.id != postId) item else item.copy(myReaction = emoji)
            }
            return GroupResult.Done(post(id = postId, myReaction = emoji))
        }

        /** Закреп поста [postId]. */
        override suspend fun pin(groupId: String, postId: String, pinned: Boolean): GroupResult<ChannelPost> {
            calls += "pin $postId $pinned"
            return GroupResult.Done(post(id = postId))
        }

        /** Отметка прочитанного до [num]. */
        override suspend fun markRead(groupId: String, num: Long) {
            calls += "read $num"
        }

        /** Переключатель комментариев канала [groupId]. */
        override suspend fun setComments(groupId: String, on: Boolean): GroupResult<Unit> {
            calls += "comments $on"
            return GroupResult.Done(Unit)
        }
    }
}
