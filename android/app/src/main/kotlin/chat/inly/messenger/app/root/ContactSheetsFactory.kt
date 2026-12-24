/*
 * ContactSheetsFactory.kt
 * Inly Android · App · Корень
 *
 * Что делает: создаёт экраны «Общения» поверх вкладок с их ViewModel из фабрики приложения.
 * Зачем: AppRoot остаётся короче предела длины функции (detekt), а привязка экранов блока D лежит в одном месте.
 * Связи: пользуется AppRoot; ContactSheets — navigation; экраны — features/communication.
 */

package chat.inly.messenger.app.root

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.call.GroupCallIntents
import chat.inly.messenger.app.contacts.rememberPhoneContactActions
import chat.inly.messenger.app.di.InlyViewModelFactory
import chat.inly.messenger.app.navigation.ContactSheets
import chat.inly.messenger.app.share.ShareRequestsViewModel
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.features.communication.callsetup.CallSetupScreen
import chat.inly.messenger.features.communication.callsetup.CallSetupViewModel
import chat.inly.messenger.features.communication.channels.ChannelScreen
import chat.inly.messenger.features.communication.channels.ChannelUnavailableScreen
import chat.inly.messenger.features.communication.channels.ChannelViewModel
import chat.inly.messenger.features.communication.chat.ChatScreen
import chat.inly.messenger.features.communication.chat.ChatShare
import chat.inly.messenger.features.communication.chat.ChatViewModel
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.features.communication.contact.BlockedScreen
import chat.inly.messenger.features.communication.contact.BlockedViewModel
import chat.inly.messenger.features.communication.contact.ContactScreen
import chat.inly.messenger.features.communication.contact.ContactViewModel
import chat.inly.messenger.features.communication.groups.GroupCreateScreen
import chat.inly.messenger.features.communication.groups.GroupCreateViewModel
import chat.inly.messenger.features.communication.groups.GroupInfoScreen
import chat.inly.messenger.features.communication.groups.GroupInfoViewModel
import chat.inly.messenger.features.communication.groups.GroupJoinScreen
import chat.inly.messenger.features.communication.groups.GroupJoinViewModel
import chat.inly.messenger.features.communication.invite.InviteScreen
import chat.inly.messenger.features.communication.invite.InviteViewModel
import chat.inly.messenger.features.communication.link.IncomingLinkScreen
import chat.inly.messenger.features.communication.link.IncomingLinkViewModel
import chat.inly.messenger.features.communication.settings.privacy.ChatPrivacyScreen
import chat.inly.messenger.features.communication.settings.privacy.ChatPrivacyViewModel
import chat.inly.messenger.features.communication.settings.storage.StorageScreen
import chat.inly.messenger.features.communication.settings.storage.StorageViewModel
import chat.inly.messenger.features.communication.share.ShareScreen
import chat.inly.messenger.features.communication.sos.SosScreen
import chat.inly.messenger.features.communication.sos.SosViewModel
import chat.inly.messenger.features.settings.devices.LinkedDevicesScreen
import chat.inly.messenger.features.settings.devices.LinkedDevicesViewModel
import chat.inly.messenger.features.transfer.TransferSendScreen
import chat.inly.messenger.features.transfer.TransferSendViewModel
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.groups.GroupEntry
import kotlinx.coroutines.flow.MutableStateFlow

/** Экраны «Общения» поверх вкладок: каждый показ получает свою ViewModel записи навигации. */
internal fun contactSheets(factory: ViewModelProvider.Factory): ContactSheets = ContactSheets(
    invite = { onClose ->
        InviteScreen(viewModel = viewModel<InviteViewModel>(factory = factory), onClose = onClose)
    },
    contact = { onClose, onCall ->
        // ViewModel карточки контакта.
        val contactViewModel = viewModel<ContactViewModel>(factory = factory)
        // Имя для записи в Контакты телефона (C-0018) — как в шапке карточки.
        val name = contactViewModel.uiState.collectAsStateWithLifecycle().value.title.resolve()
        ContactScreen(
            viewModel = contactViewModel,
            onClose = onClose,
            onCall = onCall,
            phoneContact = rememberPhoneContactActions(contactViewModel.contactId, name),
        )
    },
    chat = { onBack, onOpenContact, onCall, shared, scrollToMessageId ->
        ChatSheet(factory, onBack, onOpenContact, onCall, shared, scrollToMessageId)
    },
    share = { onClose, onChoose ->
        // Присланное содержимое: уходит выбранному контакту или пропадает при закрытии.
        val requests = viewModel<ShareRequestsViewModel>(factory = factory)
        ShareScreen(
            viewModel = viewModel<ChatsViewModel>(factory = factory),
            onChoose = { id -> onChoose(id, requests.take()) },
            onClose = {
                requests.onCancel()
                onClose()
            },
        )
    },
    callSetup = { onClose ->
        CallSetupScreen(viewModel = viewModel<CallSetupViewModel>(factory = factory), onClose = onClose)
    },
    blocked = { onBack ->
        BlockedScreen(viewModel = viewModel<BlockedViewModel>(factory = factory), onBack = onBack)
    },
    privacy = { onBack ->
        ChatPrivacyScreen(viewModel = viewModel<ChatPrivacyViewModel>(factory = factory), onBack = onBack)
    },
    storage = { onBack ->
        StorageScreen(viewModel = viewModel<StorageViewModel>(factory = factory), onBack = onBack)
    },
    linkedDevices = { onBack ->
        LinkedDevicesScreen(viewModel = viewModel<LinkedDevicesViewModel>(factory = factory), onBack = onBack)
    },
    sos = { onClose ->
        SosScreen(viewModel = viewModel<SosViewModel>(factory = factory), onClose = onClose)
    },
    transfer = { onBack ->
        TransferSendScreen(viewModel = viewModel<TransferSendViewModel>(factory = factory), onBack = onBack)
    },
    incomingLink = { onClose ->
        IncomingLinkScreen(viewModel = viewModel<IncomingLinkViewModel>(factory = factory), onClose = onClose)
    },
).withGroupSheets(factory)

