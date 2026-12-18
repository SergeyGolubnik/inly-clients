/*
 * GroupInfoViewModel.kt
 * Inly Android · Общение · Группы · ViewModel «Инфо о группе»
 *
 * Что делает: ведёт «Инфо о группе»: название и участники, «Без звука», действия по ролям (переименование, добавление
 * участников, ссылка и её отзыв, вступление с одобрением, таймер исчезающих сообщений (C-0068), заявки, жалобы, роли,
 * выход и удаление группы), вопросы об опасных действиях и текст отказа.
 * Зачем: C-0051 Ф3 (ADR-071), таблица «Права» `protocol/groups.md` — владелец и админ управляют составом и
 * содержимым, участник только пишет и выходит; все правила — в одном месте, экран показывает готовое.
 * Связи: GroupsService (:services), CommunicationService и CommunicationPreferences (имена участников — на телефоне,
 * ADR-0034); показывает GroupInfoScreen; тексты — GroupDisplay. Аналог на iOS — GroupInfoViewModel.swift.
 */

package chat.inly.messenger.features.communication.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupJoinRequest
import chat.inly.messenger.services.groups.GroupReport
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel «Инфо о группе».
 *
 * @property groupId группа, чей экран открыт (из аргументов маршрута).
 * @property groups группы и их действия: состав, роли, ссылка, заявки, жалобы.
 * @property communication мои контакты: имена участников и кого можно добавить.
 * @property preferences метки контактов на телефоне.
 */
