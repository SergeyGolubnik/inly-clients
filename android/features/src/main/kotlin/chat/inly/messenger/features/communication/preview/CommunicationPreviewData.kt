/*
 * CommunicationPreviewData.kt
 * Inly Android · Общение · Превью
 *
 * Что делает: готовые состояния и ViewModel без сети для превью экранов «Общения»: чаты, приглашение, контакт,
 * «Заблокированные», входящая ссылка, профиль.
 * Зачем: превью не ходят в сеть и не трогают камеру, диск и систему (conventions §11, ERR-0012).
 * Связи: пользуются превью в :features/communication; сервисы — фейки из testFixtures :services не подключаются к
 * main, поэтому здесь свои лёгкие заглушки.
 */

package chat.inly.messenger.features.communication.preview

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.callsetup.CallSetupViewModel
import chat.inly.messenger.features.communication.chats.ChatsUiState
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.features.communication.chats.MessageSearchResult
import chat.inly.messenger.features.communication.contact.BlockedUiState
import chat.inly.messenger.features.communication.contact.BlockedViewModel
import chat.inly.messenger.features.communication.contact.ContactUiState
import chat.inly.messenger.features.communication.contact.ContactViewModel
import chat.inly.messenger.features.communication.groups.GroupCreateViewModel
import chat.inly.messenger.features.communication.groups.GroupInfoUiState
import chat.inly.messenger.features.communication.groups.GroupInfoViewModel
import chat.inly.messenger.features.communication.groups.GroupJoinViewModel
import chat.inly.messenger.features.communication.invite.InviteListUiState
import chat.inly.messenger.features.communication.invite.InviteUiState
import chat.inly.messenger.features.communication.invite.InviteViewModel
import chat.inly.messenger.features.communication.link.IncomingLinkStage
import chat.inly.messenger.features.communication.link.IncomingLinkUiState
import chat.inly.messenger.features.communication.link.IncomingLinkViewModel
import chat.inly.messenger.features.communication.model.BlockedRow
import chat.inly.messenger.features.communication.model.ChatRow
import chat.inly.messenger.features.communication.profile.ProfileViewModel
import chat.inly.messenger.models.communication.ActiveInvite
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.LinkKind
import chat.inly.messenger.models.communication.RedeemResult
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallPlacement
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupsService
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushService
import chat.inly.messenger.services.push.PushState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Данные и заглушки для превью «Общения». */
internal object CommunicationPreviewData {
    /** Список контактов превью: «Аня» с фото-кружком и без метки. */
    private val contacts = listOf(
        Contact(id = "c1", peerLastSeenAt = NOW, createdAt = NOW),
        Contact(id = "c2", peerLastSeenAt = NOW, createdAt = NOW - DAY),
        Contact(id = "c3", deleted = true, createdAt = NOW - 2 * DAY),
    )

    /** Имя образца: метка контакта «Anna». */
    private const val ANNA = "Anna"

    /** Имя образца: метка контакта «Mama». */
    private const val MAMA = "Mama"

    /** Имя «Anna» образца. */
    private val NAME_ANNA = UiText.Raw(ANNA)

    /** Метка «Mama» образца. */
    private val NAME_MAMA = UiText.Raw(MAMA)

    /** Время превью, секунды Unix. */
    private const val NOW = 1_790_172_800L

    /** Сутки, секунды. */
    private const val DAY = 86_400L

    /** Группа превью: «Family», я владелец. */
    private const val GROUP_ID = "5c1a7b2e"

    /** Номер устройства превью: ключи участника группы лежат на одном телефоне. */
    private const val DEVICE_NO = 1

    /** Вкладка «Чаты» с тремя контактами. */
    val chats: ChatsUiState = ChatsUiState(
        rows = persistentListOf(
            ChatRow("c1", NAME_ANNA, null, initials = "A"),
            ChatRow("c2", NAME_MAMA, null, initials = "M"),
            ChatRow("c3", UiText.Res(R.string.communication_contact_unnamed), null, initials = ""),
        ),
        isLoaded = true,
    )