/**
 * Чат с контактом (и чат группы): звонок 1:1 открывается навигацией пришёдшим колбэком, звонок в группе —
 * отдельным окном GroupCallActivity (C-0071).
 */
@Composable
private fun ChatSheet(
    factory: ViewModelProvider.Factory,
    onBack: () -> Unit,
    onOpenContact: (String) -> Unit,
    onCall: (String) -> Unit,
    shared: ChatShare,
    scrollToMessageId: String?,
) {
    // id контакта или ключ группы `g:<id>` из аргументов текущей записи навигации: без создания ChatViewModel.
    val owner = LocalViewModelStoreOwner.current
    val contactId = remember(owner) {
        (owner as? HasDefaultViewModelProviderFactory)
            ?.defaultViewModelCreationExtras
            ?.let { InlyViewModelFactory.chatContactId(it) }
            .orEmpty()
    }
    // id канала, если чат открыт по ключу группы; `null` — личный чат.
    val groupId = GroupChat.groupId(contactId)
    // Доступ фабрики к каталогу групп и сервису каналов.
    val lookup = factory as? InlyViewModelFactory.ChannelLookup
    // Каталог групп: по нему видно, что открытый чат — канал (C-0073).
    val groupsFlow = remember(lookup) {
        lookup?.channelGroups ?: MutableStateFlow<List<GroupEntry>>(emptyList())
    }
    val groups by groupsFlow.collectAsStateWithLifecycle()
    // Чат — канал: даже без сервиса каналов в обычный чат он не перенаправляется.
    val isChannel = groupId != null &&
        groups.any { it.group.id.equals(groupId, ignoreCase = true) && it.group.isChannel }
    if (isChannel) {
        if (lookup?.channelsAvailable == true) {
            ChannelScreen(
                viewModel = viewModel<ChannelViewModel>(factory = factory),
                onBack = onBack,
                onOpenInfo = { onOpenContact(contactId) },
            )
        } else {
            ChannelUnavailableScreen(onBack = onBack)
        }
        return
    }
    // Обычный чат: ViewModel создаётся только для него.
    val chatViewModel = viewModel<ChatViewModel>(factory = factory)
    // Окно группового звонка открывается там же, где набор звонка 1:1: отдельной activity поверх экрана.
    val context = LocalContext.current
    if (groupId == null) SilenceSos(contactId)
    ChatScreen(
        viewModel = chatViewModel,
        onBack = onBack,
        onOpenContact = onOpenContact,
        onCall = onCall,
        shared = shared,
        scrollToMessageId = scrollToMessageId,
        onGroupCall = { groupId, video -> context.startActivity(GroupCallIntents.start(context, groupId, video)) },
        onJoinGroupCall = { callId -> context.startActivity(GroupCallIntents.join(context, callId)) },
    )
}

/** Чат [contactId] виден и не закрыт кодом: сигнал его SOS замолкает (ERR-0390). */
@Composable
private fun SilenceSos(contactId: String) {
    val container = (LocalContext.current.applicationContext as InlyApplication).container
    val locked by container.services.appLock.locked.collectAsStateWithLifecycle()
    if (locked) return
    LifecycleResumeEffect(contactId) {
        container.messagePush.onChatVisible(contactId)
        onPauseOrDispose { container.messagePush.onChatVisible(null) }
    }
}

/** Экраны групп (C-0051) поверх остальных: создание, «Инфо о группе», вступление по ссылке. */
private fun ContactSheets.withGroupSheets(factory: ViewModelProvider.Factory): ContactSheets = copy(
    groupCreate = { onClose, onOpenChat ->
        GroupCreateScreen(
            viewModel = viewModel<GroupCreateViewModel>(factory = factory),
            onClose = onClose,
            onOpenChat = onOpenChat,
        )
    },
    groupInfo = { onBack ->
        GroupInfoScreen(viewModel = viewModel<GroupInfoViewModel>(factory = factory), onBack = onBack)
    },
    groupJoin = { onClose, onOpenChat ->
        GroupJoinScreen(
            viewModel = viewModel<GroupJoinViewModel>(factory = factory),
            onClose = onClose,
            onOpenChat = onOpenChat,
        )
    },
)
