/*
 * ChatPrivacyViewModel.kt
 * Inly Android · Настройки · Конфиденциальность в чатах · ViewModel
 *
 * Что делает: читает приватность сообщений с сервера при открытии экрана и меняет «Прочитано» и «Был в сети»: значение
 * на экране меняется сразу, при отказе сервера возвращается прежнее и показывается сообщение; показывает и меняет
 * локальную настройку «Превью ссылок» (C-0053).
 * Зачем: выключение взаимное (API.md, вопрос 26), поэтому источник правды — сервер; без ответа переключатели
 * недоступны. «Превью ссылок» хранится только на телефоне: на сервер оно не уходит.
 * Связи: MessagePrivacyService, ChatPreferences; рисует ChatPrivacyScreen. Аналог на iOS — ChatPrivacyViewModel.swift.
 */

package chat.inly.messenger.features.communication.settings.privacy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.MessagePrivacy
import chat.inly.messenger.services.messages.MessagePrivacyService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel экрана «Конфиденциальность в чатах».
 *
 * @property privacy приватность сообщений на сервере.
 * @property chatPrefs локальные данные чатов: «Превью ссылок» включено или выключено.
 */
public class ChatPrivacyViewModel(
    private val privacy: MessagePrivacyService,
    private val chatPrefs: ChatPreferences,
) : ViewModel() {
    /** Состояние экрана. */
    private val state = MutableStateFlow(ChatPrivacyUiState())

    /** Состояние экрана только для чтения. */
    public val uiState: StateFlow<ChatPrivacyUiState> = state.asStateFlow()

    init {
        // «Превью ссылок» — локальная настройка: на экране всегда её текущее значение.
        viewModelScope.launch {
            chatPrefs.prefs.collect { prefs -> state.update { it.copy(linkPreviews = prefs.linkPreviews) } }
        }
    }

    /** Экран открыт: значения читаются с сервера. */
    public fun onAppear() {
        viewModelScope.launch { apply(privacy.load()) }
    }

    /** Переключатель «Прочитано». */
    public fun onReadReceipts(on: Boolean) {
        change(on) { it.copy(readReceipts = on) }
    }

    /** Переключатель «Был в сети». */
    public fun onLastSeen(on: Boolean) {
        change(on) { it.copy(lastSeen = on) }
    }

    /** Переключатель «Превью ссылок»: локальная настройка, на сервер не уходит (C-0053). */
    public fun onLinkPreviews(on: Boolean) {
        chatPrefs.setLinkPreviews(on)
    }

    /** Показывает [next] сразу и отправляет изменение; при отказе возвращает прежнее. */
    private fun change(on: Boolean, next: (ChatPrivacyUiState) -> ChatPrivacyUiState) {
        // Состояние до изменения: к нему возвращаются при отказе.
        val previous = state.value
        if (!previous.isReady) return
        state.value = next(previous)
        viewModelScope.launch {
            // Что менялось: поле определяется сравнением, второе остаётся нетронутым.
            val readReceipts = on.takeIf { state.value.readReceipts != previous.readReceipts }
            val lastSeen = on.takeIf { state.value.lastSeen != previous.lastSeen }
            val result = privacy.update(readReceipts = readReceipts, lastSeen = lastSeen)
            if (result == null) {
                state.value = previous.copy(error = UiText.Res(R.string.communication_settings_privacyFailed))
            } else {
                apply(result)
            }
        }
    }

    /** Значения сервера [value] — на экран; `null` — сервер недоступен. */
    private fun apply(value: MessagePrivacy?) {
        state.update { current ->
            if (value == null) {
                current.copy(error = UiText.Res(R.string.communication_settings_privacyFailed))
            } else {
                // Значения сервера на экран; «Превью ссылок» остаётся локальным и не сбрасывается.
                current.copy(
                    isReady = true,
                    readReceipts = value.readReceipts,
                    lastSeen = value.lastSeen,
                    error = null,
                )
            }
        }
    }
}
