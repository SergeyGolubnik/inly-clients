/*
 * InlyViewModelFactory.kt
 * Inly Android · App · Корень композиции
 *
 * Что делает: создаёт ViewModel экранов, передавая им зависимости из контейнера через конструктор.
 * Зачем: ручное внедрение зависимостей (ADR-A03): ViewModel не знает про контейнер и получает только интерфейсы,
 * поэтому в тестах создаётся с фейками напрямую.
 * Связи: создаёт MainActivity; ViewModel запрашивает AppRoot через `viewModel(factory = …)`.
 */

package chat.inly.messenger.app.di

import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.InitializerViewModelFactoryBuilder
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import chat.inly.messenger.app.messages.ChatOpenViewModel
import chat.inly.messenger.app.root.RootLinks
import chat.inly.messenger.app.root.RootViewModel
import chat.inly.messenger.app.share.ShareRequestsViewModel
import chat.inly.messenger.features.backup.BackupSettingsViewModel
import chat.inly.messenger.features.communication.call.CallViewModel
import chat.inly.messenger.features.communication.callsetup.CallSetupViewModel
import chat.inly.messenger.features.communication.channels.ChannelViewModel
import chat.inly.messenger.features.communication.chat.ChatDependencies
import chat.inly.messenger.features.communication.chat.ChatEnvironment
import chat.inly.messenger.features.communication.chat.ChatViewModel
import chat.inly.messenger.features.communication.chats.ChatsViewModel
import chat.inly.messenger.features.communication.contact.BlockedViewModel
import chat.inly.messenger.features.communication.contact.ContactViewModel
import chat.inly.messenger.features.communication.groupcall.GroupCallViewModel
import chat.inly.messenger.features.communication.groups.GroupCreateViewModel
import chat.inly.messenger.features.communication.groups.GroupInfoViewModel
import chat.inly.messenger.features.communication.groups.GroupJoinViewModel
import chat.inly.messenger.features.communication.invite.InviteViewModel
import chat.inly.messenger.features.communication.link.IncomingLinkViewModel
import chat.inly.messenger.features.communication.profile.ProfileViewModel
import chat.inly.messenger.features.communication.settings.SettingsCommunicationViewModel
import chat.inly.messenger.features.communication.settings.privacy.ChatPrivacyViewModel
import chat.inly.messenger.features.communication.settings.storage.StorageViewModel
import chat.inly.messenger.features.communication.sos.SosViewModel
import chat.inly.messenger.features.lock.AppLockSettingsViewModel
import chat.inly.messenger.features.lock.AppLockViewModel
import chat.inly.messenger.features.onboarding.OnboardingViewModel
import chat.inly.messenger.features.pushconsent.PushConsentViewModel
import chat.inly.messenger.features.recovery.RecoveryRestoreViewModel
import chat.inly.messenger.features.recovery.RecoverySettingsViewModel
import chat.inly.messenger.features.settings.SettingsViewModel
import chat.inly.messenger.features.settings.devices.LinkedDevicesViewModel
import chat.inly.messenger.features.transfer.TransferReceiveViewModel
import chat.inly.messenger.features.transfer.TransferSendViewModel
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.channels.ChannelService
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupsService
import kotlinx.coroutines.flow.StateFlow

/** Фабрика ViewModel приложения. */
internal object InlyViewModelFactory {
    /** Доступ фабрики к каналам для маршрутизации экрана чата (C-0073). */
    public interface ChannelLookup {
        /** Каталог групп: по нему видно, что чат — канал. */
        public val channelGroups: StateFlow<List<GroupEntry>>?

        /** Сервис каналов есть в сборке. */
        public val channelsAvailable: Boolean
    }

