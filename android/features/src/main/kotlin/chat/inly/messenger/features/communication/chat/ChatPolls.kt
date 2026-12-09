/*
 * ChatPolls.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: опросы групп (C-0070): открыть лист «Новый опрос» и отправить опрос, проголосовать и отозвать голос,
 * закрыть свой опрос после подтверждения, открыть список проголосовавших неанонимного опроса.
 * Зачем: голос и закрытие — тихие сервисные сообщения, итог считают клиенты (ADR-077), поэтому решения «что можно»
 * принимает строка ленты, а контроллер только зовёт сервис и следит за листами.
 * Связи: ChatContext, ChatUiState.Polls, MessagesService (PollSender); пользуется ChatViewModel; листы —
 * ChatPollSheet, ChatPollVotersSheet; аналог на iOS — ContactChatViewModel+Polls.
 */

package chat.inly.messenger.features.communication.chat

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.services.groups.GroupEntry
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Опросы групп.
 *
 * @property ctx основа контроллеров.
 * @property ui листы опросов: создание, список проголосовавших, подтверждение закрытия.
 */
@Suppress("TooManyFunctions") // по функции на намерение листа и меню, как у ChatComposer
public class ChatPolls internal constructor(
    private val ctx: ChatContext,
    private val ui: MutableStateFlow<ChatUiState.Polls>,
) {
    /** «Опрос» в меню скрепки: лист создания открывается только в группе (ADR-077 п.1). */
    public fun onPollCreate() {
        // Опросы живут только в группах.
        if (GroupChat.groupId(ctx.contactId) == null) return
        ui.update { it.copy(sheet = true) }
    }

    /** Лист создания закрыт без отправки. */
    public fun onPollDismiss() {
        ui.update { it.copy(sheet = false) }
    }

    /** «Создать опрос»: вопрос и варианты уходят в сервис; кривой опрос не отправляется, лист остаётся открытым. */
    public fun onPollSend(question: String, options: List<String>, multi: Boolean, anon: Boolean) {
        // Вопрос и варианты без лишних пробелов: пустые варианты не считаются.
        val text = question.trim()
        val clean = options.map(String::trim).filter(String::isNotEmpty)
        // Кривой опрос: кнопка листа и так неактивна, но и вызов мимо неё опрос не отправит.
        if (!ChatPoll.isValid(text, clean)) return
        ui.update { it.copy(sheet = false) }
        ctx.scope.launch {
            ctx.deps.messages.sendPoll(text, clean, multi, anon, ctx.contactId)?.let(ctx::failed)
        }
    }

    /** Голос в опросе сообщения [messageId]: [choices] — номера вариантов, пусто — отозвать. */
    public fun onPollVote(messageId: String, choices: List<Int>) {
        // Опрос и мой участник группы: без них голосовать некому.
        val pollId = pollIdOf(messageId) ?: return
        val me = myMemberId() ?: return
        ctx.scope.launch {
            ctx.deps.messages.vote(ctx.contactId, pollId, choices, me)?.let(ctx::failed)
        }
    }

    /** «Отменить голос»: пустой список вариантов — голос отозван (groups.md § «Опросы»). */
    public fun onPollRetract(messageId: String) {
        onPollVote(messageId, emptyList())
    }

    /** «Закрыть опрос»: сначала вопрос — закрытие необратимо, голоса больше не принимаются. */
    public fun onPollClose(messageId: String) {
        // Опрос из сообщения: закрывается именно он.
        val pollId = pollIdOf(messageId) ?: return
        ui.update { it.copy(closeConfirm = pollId) }
    }

    /** Вопрос закрытия закрыт без ответа. */
    public fun onPollCloseDismiss() {
        ui.update { it.copy(closeConfirm = null) }
    }

    /** Подтверждено: опрос закрывается сервисным `poll_close` от моего участника группы. */
    public fun onPollCloseConfirm() {
        // Опрос из вопроса: закрытие вопроса не должно его терять.
        val pollId = ui.value.closeConfirm ?: return
        val me = myMemberId() ?: return
        ui.update { it.copy(closeConfirm = null) }
        ctx.scope.launch {
            ctx.deps.messages.closePoll(ctx.contactId, pollId, me)?.let(ctx::failed)
        }
    }

    /** Касание числа голосов: открывается список проголосовавших; в анонимном опросе имён нет (ADR-077 п.4). */
    public fun onPollVoters(messageId: String) {
        // Опрос сообщения: у неанонимного есть имена по вариантам.
        val poll = ctx.message(messageId)?.poll ?: return
        if (poll.anon) return
        ui.update { it.copy(voters = votersOf(poll)) }
    }

    /** Список проголосовавших закрыт. */
    public fun onPollVotersDismiss() {
        ui.update { it.copy(voters = null) }
    }

    /** Набор действий опроса для пузыря, меню и листов: лямбды привязаны к этому контроллеру. */
    public fun intents(): Intents = Intents(
        vote = ::onPollVote,
        retract = { row -> onPollRetract(row.id) },
        close = { row -> onPollClose(row.id) },
        voters = { row -> onPollVoters(row.id) },
        create = ::onPollCreate,
        send = ::onPollSend,
        dismissSheet = ::onPollDismiss,
        dismissVoters = ::onPollVotersDismiss,
        confirmClose = ::onPollCloseConfirm,
        dismissClose = ::onPollCloseDismiss,
    )

    /** Опрос сообщения [messageId], если это опрос: его id — тот же, что id сообщения. */
    private fun pollIdOf(messageId: String): String? =
        ctx.message(messageId)?.let { message -> message.id.takeIf { message.poll != null } }

    /** Мой `member_id` в группе чата; `null` — это личный чат. */
    private fun myMemberId(): String? = groupEntry()?.group?.myMemberId

    /** Группа чата в каталоге; `null` — личный чат или меня в группе больше нет. */
    private fun groupEntry(): GroupEntry? {
        // id группы по ключу чата `g:<id>`.
        val groupId = GroupChat.groupId(ctx.contactId) ?: return null
        return ctx.deps.groups?.groups?.value?.firstOrNull { it.group.id == groupId }
    }

    /** Список проголосовавших: имена по `member_id` каждого варианта. */
    private fun votersOf(poll: ChatPoll): ChatUiState.PollVotersUi {
        // Группа чата: по участникам ищутся мои контакты.
        val entry = groupEntry()
        return ChatUiState.PollVotersUi(
            question = poll.question,
            options = poll.options.mapIndexed { index, text ->
                ChatUiState.PollVotersOption(
                    text = text,
                    names = poll.votersOf(index).map { memberId -> nameOfMember(entry, memberId) }.toImmutableList(),
                )
            }.toImmutableList(),
        )
    }

    /** Имя участника [memberId]: метка моего контакта или «Участник» — как у отправителя в ленте. */
    private fun nameOfMember(entry: GroupEntry?, memberId: String): UiText {
        // Моя строка контакта: участник группы может быть моим контактом (protocol/groups.md).
        val contactId = entry?.member(memberId)?.contactId ?: return UiText.Res(R.string.groups_member_unknown)
        return nameOf(ctx.deps.preferences.prefs.value.label(contactId))
    }

    /**
     * Действия опроса для экрана: пузырь, меню и листы получают один неизменяемый набор лямбд вместо десяти
     * параметров.
     *
     * @property vote голос за варианты [List] сообщения.
     * @property retract «Отменить голос» у сообщения.
     * @property close «Закрыть опрос»: открывает вопрос.
     * @property voters касание числа голосов: список проголосовавших.
     * @property create «Опрос» в меню скрепки.
     * @property send «Создать опрос»: вопрос, варианты, несколько ответов, анонимный.
     * @property dismissSheet лист создания закрыт.
     * @property dismissVoters список проголосовавших закрыт.
     * @property confirmClose закрытие опроса подтверждено.
     * @property dismissClose вопрос закрытия закрыт без ответа.
     */
    @Immutable
    public class Intents(
        public val vote: (String, List<Int>) -> Unit = { _, _ -> },
        public val retract: (ChatMessageRow) -> Unit = {},
        public val close: (ChatMessageRow) -> Unit = {},
        public val voters: (ChatMessageRow) -> Unit = {},
        public val create: () -> Unit = {},
        public val send: (String, List<String>, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
        public val dismissSheet: () -> Unit = {},
        public val dismissVoters: () -> Unit = {},
        public val confirmClose: () -> Unit = {},
        public val dismissClose: () -> Unit = {},
    )
}