    /** Вкладка «Чаты» с открытым поиском: найденное сообщение в блоке «Сообщения» (C-0045). */
    val chatsSearch: ChatsUiState = chats.copy(
        searchText = "bread",
        showsSearch = true,
        messageResults = persistentListOf(
            MessageSearchResult(
                id = "m1",
                contactId = "c1",
                title = NAME_ANNA,
                snippet = "Buy bread and milk",
                createdAt = NOW,
            ),
        ),
    )

    /** Экран приглашения: код создан, имя задано. */
    val invite: InviteUiState = InviteUiState(
        isLoaded = true,
        name = "Anna",
        inviteUrl = "https://inly.chat/c/7K2M9QXA",
        displayCode = "7K2M-9QXA",
        shareText = UiText.Res(R.string.invite_share_contactText, "https://inly.chat/c/7K2M9QXA"),
        initials = "A",
    )

    /** «Мои приглашения»: свой код без имени и второй код с именем «Work». */
    val inviteList: InviteListUiState = InviteListUiState(
        isLoaded = true,
        items = listOf(
            ActiveInvite(
                code = "7K2M9QXA",
                displayCode = "7K2M-9QXA",
                url = "https://inly.chat/c/7K2M9QXA",
                createdAt = NOW,
                expiresAt = NOW + DAY,
            ),
            ActiveInvite(
                code = "M4TQ8ZKD",
                displayCode = "M4TQ-8ZKD",
                url = "https://inly.chat/c/M4TQ8ZKD",
                createdAt = NOW - DAY,
                expiresAt = NOW + 2 * DAY,
                label = "Work",
            ),
        ),
    )

    /** Карточка контакта «Anna»: фото нет. */
    val contact: ContactUiState = ContactUiState(
        title = NAME_ANNA,
        initials = "A",
        status = null,
    )

    /** «Заблокированные»: контакт и гость по ссылке. */
    val blocked: BlockedUiState = BlockedUiState(
        rows = persistentListOf(
            BlockedRow("b1", NAME_MAMA, subtitle = null, initials = "M"),
            BlockedRow(
                blockId = "b2",
                title = UiText.Res(R.string.contact_blocked_guest),
                subtitle = UiText.Res(R.string.contact_blocked_guestDetail, "10/17/26"),
                initials = "",
            ),
        ),
        isLoaded = true,
    )

    /** Ссылка-звонок от Anna. */
    val linkCall: IncomingLinkUiState = IncomingLinkUiState(
        stage = IncomingLinkStage.CALL,
        title = UiText.Res(R.string.incoming_call_title, "Anna"),
    )

    /** Ссылка-приглашение от Anna. */
    val link: IncomingLinkUiState = IncomingLinkUiState(
        stage = IncomingLinkStage.CONTACT,
        title = UiText.Res(R.string.incoming_contact_title, "Anna"),
    )

    /** ViewModel вкладки «Чаты» на заглушках. */
    fun chatsViewModel(): ChatsViewModel = ChatsViewModel(
        service,
        preferences,
        avatars,
        ChatPreviewServices.services,
        callLauncher,
        MutableStateFlow(CallState()),
    )

    /** ViewModel карточки контакта на заглушках. */
    fun contactViewModel(): ContactViewModel = ContactViewModel("c1", service, preferences, avatars)

    /** ViewModel экрана набора на заглушках: звонок контакту Anna. */
    fun callSetupViewModel(): CallSetupViewModel = CallSetupViewModel(
        contactId = "c1",
        communication = service,
        preferences = preferences,
        launcher = callLauncher,
        interfaceLanguage = { "en" },
    )

    /** ViewModel «Заблокированных» на заглушках. */
    fun blockedViewModel(): BlockedViewModel = BlockedViewModel(service, preferences)