    /** Фабрика, которая берёт зависимости из [container]. */
    fun from(container: AppContainer): ViewModelProvider.Factory {
        // Базовая фабрика со всеми ViewModel приложения.
        val delegate = viewModelFactory {
            initializer {
                RootViewModel(
                    onboarding = container.services.onboarding,
                    push = container.services.push,
                    links = RootLinks(container.services.pushTaps, container.services.incomingLinks),
                    ensureReturn = container.services.autoRestore::ensure,
                )
            }
            initializer { OnboardingViewModel(onboarding = container.services.onboarding) }
            initializer { PushConsentViewModel(push = container.services.push) }
            initializer { settingsViewModel(container) }
            // Блокировка кодом (C-0047): экран блокировки и раздел Настроек.
            initializer { AppLockViewModel(container.services.appLock) }
            initializer { AppLockSettingsViewModel(container.services.appLock, container.biometric::canUse) }
            // Резервная фраза (C-0050): раздел Настроек и восстановление учётной записи при первом входе.
            initializer { RecoverySettingsViewModel(container.services.recovery) }
            initializer {
                RecoveryRestoreViewModel(
                    container.services.recovery,
                    container.services.backup,
                    container.services.autoRestore,
                )
            }
            // Копия переписки (C-0065): раздел Настроек.
            initializer { BackupSettingsViewModel(container.services.backup) }
            // Перенос на новый телефон по QR (C-0065, ADR-070): новый телефон показывает QR, старый сканирует.
            initializer { TransferReceiveViewModel(container.services.transfer) }
            initializer { TransferSendViewModel(container.services.transfer, container.services.dataEraser) }
            communicationViewModels(container)
            groupViewModels(container)
            settingsCommunicationViewModels(container)
            callSetupViewModel(container)
            initializer { callViewModel(container) }
            initializer { groupCallViewModel(container) }
        }
        return ChannelAwareFactory(
            delegate = delegate,
            channelGroups = container.services.chat.groups?.groups,
            channelsAvailable = container.services.chat.channels != null,
        )
    }

    /** Имя аргумента маршрута «Контакт» (поле `id` у AppRoute.Contact). */
    private const val ARG_ID = "id"

    /** Имя аргумента маршрута «Набор звонка» (поле `contactId` у AppRoute.CallSetup). */
    private const val ARG_CONTACT_ID = "contactId"

    /** Имя аргумента маршрута «Ссылка» (поле `code` у AppRoute.IncomingLink). */
    private const val ARG_CODE = "code"

    /** id контакта или ключ группы `g:<id>` из аргументов маршрута в default extras. */
    public fun chatContactId(extras: CreationExtras): String =
        extras[DEFAULT_ARGS_KEY]?.getString(ARG_CONTACT_ID).orEmpty()

    /** ViewModel разделов Настроек «Звонки» и «Сообщения» (блок J): приватность, хранилище, настройки общения. */
    private fun InitializerViewModelFactoryBuilder.settingsCommunicationViewModels(container: AppContainer) {
        initializer { ChatPrivacyViewModel(container.services.messagePrivacy, container.services.chat.preferences) }
        initializer { StorageViewModel(container.services.chat) }
        initializer { SettingsCommunicationViewModel(container.services.communicationSettings) }
        initializer { LinkedDevicesViewModel(container.services.linkedDevices) }
        initializer {
            SosViewModel(
                sos = requireNotNull(container.services.chat.sos),
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
                source = container.services.chat.location?.source,
            )
        }
    }

    /** ViewModel «Общения» (блок D): чаты, приглашение, карточка контакта, «Заблокированные», ссылка, профиль. */
    private fun InitializerViewModelFactoryBuilder.communicationViewModels(container: AppContainer) {
        initializer {
            ChatsViewModel(
                callLauncher = container.services.callLauncher,
                personalCall = container.services.calls.state,
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
                avatars = container.services.avatars,
                chat = container.services.chat,
                groups = container.services.chat.groups,
                groupCalls = container.services.groupCalls,
            )
        }
        initializer {
            InviteViewModel(
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
                avatars = container.services.avatars,
                push = container.services.push,
            )
        }
        initializer {
            // Контакт из аргументов маршрута (запись навигации кладёт их в SavedStateHandle).
            val id = createSavedStateHandle().get<String>(ARG_ID).orEmpty()
            ContactViewModel(
                contactId = id,
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
                avatars = container.services.avatars,
            )
        }
        initializer { chatViewModel(container) }
        initializer { ShareRequestsViewModel(container.shareInbox) }
        initializer { ChatOpenViewModel(container.chatOpenInbox) }
        initializer { chat.inly.messenger.app.messages.CallOpenViewModel(container.callOpenInbox) }
        initializer { chat.inly.messenger.app.root.OngoingCallViewModel(container.services.calls, container.clock) }
        initializer {
            BlockedViewModel(
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
            )
        }
        initializer {
            // Код ссылки из аргументов маршрута.
            val code = createSavedStateHandle().get<String>(ARG_CODE).orEmpty()
            IncomingLinkViewModel(
                code = code,
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
                push = container.services.push,
                calls = container.services.calls,
                callLauncher = container.services.callLauncher,
            )
        }
        initializer {
            ProfileViewModel(
                preferences = container.services.communicationPrefs,
                avatars = container.services.avatars,
            )
        }
    }

