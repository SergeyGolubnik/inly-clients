/*
 * ContactViewModel.kt
 * Inly Android · Общение · Контакт · ViewModel
 *
 * Что делает: ведёт карточку контакта: имя и фото, «Как записать?» (метка только на телефоне), блок и разблок с
 * вопросом «Они не смогут вам звонить и писать», удаление контакта с вопросом.
 * Зачем: блок живёт на сервере и действует для ссылок (политика UGC Google Play); имя контакта сервер не знает
 * (ADR-0034 iOS). Действия карточки — строки формы высотой не меньше 48 dp (ERR-0216 iOS).
 * Связи: пользуется CommunicationService, CommunicationPreferences, AvatarService; показывает ContactScreen; тексты —
 * ContactDisplay, CommunicationFailureDisplay. Аналог на iOS — ContactDetailViewModel.swift.
 */

package chat.inly.messenger.features.communication.contact

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.features.communication.model.NamePrompt
import chat.inly.messenger.features.communication.presentation.generalText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.features.communication.presentation.subtitle
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * ViewModel карточки контакта [contactId].
 *
 * @property contactId контакт, чья карточка открыта.
 * @property communication контакты и блоки.
 * @property preferences метка контакта на телефоне.
 * @property avatars фото контакта.
 * @property wallClock часы телефона для «был в сети».
 * @property locale язык интерфейса (оставлен, чтобы не менять вызовы экрана).
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class ContactViewModel(
    public val contactId: String,
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val avatars: AvatarService,
    private val wallClock: WallClock = WallClock { System.currentTimeMillis() / MILLIS_PER_SECOND },
    @Suppress("UnusedPrivateProperty") // язык интерфейса: оставлен, чтобы не менять вызовы экрана
    private val locale: () -> Locale = Locale::getDefault,
) : ViewModel() {
    /**
     * Часть состояния, которой владеет карточка: вопросы, занятость, ошибка, «закрыть».
     *
     * @property isBusy идёт операция.
     * @property error текст ошибки последней операции.
     * @property renaming вопрос «Как записать?».
     * @property confirmsBlock открыт вопрос «Заблокировать?».
     * @property confirmsDelete открыт вопрос «Удалить контакт?».
     * @property isFinished карточку пора закрыть.
     */
    private data class Local(
        val isBusy: Boolean = false,
        val error: UiText? = null,
        val renaming: NamePrompt? = null,
        val confirmsBlock: Boolean = false,
        val confirmsDelete: Boolean = false,
        val isFinished: Boolean = false,
    )

    /** Состояние, которым владеет карточка. */
    private val local = MutableStateFlow(Local())

    /** Фото контакта: загружается по версии, не блокируя карточку. */
    private val photo: Flow<AvatarPhoto?> = communication.state
        .map { state -> state.contacts.firstOrNull { it.id == contactId } }
        .distinctUntilChanged()
        .mapLatest { contact -> contact?.let { avatars.contactPhoto(it) } }
        .onStart { emit(null) }

    /** Состояние карточки. */
    public val uiState: StateFlow<ContactUiState> =
        combine(communication.state, preferences.prefs, photo, local) { state, prefs, contactPhoto, own ->
            stateOf(state.contacts.firstOrNull { it.id == contactId }, prefs.label(contactId), contactPhoto, own)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            stateOf(
                communication.state.value.contacts.firstOrNull { it.id == contactId },
                preferences.prefs.value.label(contactId),
                null,
                local.value,
            ),
        )

    /** «Переименовать»: вопрос «Как записать?» с текущим именем. */
    public fun onRename() {
        local.update { it.copy(renaming = NamePrompt(contactId, preferences.prefs.value.label(contactId).orEmpty())) }
    }

    /** Имя сохранено. */
    public fun onRenameSaved(name: String) {
        preferences.setLabel(contactId, name)
        local.update { it.copy(renaming = null) }
    }

    /** Вопрос «Как записать?» закрыт без сохранения. */
    public fun onRenameDismissed() {
        local.update { it.copy(renaming = null) }
    }

    /** «Заблокировать» / «Разблокировать»: блок сначала спрашивает, разблок — сразу. */
    public fun onBlockClick() {
        // Контакт уже заблокирован.
        val blocked = communication.state.value.contacts.firstOrNull { it.id == contactId }?.blocked == true
        if (blocked) setBlocked(false) else local.update { it.copy(confirmsBlock = true) }
    }

    /** Ответ на вопрос «Заблокировать?». */
    public fun onBlockAnswered(confirmed: Boolean) {
        local.update { it.copy(confirmsBlock = false) }
        if (confirmed) setBlocked(true)
    }

    /** «Удалить контакт»: сначала вопрос. */
    public fun onDeleteClick() {
        local.update { it.copy(confirmsDelete = true) }
    }

    /** Ответ на вопрос «Удалить контакт?». */
    public fun onDeleteAnswered(confirmed: Boolean) {
        local.update { it.copy(confirmsDelete = false) }
        if (!confirmed) return
        run {
            when (val result = communication.deleteContact(contactId)) {
                is CommunicationResult.Done -> local.update { it.copy(isFinished = true) }
                is CommunicationResult.Failed -> local.update { it.copy(error = result.failure.generalText()) }
            }
        }
    }

    /** Блокирует или снимает блок. */
    private fun setBlocked(blocked: Boolean) {
        run {
            when (val result = communication.setBlocked(contactId, blocked)) {
                is CommunicationResult.Done -> Unit
                is CommunicationResult.Failed -> local.update { it.copy(error = result.failure.generalText()) }
            }
        }
    }

    /** Выполняет операцию [block] с признаком занятости; предыдущая ошибка сбрасывается. */
    private fun run(block: suspend () -> Unit) {
        local.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            block()
            local.update { it.copy(isBusy = false) }
        }
    }

    /** Состояние карточки по контакту [contact], метке [label], фото и своим данным [own]. */
    private fun stateOf(contact: Contact?, label: String?, contactPhoto: AvatarPhoto?, own: Local): ContactUiState {
        // Контакта нет в загруженном списке (удалён или список ещё не загружен): карточка пуста.
        if (contact == null) return ContactUiState(isFound = false, isFinished = own.isFinished)
        return ContactUiState(
            title = nameOf(label),
            initials = initialsOf(label),
            photo = contactPhoto,
            status = contact.subtitle(wallClock.nowEpochSeconds()),
            isBlocked = contact.blocked,
            isDeleted = contact.deleted,
            canCall = !contact.blocked && !contact.deleted,
            isBusy = own.isBusy,
            error = own.error,
            renaming = own.renaming,
            confirmsBlock = own.confirmsBlock,
            confirmsDelete = own.confirmsDelete,
            isFinished = own.isFinished,
        )
    }

    /** Значения карточки. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L
    }
}
