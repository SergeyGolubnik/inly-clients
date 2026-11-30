/*
 * CallSetupViewModel.kt
 * Inly Android · Общение · Набор звонка · ViewModel
 *
 * Что делает: ведёт экран набора — вопрос «Как вас называть?» для ссылки, галочку «Показывать имя в превью», главную
 * кнопку «Позвонить» или «Отправить ссылку»; язык звонка берётся из настроек телефона.
 * Зачем: экран не держит ни денег, ни согласий: звонок с контактом бесплатен, перевода в звонке больше нет.
 * Связи: CallLauncher (звонок), CommunicationService и CommunicationPreferences (имя), CallDefaults (язык звонка),
 * CallSetupScreen. Аналог на iOS — CallSetupViewModel.swift.
 */

package chat.inly.messenger.features.communication.callsetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.call.CallDefaults
import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallPlacement
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * ViewModel экрана набора.
 *
 * @property contactId контакт, которому звоним; `null` — звонок по ссылке.
 * @property communication контакты: имя для заголовка.
 * @property preferences имя, «Показывать моё имя».
 * @property launcher начало звонка.
 * @property interfaceLanguage язык интерфейса — мой язык по умолчанию.
 * @property locale язык интерфейса; оставлен в списке, чтобы не менять вызовы экрана.
 */
public class CallSetupViewModel(
    private val contactId: String?,
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val launcher: CallLauncher,
    private val interfaceLanguage: () -> String,
    @Suppress("UnusedPrivateProperty") // язык интерфейса: оставлен, чтобы не менять вызовы экрана
    private val locale: () -> Locale = Locale::getDefault,
) : ViewModel() {
    /**
     * Часть состояния, которой владеет сам экран.
     *
     * @property nameAsked вопрос «Как вас называть?» задан (решается один раз, пока экран открыт); `null` — не решено.
     * @property isStarted звонок начат.
     */
    private data class Local(
        val nameAsked: Boolean? = null,
        val isStarted: Boolean = false,
    )

    /** Часть состояния, которой владеет экран. */
    private val local = MutableStateFlow(Local())

    /** Состояние экрана: свои данные + данные телефона + контакты. */
    public val uiState: StateFlow<CallSetupUiState> = combine(
        local,
        preferences.prefs,
        communication.state,
    ) { own, prefs, _ ->
        stateOf(own, prefs)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        stateOf(local.value, preferences.prefs.value),
    )

    init {
        // Спросить имя только если его ещё нет к моменту открытия: поле остаётся, пока человек вводит имя.
        viewModelScope.launch {
            // Данные телефона после чтения с диска.
            val prefs = preferences.prefs.first { it.isLoaded }
            local.update { it.copy(nameAsked = contactId == null && prefs.trimmedName == null) }
        }
    }

    /** Галочка «Показывать имя в превью ссылки». */
    public fun onShowName(show: Boolean) {
        preferences.setShowName(show)
    }

    /** Изменено имя «Как вас называть?»: запоминается на телефоне. */
    public fun onNameChange(name: String) {
        preferences.setDisplayName(name)
    }

    /** Главная кнопка: звонок контакту или ссылка. */
    public fun onStart() {
        place()
    }

    /** Кнопка «Видеозвонок» (только контакту): тот же звонок, камера включается после ответа. */
    public fun onStartVideo() {
        place(video = true)
    }

    /** Создаёт звонок; экран закрывается, когда звонок начат, — дальше экран звонка. */
    private fun place(video: Boolean = false) {
        // Кому звоним: контакт экрана или ссылка.
        val target = contactId?.let { CallTarget.Contact(it) } ?: CallTarget.Link()
        local.update { it.copy(isStarted = true) }
        viewModelScope.launch {
            launcher.place(CallPlacement(target, video))
        }
    }

    /** Состояние по своим данным [own] и телефону [prefs]. */
    private fun stateOf(own: Local, prefs: CommunicationPrefs): CallSetupUiState {
        // Звонок по ссылке: у него нет контакта.
        val isLink = contactId == null
        // Язык звонка: мой язык — последний выбор на телефоне или язык интерфейса.
        val mine = CallDefaults.myLanguage(prefs.myLanguage, interfaceLanguage())
        return CallSetupUiState(
            isLink = isLink,
            title = if (isLink) {
                UiText.Res(R.string.call_setup_titleLink)
            } else {
                UiText.Res(R.string.call_setup_titleContact, nameOf(prefs.label(contactId)))
            },
            asksName = own.nameAsked ?: false,
            name = prefs.displayName,
            myLanguage = mine,
            showsName = prefs.showName,
            primaryTitle = UiText.Res(if (isLink) R.string.call_setup_sendLink else R.string.call_setup_call),
            isStarted = own.isStarted,
        ).withVideo(isLink)
    }

    /** Видеозвонок: кнопка контакту, когда телефон умеет видео; иначе — пояснение. */
    private fun CallSetupUiState.withVideo(isLink: Boolean): CallSetupUiState = copy(
        showsVideoCall = !isLink && launcher.videoSupported,
        videoUnavailable = !isLink && !launcher.videoSupported,
    )

    /** Значения ViewModel. */
    private companion object {
        /** Сколько держать состояние после ухода подписчиков, мс. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
