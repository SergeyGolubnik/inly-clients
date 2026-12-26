/*
 * SettingsViewModel.kt
 * Inly Android · Настройки · ViewModel
 *
 * Что делает: выводит состояние Настроек из состояния пушей, выбранной темы и хода удаления данных; принимает
 * выключатель советов, «Включить уведомления», выбор темы и «Удалить мои данные» с вопросом.
 * Зачем: раздел «Уведомления» — отказ от советов в приложении в любой момент (Фаза 6, как на iOS). Системный
 * запрос разрешения на уведомления показывает корень приложения: сервис пушей просит о нём через своё состояние.
 * Раздел «Мои данные» — политика Play: удаление по запросу.
 * Связи: AppearanceSettings, PushService, DeviceDataEraser (:services). Аналог на iOS — SettingsViewModel
 * (+Notifications).
 */

package chat.inly.messenger.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.settings.model.SettingsDeleteState
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceDataEraser
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushService
import chat.inly.messenger.services.push.PushState
import chat.inly.messenger.services.settings.AppearanceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel экрана Настроек.
 *
 * @param appearance тема оформления: экран записывает выбор сразу, приложение перекрашивается без ожидания.
 * @property push пуши: советы и новости, разрешение на уведомления.
 * @property chats локальные настройки вкладки чатов.
 * @property eraser «Удалить мои данные».
 */
public class SettingsViewModel(
    appearance: AppearanceSettings,
    private val push: PushService,
    private val eraser: DeviceDataEraser,
    private val chats: ChatPreferences,
) : ViewModel() {
    /** Тема оформления (раздел «Оформление»): экран записывает выбор сразу, приложение перекрашивается без ожидания. */
    public val look: AppearanceSettings = appearance

    /** Ход удаления данных и открытый вопрос «Удалить?». */
    private val deletion = MutableStateFlow(SettingsDeleteState.Idle as SettingsDeleteState to false)

    /** Состояние экрана, пока на него кто-то подписан. */
    public val uiState: StateFlow<SettingsUiState> =
        combine(
            push.state,
            combine(look.appearance, look.reading, ::Pair),
            deletion,
            chats.prefs,
        ) { pushState, (theme, reading), (delete, confirms), prefs ->
            uiStateOf(pushState).copy(
                appearance = theme,
                reading = reading,
                simpleMode = prefs.simpleMode,
                chatsLoaded = prefs.isLoaded,
                deleteState = delete,
                confirmsDelete = confirms,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            uiStateOf(push.state.value).copy(appearance = look.appearance.value, reading = look.reading.value),
        )

    /** Выключение режима сохраняет выбранные карточки. */
    public fun onSimpleMode(enabled: Boolean) {
        chats.setSimpleMode(enabled)
    }

    /** Экран виден: разрешение на уведомления перечитывается. */
    public fun onAppear() {
        push.refresh()
    }

    /** «Удалить мои данные»: сначала вопрос. */
    public fun onDeleteData() {
        deletion.update { (state, _) -> state to true }
    }

    /** Ответ на вопрос «Удалить данные?»: [confirmed] — удалить на сервере и на телефоне. */
    public fun onDeleteAnswered(confirmed: Boolean) {
        deletion.update { (state, _) -> (if (confirmed) SettingsDeleteState.Deleting else state) to false }
        if (!confirmed) return
        viewModelScope.launch {
            // Итог удаления.
            val next = when (val result = eraser.erase()) {
                is BackendResult.Success -> SettingsDeleteState.Done
                is BackendResult.Failure -> SettingsDeleteState.Failed(result.error)
            }
            deletion.value = next to false
        }
    }

    /** Выключатель «Советы и новости»: ответ окончательный; включение без разрешения — системный запрос. */
    public fun onTipsChange(enabled: Boolean) {
        push.setTips(enabled)
    }

    /** «Включить уведомления»: системный запрос (его покажет корень приложения). */
    public fun onEnableNotifications() {
        push.requestPermission()
    }

    /** Постоянные значения и чистые преобразования экрана. */
    internal companion object {
        /** Сколько состояние живёт без подписчиков: поворот экрана не пересобирает его заново. */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Состояние экрана по пушам [push]. */
        fun uiStateOf(push: PushState = PushState()): SettingsUiState {
            // Уведомления выключены в настройках телефона.
            val denied = push.permission == PushPermission.DENIED
            return SettingsUiState(
                tipsEnabled = push.marketing,
                notificationsFooter = UiText.Res(
                    if (denied) {
                        R.string.settings_notifications_footerDenied
                    } else {
                        R.string.settings_notifications_footer
                    },
                ),
                showsEnableNotifications = push.permission == PushPermission.NOT_DETERMINED,
                showsNotificationSettings = denied,
            )
        }
    }
}
