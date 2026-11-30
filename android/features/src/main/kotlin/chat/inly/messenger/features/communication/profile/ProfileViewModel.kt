/*
 * ProfileViewModel.kt
 * Inly Android · Общение · Профиль · ViewModel
 *
 * Что делает: ведёт раздел «Профиль» Настроек: имя, «Показывать моё имя», фото профиля (выбор уже готовых байтов
 * картинки, удаление). Фото кодирует и отправляет AvatarService.
 * Зачем: фото и имя видят контакты; фото уходит на сервер только после явного выбора пользователя (Data safety
 * «Фото», play-policy). При ошибке остаётся прежнее фото и показывается текст (`communication.settings.photoFailed`).
 * Связи: пользуется CommunicationPreferences и AvatarService; показывает ProfileSection. Аналог на iOS —
 * ProfilePhotoViewModel.swift и раздел «Профиль» Настроек.
 */

package chat.inly.messenger.features.communication.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.communication.AvatarInitials
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel раздела «Профиль».
 *
 * @property preferences имя и «Показывать моё имя» на телефоне.
 * @property avatars своё фото.
 */
public class ProfileViewModel(
    private val preferences: CommunicationPreferences,
    private val avatars: AvatarService,
) : ViewModel() {
    /** Текст ошибки последней операции с фото. */
    private val error = MutableStateFlow<UiText?>(null)

    /** Состояние раздела. */
    public val uiState: StateFlow<ProfileUiState> =
        combine(preferences.prefs, avatars.myPhoto, avatars.isBusy, error) { prefs, photo, busy, fail ->
            ProfileUiState(
                name = prefs.displayName,
                showName = prefs.showName,
                initials = AvatarInitials.of(prefs.displayName),
                photo = photo,
                isBusy = busy,
                error = fail,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ProfileUiState())

    /** Раздел появился: своё фото сверяется с сервером (после переустановки возвращается). */
    public fun onAppear() {
        viewModelScope.launch { avatars.refreshMine() }
    }

    /** Имя изменено. */
    public fun onNameChange(name: String) {
        preferences.setDisplayName(name)
    }

    /** «Показывать моё имя». */
    public fun onShowNameChange(show: Boolean) {
        preferences.setShowName(show)
    }

    /** Выбрана картинка: [source] — её байты; `null` — не удалось прочитать файл. */
    public fun onPhotoPicked(source: ByteArray?) {
        if (source == null) {
            error.value = UiText.Res(R.string.communication_settings_photoFailed)
            return
        }
        error.value = null
        viewModelScope.launch {
            if (!avatars.setMyPhoto(source)) error.value = UiText.Res(R.string.communication_settings_photoFailed)
        }
    }

    /** «Убрать фото». */
    public fun onPhotoRemove() {
        error.value = null
        viewModelScope.launch {
            if (!avatars.removeMyPhoto()) error.value = UiText.Res(R.string.communication_settings_photoFailed)
        }
    }

    /** Значения раздела. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