    /** «Инфо о группе»: группа «Family», я владелец, заявка и жалоба. */
    val groupInfo: GroupInfoUiState = GroupInfoUiState(
        title = "Family",
        memberCount = 3,
        isOwner = true,
        canManage = true,
        joinApproval = true,
        members = persistentListOf(
            GroupInfoUiState.Member(
                memberId = "m1",
                title = NAME_ANNA,
                subtitle = UiText.Res(R.string.groups_role_owner),
                initials = "A",
                isMe = true,
                canRemove = false,
                canMakeAdmin = false,
                canDismissAdmin = false,
                canTakeOwnership = false,
            ),
            GroupInfoUiState.Member(
                memberId = "m2",
                title = NAME_MAMA,
                subtitle = UiText.Res(R.string.groups_role_admin),
                initials = "M",
                isMe = false,
                canRemove = true,
                canMakeAdmin = false,
                canDismissAdmin = true,
                canTakeOwnership = true,
            ),
            GroupInfoUiState.Member(
                memberId = "m3",
                title = UiText.Res(R.string.groups_member_unknown),
                subtitle = null,
                initials = "",
                isMe = false,
                canRemove = true,
                canMakeAdmin = true,
                canDismissAdmin = false,
                canTakeOwnership = true,
            ),
        ),
        requests = persistentListOf(GroupInfoUiState.Request("r1", NAME_MAMA, "M")),
        reports = persistentListOf(
            GroupInfoUiState.Report(
                id = "p1",
                text = UiText.Res(R.string.groups_report_unreadable),
                reason = UiText.Res(R.string.groups_reason_spam),
            ),
        ),
    )

    /** ViewModel создания группы на заглушках. */
    fun groupCreateViewModel(): GroupCreateViewModel = GroupCreateViewModel(groups, service, preferences)

    /** ViewModel «Инфо о группе» на заглушках: группа «Family». */
    fun groupInfoViewModel(): GroupInfoViewModel = GroupInfoViewModel(GROUP_ID, groups, service, preferences)

    /** ViewModel вступления по ссылке на заглушках. */
    fun groupJoinViewModel(): GroupJoinViewModel = GroupJoinViewModel("7K2M9QXA", groups)

    /** ViewModel экрана ссылки на заглушках. */
    fun linkViewModel(): IncomingLinkViewModel =
        IncomingLinkViewModel("7K2M9QXA", service, preferences, push, CallPreviewData.calls, callLauncher)

    /** ViewModel раздела «Профиль» на заглушках. */
    fun profileViewModel(): ProfileViewModel = ProfileViewModel(preferences, avatars)

    /** ViewModel приглашения на заглушках. */
    fun inviteViewModel(): InviteViewModel = InviteViewModel(service, preferences, avatars, push)

    /** Начало звонков без сети. */
    val callLauncher: CallLauncher = object : CallLauncher {
        override suspend fun place(placement: CallPlacement) = Unit

        override suspend fun declineLinkCall(callId: String) = Unit
    }

    /** Контакты и приглашения без сети. */
    @Suppress("TooManyFunctions") // заглушка закрывает весь интерфейс
    val service: CommunicationService = object : CommunicationService {
        override val state: StateFlow<CommunicationState> =
            MutableStateFlow(CommunicationState(contacts = contacts, isLoaded = true))

        override suspend fun refresh() = Unit

        override suspend fun createInvite(): CommunicationResult<InviteTicket> =
            CommunicationResult.Done(InviteTicket("7K2M9QXA", "7K2M-9QXA", "https://inly.chat/c/7K2M9QXA"))

        override suspend fun invites(): CommunicationResult<List<ActiveInvite>> =
            CommunicationResult.Done(inviteList.items)

        override suspend fun revokeInvite(code: String): CommunicationResult<Unit> = CommunicationResult.Done(Unit)

        override suspend fun link(code: String): CommunicationResult<LinkInfo> =
            CommunicationResult.Done(LinkInfo(code, LinkKind.CONTACT, "open"))

        override suspend fun redeem(code: String, via: String): CommunicationResult<RedeemResult> =
            CommunicationResult.Done(RedeemResult(contacts.first(), fromLabel = "Anna"))

        override suspend fun setBlocked(contactId: String, blocked: Boolean): CommunicationResult<Unit> =
            CommunicationResult.Done(Unit)

        override suspend fun updateContact(contactId: String, muted: Boolean?): CommunicationResult<Unit> =
            CommunicationResult.Done(Unit)

        override suspend fun deleteContact(contactId: String): CommunicationResult<Unit> =
            CommunicationResult.Done(Unit)

        override suspend fun blocks(): CommunicationResult<List<BlockRecord>> = CommunicationResult.Done(emptyList())

        override suspend fun unblock(blockId: String): CommunicationResult<Unit> = CommunicationResult.Done(Unit)
    }

