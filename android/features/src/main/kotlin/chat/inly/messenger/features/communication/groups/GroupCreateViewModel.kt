/*
 * GroupCreateViewModel.kt
 * Inly Android · Общение · Группы · ViewModel создания
 *
 * Что делает: ведёт создание группы: шаг выбора моих контактов, шаг названия (1–64 символа), создание через
 * GroupsService и ключ чата новой группы.
 * Зачем: C-0051 Ф3 (ADR-071) — группа «своих» заводится в два шага, как у iOS; имена контактов живут только на
 * телефоне (ADR-0034), сообщения группы идут обычным чатом с ключом `g:<id>`.
 * Связи: GroupsService (:services), CommunicationService и CommunicationPreferences; показывает GroupCreateScreen;
 * тексты отказа — GroupDisplay. Аналог на iOS — GroupCreateViewModel.swift.
 */

package chat.inly.messenger.features.communication.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.channels.channelText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.channels.ChannelService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.groups.GroupResult
import chat.inly.messenger.services.groups.GroupsService
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel создания группы.
 *
 * @property groups группы: создание и перечитывание списка.
 * @property communication мои контакты: кого можно добавить.
 * @property preferences метки контактов на телефоне: имена в списке выбора.
 * @property channels сервис каналов (C-0073); `null` — сборка без каналов, переключатель скрыт.
 */
public class GroupCreateViewModel(
    private val groups: GroupsService,
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val channels: ChannelService? = null,
) : ViewModel() {
    /**
     * Часть состояния, которой владеет экран: отметки, шаг, название, занятость, отказ и созданная группа.
     *
     * @property selected отмеченные контакты.
     * @property step текущий шаг.
     * @property title введённое название.
     * @property isChannel создаётся канал.
     * @property isBusy идёт создание.
     * @property error текст отказа последней операции.
     * @property chatKey ключ чата созданной группы.
     */
    private data class Local(
        val selected: Set<String> = emptySet(),
        val step: GroupCreateUiState.Step = GroupCreateUiState.Step.MEMBERS,
        val title: String = "",
        val isChannel: Boolean = false,
        val isBusy: Boolean = false,
        val error: UiText? = null,
        val chatKey: String? = null,
    )

    /** События экрана: отметки, шаг, название, занятость, ошибка и созданная группа. */
    private val local = MutableStateFlow(Local())

    /** Состояние создания группы. */
    public val uiState: StateFlow<GroupCreateUiState> =
        combine(communication.state, preferences.prefs, local) { state, prefs, own ->
            // Контакты для выбора: заблокированные и удалившие данные не показываются.
            val contacts = state.contacts.filterNot { it.blocked || it.deleted }.map { contact ->
                // Метка контакта на телефоне: имя в списке выбора.
                val label = prefs.label(contact.id)
                GroupCreateUiState.Choice(contact.id, nameOf(label), initialsOf(label), contact.id in own.selected)
            }
            GroupCreateUiState(
                contacts = contacts.toImmutableList(),
                step = own.step,
                title = own.title,
                isChannel = own.isChannel && channels != null,
                canChooseChannel = channels != null,
                isBusy = own.isBusy,
                error = own.error,
                chatKey = own.chatKey,
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            GroupCreateUiState(),
        )

    /** Экран открылся: список контактов перечитывается с сервера. */
    public fun onAppear() {
        viewModelScope.launch { communication.refresh() }
    }

    /** Контакт отмечен или снят. */
    public fun onToggleContact(id: String) {
        local.update { own -> own.copy(selected = if (id in own.selected) own.selected - id else own.selected + id) }
    }

    /** «Далее»: к названию; без отмеченных контактов тоже — остальные придут по ссылке (как на iOS). */
    public fun onContinue() {
        local.update { it.copy(step = GroupCreateUiState.Step.TITLE, error = null) }
    }

    /** «Назад»: с названия — к выбору контактов; `false` — экран закрывается. */
    public fun onBack(): Boolean {
        // Название уже вводится: шаг возвращается к выбору контактов.
        val naming = local.value.step == GroupCreateUiState.Step.TITLE
        if (naming) local.update { it.copy(step = GroupCreateUiState.Step.MEMBERS, error = null) }
        return naming
    }

    /** Название изменилось: длиннее 64 символов не принимается. */
    public fun onTitleChange(text: String) {
        local.update { it.copy(title = text.take(TITLE_MAX_LENGTH), error = null) }
    }

    /** Переключатель «Канал» на шаге названия; без сервиса каналов ничего не меняет. */
    public fun onToggleChannel(isChannel: Boolean) {
        if (channels == null) return
        local.update { it.copy(isChannel = isChannel, error = null) }
    }

    /** «Создать»: группа или канал заводится на сервере, экран открывает её чат. */
    public fun onCreate() {
        // Название без пробелов по краям.
        val title = local.value.title.trim()
        if (title.isEmpty() || local.value.isBusy) return
        // Отмеченные контакты на момент нажатия.
        val contactIds = local.value.selected.toList()
        // Сервис каналов, если выбран переключатель «Канал» и сервис есть в сборке.
        val channel = if (local.value.isChannel) channels else null
        local.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            // Итог создания: id группы или канала либо причина отказа.
            val result: GroupResult<String> = if (channel != null) {
                channel.createChannel(title, contactIds)
            } else {
                groups.create(title, contactIds)
            }
            when (result) {
                is GroupResult.Done -> local.update { it.copy(isBusy = false, chatKey = GroupChat.key(result.value)) }
                is GroupResult.Failed -> local.update {
                    // Текст отказа: у канала свои причины, у группы — общие.
                    val error = if (channel != null) result.failure.channelText() else result.failure.text()
                    it.copy(isBusy = false, error = error)
                }
            }
        }
    }

    /** Чат созданной группы открыт: повторно его не открывать. */
    public fun onChatOpened() {
        local.update { it.copy(chatKey = null) }
    }

    /** Значения экрана. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Предел названия группы в протоколе (`protocol/groups.md`). */
        const val TITLE_MAX_LENGTH = 64
    }
}