@Suppress("TooManyFunctions") // по действию на экран группы, как GroupsService
public class GroupInfoViewModel(
    public val groupId: String,
    private val groups: GroupsService,
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
) : ViewModel() {
    /**
     * Часть состояния, которой владеет экран: заявки, жалобы, ссылка, выбор контактов, вопросы и ошибка.
     *
     * @property requests заявки на вступление с сервера.
     * @property reports открытые жалобы с сервера.
     * @property inviteUrl ссылка, созданная на этом экране (её отдаём «Поделиться»).
     * @property inviteRevoked ссылку отозвали на этом экране — серверную из группы не показывать.
     * @property selected отмеченные контакты в окне «Добавить участников».
     * @property renaming открыто окно названия.
     * @property addingMembers открыто окно выбора контактов.
     * @property disappearSheet открыт лист выбора срока исчезающих сообщений (C-0068).
     * @property confirm открытый вопрос об опасном действии.
     * @property confirmMemberId участник, о котором вопрос.
     * @property isBusy идёт операция.
     * @property error текст отказа последней операции.
     * @property isFinished группа закрыта для меня: выйти, удалить или меня удалили.
     */
    private data class Local(
        val requests: List<GroupJoinRequest> = emptyList(),
        val reports: List<GroupReport> = emptyList(),
        val inviteUrl: String? = null,
        val inviteRevoked: Boolean = false,
        val selected: Set<String> = emptySet(),
        val renaming: Boolean = false,
        val addingMembers: Boolean = false,
        val disappearSheet: Boolean = false,
        val confirm: GroupInfoUiState.Confirm? = null,
        val confirmMemberId: String? = null,
        val isBusy: Boolean = false,
        val error: UiText? = null,
        val isFinished: Boolean = false,
    )

    /** События экрана: окна, вопросы, заявки, жалобы, ссылка и ошибка. */
    private val local = MutableStateFlow(Local())

    /** Только видимый экран слушает изменения заявок и жалоб. */
    private var moderation: Job? = null

    /** Состояние «Инфо о группе». */
    public val uiState: StateFlow<GroupInfoUiState> =
        combine(groups.groups, communication.state, preferences.prefs, local) { entries, state, labels, own ->
            stateOf(entryOf(entries), state.contacts, labels, own)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            stateOf(
                entryOf(groups.groups.value),
                communication.state.value.contacts,
                preferences.prefs.value,
                local.value,
            ),
        )

    /** Экран открылся: группа перечитывается, у админа — ещё заявки и жалобы. */
    public fun onAppear() {
        local.update { it.copy(error = null) }
        moderation?.cancel()
        moderation = viewModelScope.launch {
            groups.refresh(groupId)
            groups.groups.map { entryOf(it)?.group?.myRole?.canManage == true }
                .distinctUntilChanged()
                .collectLatest { canManage ->
                    if (canManage) {
                        observeModeration()
                    } else {
                        local.update { it.copy(requests = emptyList(), reports = emptyList()) }
                    }
                }
        }
    }

    /** Закрытие окна отменяет и незаконченные запросы модерации. */
    public fun onDisappear() {
        moderation?.cancel()
        moderation = null
    }

    /** «Без звука»: мои пуши по группе выключаются. */
    public fun onToggleMute(muted: Boolean) {
        run({ groups.setMuted(groupId, muted) })
    }

    /** «Переименовать»: открывается окно названия. */
    public fun onRename() {
        local.update { it.copy(renaming = true) }
    }

    /** Новое название сохранено; прежнее и пустое не отправляются. */
    public fun onRenameSaved(title: String) {
        // Название без пробелов по краям.
        val trimmed = title.trim()
        local.update { it.copy(renaming = false) }
        if (trimmed.isEmpty() || trimmed == uiState.value.title) return
        run({ groups.rename(groupId, trimmed) })
    }

    /** Окно названия закрыто без сохранения. */
    public fun onRenameDismissed() {
        local.update { it.copy(renaming = false) }
    }

    /** «Добавить участников»: открывается выбор моих контактов, которых в группе нет. */
    public fun onAddMembersOpen() {
        local.update { it.copy(addingMembers = true, selected = emptySet()) }
    }

    /** Контакт в окне «Добавить участников» отмечен или снят. */
    public fun onAddMemberToggle(id: String) {
        local.update { own -> own.copy(selected = if (id in own.selected) own.selected - id else own.selected + id) }
    }

    /** «Добавить»: отмеченные контакты вступают в группу сразу. */
    public fun onAddMembersConfirm() {
        // Отмеченные контакты на момент нажатия.
        val contactIds = local.value.selected.toList()
        if (contactIds.isEmpty()) return
        local.update { it.copy(addingMembers = false, selected = emptySet()) }
        run({ groups.addMembers(groupId, contactIds) })
    }

    /** Окно выбора контактов закрыто без добавления. */
    public fun onAddMembersDismiss() {
        local.update { it.copy(addingMembers = false, selected = emptySet()) }
    }

    /** «Ссылка на группу»: создаётся новая ссылка, прежняя гаснет. */
    public fun onInvite() {
        local.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            when (val result = groups.createInvite(groupId)) {
                is GroupResult.Done -> local.update {
                    it.copy(isBusy = false, inviteUrl = result.value, inviteRevoked = false)
                }
                is GroupResult.Failed -> local.update { it.copy(isBusy = false, error = result.failure.text()) }
            }
        }
    }

    /** «Отозвать ссылку»: приглашения по ней больше не работают. */
    public fun onRevokeInvite() {
        run({ groups.revokeInvite(groupId) }) { local.update { it.copy(inviteUrl = null, inviteRevoked = true) } }
    }

    /** «Вступление с одобрением» переключено. */
    public fun onToggleJoinApproval(approval: Boolean) {
        run({ groups.setJoinApproval(groupId, approval) })
    }

    /** «Исчезающие сообщения»: открывается лист выбора срока, если таймер мне доступен (C-0068). */
    public fun onDisappearOpen() {
        if (!uiState.value.canManage) return
        local.update { it.copy(disappearSheet = true) }
    }

    /** Лист выбора срока закрыт без изменений. */
    public fun onDisappearDismiss() {
        local.update { it.copy(disappearSheet = false) }
    }

    /** Срок [seconds] выбран: лист закрыт; тот же срок ничего не меняет, иначе он уходит на сервер. */
    public fun onDisappearPick(seconds: Int) {
        // Таймер и права на момент выбора.
        val state = uiState.value
        local.update { it.copy(disappearSheet = false) }
        if (!state.canManage || seconds == state.disappearS) return
        run({ groups.setDisappear(groupId, seconds) })
    }

    /** Заявка на вступление принята или отклонена; разобранная заявка уходит из списка. */
    public fun onDecide(requestId: String, approve: Boolean) {
        if (entryOf(groups.groups.value)?.group?.myRole?.canManage != true) return
        run({ groups.decide(groupId, requestId, approve) }) {
            local.update { own -> own.copy(requests = own.requests.filterNot { it.id == requestId }) }
        }
    }

    /** Жалоба разобрана: `delete` — удалить сообщение, `remove` — участника, `dismiss` — отклонить. */
    public fun onResolve(reportId: String, action: String) {
        if (entryOf(groups.groups.value)?.group?.myRole?.canManage != true) return
        run({ groups.resolve(groupId, reportId, action) }) {
            local.update { own -> own.copy(reports = own.reports.filterNot { it.id == reportId }) }
        }
    }

    /** «Сделать админом»: участник становится админом. */
    public fun onMakeAdmin(memberId: String) {
        run({ groups.setRole(groupId, memberId, GroupRole.ADMIN) })
    }

    /** «Снять админа»: админ снова участник. */
    public fun onDismissAdmin(memberId: String) {
        run({ groups.setRole(groupId, memberId, GroupRole.MEMBER) })
    }

    /** «Передать владение»: сначала вопрос. */
    public fun onTakeOwnership(memberId: String) {
        local.update { it.copy(confirm = GroupInfoUiState.Confirm.TRANSFER, confirmMemberId = memberId) }
    }

    /** «Удалить участника»: сначала вопрос. */
    public fun onRemoveMember(memberId: String) {
        local.update { it.copy(confirm = GroupInfoUiState.Confirm.REMOVE, confirmMemberId = memberId) }
    }

    /** «Выйти из группы»: сначала вопрос; владелец — только после передачи владения. */
    public fun onLeaveClick() {
        local.update { it.copy(confirm = GroupInfoUiState.Confirm.LEAVE) }
    }

    /** «Удалить группу»: сначала вопрос. */
    public fun onDeleteClick() {
        local.update { it.copy(confirm = GroupInfoUiState.Confirm.DELETE) }
    }

    /** Ответ на вопрос: «Да» выполняет выбранное действие. */
    public fun onConfirmAnswered(confirmed: Boolean) {
        // Вопрос, который был открыт.
        val question = local.value.confirm
        // Участник, о котором был вопрос.
        val memberId = local.value.confirmMemberId
        local.update { it.copy(confirm = null, confirmMemberId = null) }
        if (!confirmed || question == null) return
        when (question) {
            GroupInfoUiState.Confirm.LEAVE ->
                run({ groups.leave(groupId) }) { local.update { it.copy(isFinished = true) } }

            GroupInfoUiState.Confirm.DELETE ->
                run({ groups.delete(groupId) }) { local.update { it.copy(isFinished = true) } }

            GroupInfoUiState.Confirm.TRANSFER ->
                if (memberId != null) run({ groups.setRole(groupId, memberId, GroupRole.OWNER) })

            GroupInfoUiState.Confirm.REMOVE ->
                if (memberId != null) run({ groups.removeMember(groupId, memberId) })
        }
    }

    /** Расшифровка жалоб сама может перечитать группу. Повторно запрашиваем только заявки. */
    private suspend fun observeModeration() = coroutineScope {
        launch {
            // Читать жалобы один раз при открытии или получении прав.
            val reports = groups.reports(groupId) as? GroupResult.Done ?: return@launch
            currentCoroutineContext().ensureActive()
            local.update { it.copy(reports = reports.value) }
        }
        groups.refreshed.filter { it == null || it == groupId }
            .onStart { emit(groupId) }
            .collectLatest {
                // Только ответ для последнего изменения, пока лист виден и права действуют.
                val requests = groups.requests(groupId) as? GroupResult.Done ?: return@collectLatest
                currentCoroutineContext().ensureActive()
                local.update { it.copy(requests = requests.value) }
            }
    }

    /** Выполняет операцию [block] с признаком занятости; итог — [then], отказ — текстом. */
    private fun run(block: suspend () -> GroupResult<Unit>, then: () -> Unit = {}) {
        local.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            // Итог операции с группой на сервере.
            val result = block()
            if (result is GroupResult.Failed) local.update { it.copy(error = result.failure.text()) } else then()
            local.update { it.copy(isBusy = false) }
        }
    }

    /** Группа в каталоге по `id` маршрута; `null` — меня удалили или группу стёрли. */
    private fun entryOf(entries: List<GroupEntry>): GroupEntry? =
        entries.firstOrNull { it.group.id.equals(groupId, ignoreCase = true) }

    /** Состояние по группе [entry], контактам [contacts], меткам [labels] и своим данным [own]. */
    private fun stateOf(
        entry: GroupEntry?,
        contacts: List<Contact>,
        labels: CommunicationPrefs,
        own: Local,
    ): GroupInfoUiState {
        // Группы нет: меня удалили или её стёрли — экран закрывается, история остаётся на телефоне.
        if (entry == null) return GroupInfoUiState(isFound = false, isFinished = true)
        // Моя роль: состав и содержимое меняют владелец и админ.
        val myRole = entry.group.myRole
        // Участники группами-строками: имя, роль и допустимые надо мной действия.
        val members = entry.members.map { member -> memberOf(member, myRole, labels) }
        // Контакты, которые уже в группе: их в выборе «Добавить участников» нет.
        val inGroup = entry.members.mapNotNull { it.contactId }.toSet()
        // Мои контакты, которых в группе ещё нет.
        val choices = contacts.filterNot { it.blocked || it.deleted || it.id in inGroup }.map { contact ->
            // Метка контакта на телефоне.
            val label = labels.label(contact.id)
            GroupInfoUiState.Choice(contact.id, nameOf(label), initialsOf(label), contact.id in own.selected)
        }
        return GroupInfoUiState(
            title = entry.group.title,
            memberCount = entry.group.memberCount,
            isChannel = entry.group.isChannel,
            subscriberCount = entry.group.subscriberCount,
            isMuted = entry.group.muted,
            isOwner = myRole == GroupRole.OWNER,
            canManage = myRole.canManage,
            joinApproval = entry.group.joinApproval,
            disappearS = entry.group.disappearS,
            disappearSheet = own.disappearSheet,
            members = members.toImmutableList(),
            requests = own.requests.takeIf { myRole.canManage }.orEmpty()
                .map { request -> requestOf(request, labels) }.toImmutableList(),
            reports = own.reports.takeIf { myRole.canManage }.orEmpty().map(::reportOf).toImmutableList(),
            // Активная ссылка: созданная здесь или с сервера (видна и после повторного входа, C-0051).
            inviteUrl = if (own.inviteRevoked) null else own.inviteUrl ?: entry.group.inviteUrl,
            shareUrl = own.inviteUrl,
            choices = choices.toImmutableList(),
            renaming = own.renaming,
            addingMembers = own.addingMembers,
            confirm = own.confirm,
            isBusy = own.isBusy,
            error = own.error,
            isFinished = own.isFinished,
        )
    }

    /** Строка участника [member] по моей роли [myRole] и меткам [labels]. */
    private fun memberOf(
        member: GroupMember,
        myRole: GroupRole,
        labels: CommunicationPrefs,
    ): GroupInfoUiState.Member {
        // Метка участника, если он мой контакт.
        val label = member.contactId?.let { labels.label(it) }
        return GroupInfoUiState.Member(
            memberId = member.memberId,
            title = memberTitle(member, label),
            subtitle = if (member.role == GroupRole.SUBSCRIBER) {
                UiText.Res(R.string.channels_subscriber_role)
            } else {
                member.role.caption()
            },
            initials = initialsOf(label),
            isMe = member.me,
            canRemove = canRemove(member, myRole),
            canMakeAdmin = myRole == GroupRole.OWNER && !member.me && member.role == GroupRole.MEMBER,
            canDismissAdmin = myRole == GroupRole.OWNER && !member.me && member.role == GroupRole.ADMIN,
            canTakeOwnership = myRole == GroupRole.OWNER && !member.me,
        )
    }

    /** Имя участника [member]: «Вы» для себя, метка контакта или «Участник». */
    private fun memberTitle(member: GroupMember, label: String?): UiText = when {
        member.me -> UiText.Res(R.string.groups_member_me)
        label.isNullOrBlank() -> UiText.Res(R.string.groups_member_unknown)
        else -> nameOf(label)
    }

    /** Могу ли я удалить участника [member]: владелец — любого, админ — только участника. */
    private fun canRemove(member: GroupMember, myRole: GroupRole): Boolean {
        if (member.me) return false
        return when (myRole) {
            GroupRole.OWNER -> true
            GroupRole.ADMIN -> member.role == GroupRole.MEMBER || member.role == GroupRole.SUBSCRIBER
            GroupRole.MEMBER, GroupRole.SUBSCRIBER -> false
        }
    }

    /** Строка заявки [request]: имя контакта или «Новый участник». */
    private fun requestOf(request: GroupJoinRequest, labels: CommunicationPrefs): GroupInfoUiState.Request {
        // Метка контакта, подавшего заявку.
        val label = request.contactId?.let { labels.label(it) }
        return GroupInfoUiState.Request(
            id = request.id,
            title = if (label.isNullOrBlank()) UiText.Res(R.string.groups_request_unknown) else nameOf(label),
            initials = initialsOf(label),
        )
    }

    /** Строка жалобы [report]: копия текста или «Не удалось расшифровать» и причина. */
    private fun reportOf(report: GroupReport): GroupInfoUiState.Report = GroupInfoUiState.Report(
        id = report.id,
        text = report.text?.let { UiText.Raw(it) } ?: UiText.Res(R.string.groups_report_unreadable),
        reason = reportReason(report.reason),
    )

    /** Значения экрана. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