    /** Данные «Общения» на телефоне: имя «Anna», метки нет. */
    val preferences: CommunicationPreferences = object : CommunicationPreferences {
        override val prefs: StateFlow<CommunicationPrefs> =
            MutableStateFlow(CommunicationPrefs(isLoaded = true, displayName = "Anna"))

        override fun setDisplayName(name: String) = Unit

        override fun setShowName(show: Boolean) = Unit

        override fun setMyLanguage(code: String) = Unit

        override fun setLabel(contactId: String, label: String) = Unit

        override fun setPhoneNames(names: Map<String, String>) = Unit
    }

    /** Фото без сети: своего нет, у контактов нет. */
    val avatars: AvatarService = object : AvatarService {
        override val myPhoto: StateFlow<AvatarPhoto?> = MutableStateFlow(null)

        override val isBusy: StateFlow<Boolean> = MutableStateFlow(false)

        override suspend fun setMyPhoto(source: ByteArray): Boolean = true

        override suspend fun removeMyPhoto(): Boolean = true

        override suspend fun refreshMine() = Unit

        override suspend fun contactPhoto(contact: Contact): AvatarPhoto? = null

        override fun setPhonePhotos(photos: Map<String, AvatarPhoto>) = Unit

        override suspend fun clearLocal() = Unit
    }

    /** Группа превью: «Family», три участника, я владелец. */
    private val groupEntry: GroupEntry = GroupEntry(
        group = Group(
            id = GROUP_ID,
            title = "Family",
            photoVersion = null,
            myRole = GroupRole.OWNER,
            myMemberId = "m1",
            joinApproval = true,
            muted = false,
            memberCount = 3,
            createdAt = NOW,
        ),
        members = listOf(
            GroupMember(
                memberId = "m1",
                role = GroupRole.OWNER,
                contactId = "c1",
                me = true,
                avatarVersion = null,
                devices = listOf(DEVICE_NO),
            ),
            GroupMember(
                memberId = "m2",
                role = GroupRole.ADMIN,
                contactId = "c2",
                me = false,
                avatarVersion = null,
                devices = listOf(DEVICE_NO),
            ),
            GroupMember(
                memberId = "m3",
                role = GroupRole.MEMBER,
                contactId = null,
                me = false,
                avatarVersion = null,
                devices = listOf(DEVICE_NO),
            ),
        ),
    )

    /** Группы без сети для превью: группа «Family», действия отвечают успехом. */
    private val groups: GroupsService = PreviewGroups(groupEntry)

    /** Пуши без системы: уведомления разрешены. */
    val push: PushService = object : PushService {
        override val state: StateFlow<PushState> = MutableStateFlow(PushState(permission = PushPermission.GRANTED))

        override fun start() = Unit

        override fun refresh() = Unit

        override fun offerAfterOnboarding() = Unit

        override fun offerIfDue(isBlocked: Boolean, onboardingSeen: Boolean) = Unit

        override fun accept() = Unit

        override fun decline() = Unit

        override fun setTips(enabled: Boolean) = Unit

        override fun requestPermission() = Unit

        override fun permissionRequestHandled() = Unit

        override fun permissionAnswered(granted: Boolean) = Unit
    }
}
