/*
 * SettingsPreviewData.kt
 * Inly Android · Настройки · Превью
 *
 * Что делает: данные превью Настроек: состояния разделов, пуши без системы, сервера и Firebase, тема без хранилища,
 * удаление без сервера.
 * Зачем: превью не трогают хранилище и сеть (§11); состояния строит то же преобразование, что у ViewModel.
 * Связи: превью SettingsScreen; SettingsViewModel.uiStateOf.
 */

package chat.inly.messenger.features.settings.preview

import chat.inly.messenger.features.communication.preview.ChatPreviewServices
import chat.inly.messenger.features.settings.SettingsUiState
import chat.inly.messenger.features.settings.SettingsViewModel
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceDataEraser
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushService
import chat.inly.messenger.services.push.PushState
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.AppearanceSettings
import chat.inly.messenger.services.settings.ReadingSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Данные превью Настроек. */
internal object SettingsPreviewData {
    /** Настройки чатов только в памяти. */
    val chats = ChatPreviewServices.services.preferences

    /** Уведомления образца: система ещё не спрашивала, советы включены. */
    private val pushState = PushState(permission = PushPermission.NOT_DETERMINED)

    /** Экран: уведомления ещё не спрашивали, советы включены. */
    val notifications: SettingsUiState = SettingsViewModel.uiStateOf(pushState)

    /** Экран: уведомления выключены в настройках телефона. */
    val notificationsDenied: SettingsUiState = SettingsViewModel.uiStateOf(
        PushState(permission = PushPermission.DENIED, marketing = false),
    )

    /** Пуши без системы и сервера: состояние образца, действия ничего не делают. */
    val push: PushService = object : PushService {
        /** Состояние образца. */
        override val state: StateFlow<PushState> = MutableStateFlow(pushState)

        /** В превью ничего не делает. */
        override fun start() = Unit

        /** В превью ничего не делает. */
        override fun refresh() = Unit

        /** В превью ничего не делает. */
        override fun offerAfterOnboarding() = Unit

        /** В превью ничего не делает. */
        override fun offerIfDue(isBlocked: Boolean, onboardingSeen: Boolean) = Unit

        /** В превью ничего не делает. */
        override fun accept() = Unit

        /** В превью ничего не делает. */
        override fun decline() = Unit

        /** В превью ничего не делает. */
        override fun setTips(enabled: Boolean) = Unit

        /** В превью ничего не делает. */
        override fun requestPermission() = Unit

        /** В превью ничего не делает. */
        override fun permissionRequestHandled() = Unit

        /** В превью ничего не делает. */
        override fun permissionAnswered(granted: Boolean) = Unit
    }

    /** Удаление без сервера. */
    val eraser: DeviceDataEraser = object : DeviceDataEraser {
        override suspend fun erase(): BackendResult<Unit> = BackendResult.Success(Unit)

        override suspend fun eraseLocal() = Unit
    }

    /** Тема без хранилища: выбор живёт только в превью. */
    val appearance: AppearanceSettings = object : AppearanceSettings {
        override val appearance: MutableStateFlow<AppAppearance> = MutableStateFlow(AppAppearance.SYSTEM)

        override fun setAppearance(value: AppAppearance) {
            appearance.value = value
        }

        override val reading: MutableStateFlow<ReadingSettings> = MutableStateFlow(ReadingSettings())

        override fun setReading(value: ReadingSettings) {
            reading.value = value
        }
    }
}