    /** ViewModel групп (C-0051): создание, «Инфо о группе» и вступление по ссылке. */
    private fun InitializerViewModelFactoryBuilder.groupViewModels(container: AppContainer) {
        initializer {
            GroupCreateViewModel(
                groups = container.groupsService(),
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
                channels = container.services.chat.channels,
            )
        }
        initializer {
            // Канал из чата: ключ чата группы `g:<id>` превращается в id канала.
            val groupId = GroupChat.groupId(createSavedStateHandle().get<String>(ARG_CONTACT_ID)).orEmpty()
            ChannelViewModel.of(
                groupId = groupId,
                service = container.channelsService(),
                groups = container.groupsService(),
                preparer = container.services.chat.preparer,
                files = container.services.chat.messages.files,
                contactLabel = { id -> container.services.communicationPrefs.prefs.value.label(id) },
            )
        }
        initializer {
            // Группа из аргументов маршрута (запись навигации кладёт их в SavedStateHandle).
            val id = createSavedStateHandle().get<String>(ARG_ID).orEmpty()
            GroupInfoViewModel(
                groupId = id,
                groups = container.groupsService(),
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
            )
        }
        initializer {
            // Код ссылки группы из аргументов маршрута.
            val code = createSavedStateHandle().get<String>(ARG_CODE).orEmpty()
            GroupJoinViewModel(code = code, groups = container.groupsService())
        }
    }

    /** Группы приложения: в сборке без групп экран группы не открывается (C-0051). */
    private fun AppContainer.groupsService(): GroupsService =
        services.chat.groups ?: error("Groups are not available in this build")

    /** Каналы приложения: в сборке без каналов экран канала не открывается (C-0073). */
    private fun AppContainer.channelsService(): ChannelService =
        services.chat.channels ?: error("Channels are not available in this build")

    /**
     * Фабрика, отдающая кадру «Общения» каталог каналов для выбора экрана (C-0073).
     *
     * @param delegate базовая фабрика ViewModel приложения.
     * @property channelGroups каталог групп: по нему видно, что чат — канал.
     * @property channelsAvailable сервис каналов есть в сборке.
     */
    private class ChannelAwareFactory(
        delegate: ViewModelProvider.Factory,
        override val channelGroups: StateFlow<List<GroupEntry>>?,
        override val channelsAvailable: Boolean,
    ) : ViewModelProvider.Factory by delegate, ChannelLookup

    /** ViewModel чата (блок H): контакт — из аргументов маршрута; «звук занят» читается в момент нужды. */
    private fun CreationExtras.chatViewModel(container: AppContainer): ChatViewModel {
        // Сервисы приложения: чат и звонки.
        val services = container.services
        return ChatViewModel(
            contactId = createSavedStateHandle().get<String>(ARG_CONTACT_ID).orEmpty(),
            deps = ChatDependencies(
                communication = services.communication,
                preferences = services.communicationPrefs,
                avatars = services.avatars,
                chat = services.chat,
                groupCalls = services.groupCalls,
                stickers = services.stickers,
                mapTiles = services.mapTiles,
            ),
            env = ChatEnvironment(audioBusy = { services.calls.state.value.phase.isLive }),
        )
    }

    /** ViewModel экрана звонка: движок звонков, имена и фото контактов, часы таймера. */
    private fun callViewModel(container: AppContainer): CallViewModel = CallViewModel(
        calls = container.services.calls,
        communication = container.services.communication,
        preferences = container.services.communicationPrefs,
        avatars = container.services.avatars,
        clock = container.clock,
    )

    /** ViewModel группового звонка (C-0071): движок звонков группы, каталог групп и метки контактов. */
    private fun groupCallViewModel(container: AppContainer): GroupCallViewModel = GroupCallViewModel(
        calls = container.services.groupCalls,
        groups = container.services.chat.groups,
        preferences = container.services.communicationPrefs,
    )

    /** ViewModel Настроек: тема оформления, пуши и «Мои данные». */
    private fun settingsViewModel(container: AppContainer): SettingsViewModel = SettingsViewModel(
        appearance = container.services.appearance,
        push = container.services.push,
        eraser = container.services.dataEraser,
        chats = container.services.chat.preferences,
    )

    /** ViewModel набора звонка (блок F): контакт — из аргументов маршрута, без аргумента — звонок по ссылке. */
    private fun InitializerViewModelFactoryBuilder.callSetupViewModel(container: AppContainer) {
        initializer {
            // Контакт набора из аргументов маршрута; нет аргумента — звонок по ссылке.
            CallSetupViewModel(
                contactId = createSavedStateHandle().get<String>(ARG_CONTACT_ID),
                communication = container.services.communication,
                preferences = container.services.communicationPrefs,
                launcher = container.services.callLauncher,
                interfaceLanguage = container.services::interfaceLanguage,
            )
        }
    }
}
