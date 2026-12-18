/*
 * GroupCallViewModel.kt
 * Inly Android · Features · Групповой звонок · ViewModel
 *
 * Что делает: экран группового звонка (C-0071): название группы и число участников, подключение, сетка плиток
 * (я первым, за мной участники), имена по меткам моих контактов, «говорит», микрофон и камера каждого,
 * «Подключается…» до ключа кадров; кнопки микрофона, камеры, смены камеры и «Выйти»; отказ «В звонке уже 6 человек»
 * и «Не удалось подключиться».
 * Зачем: экран не знает LiveKit и не решает, кто в звонке — состояние движка (GroupCalls) и каталог групп уже всё
 * знают (ADR-0009 iOS); модель не копирует состояние, а вычисляет поверх него.
 * Связи: GroupCalls (:services) — состояние, вход/выход, микрофон и камера; GroupsService — состав и названия;
 * CommunicationPreferences — метки контактов. Показывает GroupCallScreen; тест — GroupCallViewModelTest.
 * Аналог на iOS — GroupCallViewModel.swift (C-0071 Ф6).
 */

package chat.inly.messenger.features.communication.groupcall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groupcall.GroupCallParticipant
import chat.inly.messenger.services.groupcall.GroupCallState
import chat.inly.messenger.services.groupcall.GroupCalls
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupsService
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel экрана группового звонка.
 *
 * @property calls звонки: состояние, комната видео, микрофон, камера, выход.
 * @property groups каталог групп: название и участники; `null` — сборка без групп.
 * @property preferences метки контактов на телефоне.
 */
public class GroupCallViewModel(
    private val calls: GroupCalls,
    private val groups: GroupsService?,
    private val preferences: CommunicationPreferences,
) : ViewModel() {
    /** Звонки для экрана видео: рендерерам нужна комната и дорожки (GroupCallVideo). */
    public val groupCalls: GroupCalls get() = calls

    /**
     * Состояние на момент открытия окна: прошлый звонок оставляет ENDED (и его ошибку) — окно, открытое для нового
     * входа, по нему не закрывается и не показывает старую ошибку; закрывает только новый конец.
     */
    private val initial: GroupCallState = calls.state.value

    /** Каталог групп; группа не загружена — состояние показывает «Группа» и «Участник». */
    private val entries: Flow<List<GroupEntry>> = groups?.groups ?: flowOf(emptyList())

    /** Состояние экрана. */
    public val uiState: StateFlow<GroupCallUiState> = combine(
        calls.state,
        entries,
        preferences.prefs,
    ) { call, list, prefs -> stateOf(call, list, prefs) }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        stateOf(calls.state.value, groups?.groups?.value.orEmpty(), preferences.prefs.value),
    )

    /** Микрофон включить или выключить. */
    public fun onToggleMicrophone() {
        calls.setMicrophone(!calls.state.value.micOn)
    }

    /** Меняется только выход. Подсветка приходит с подтверждением от Android. */
    public suspend fun onToggleSpeaker(): Boolean {
        // Во время подключения ещё нет маршрута.
        val state = calls.state.value
        if (state.phase != GroupCallState.Phase.LIVE) return true
        return state.call?.let { calls.toggleSpeaker(it.id) } ?: false
    }

    /** Камера включить или выключить (разрешение спрашивает экран). */
    public fun onToggleCamera() {
        calls.setCamera(!calls.state.value.cameraOn)
    }

    /** Передняя ↔ задняя камера. */
    public fun onSwitchCamera() {
        calls.switchCamera()
    }

    /** «Выйти»: выход из звонка; состояние станет ENDED — экран закроется. */
    public fun onLeave() {
        viewModelScope.launch { calls.leave() }
    }

    /** Состояние экрана по звонку [state], группам [list] и меткам [prefs]. */
    private fun stateOf(state: GroupCallState, list: List<GroupEntry>, prefs: CommunicationPrefs): GroupCallUiState {
        // Группа звонка: название и состав участников.
        val entry = state.call?.groupId?.let { id -> list.firstOrNull { it.group.id == id } }
        // Плитки сетки: я первым, за мной участники комнаты (до предела комнаты).
        val tiles = buildList {
            add(myTile(state))
            state.participants.take(GroupCallInfo.MAX - 1).forEach { participant ->
                add(tileOf(participant, entry, prefs))
            }
        }
        return GroupCallUiState(
            closed = state.phase == GroupCallState.Phase.ENDED && state !== initial,
            groupName = nameOfGroup(entry?.group?.title),
            memberCount = state.participants.size + 1,
            connecting = state.phase == GroupCallState.Phase.CONNECTING,
            tiles = tiles.toImmutableList(),
            micOn = micShown(state),
            cameraOn = state.cameraOn,
            speakerOn = state.speakerOn,
            error = if (state === initial) null else errorOf(state.error),
        )
    }

    /** Моя плитка: «Вы», моё видео и мой микрофон. */
    private fun myTile(state: GroupCallState): GroupCallUiState.Tile = GroupCallUiState.Tile(
        identity = null,
        name = UiText.Res(R.string.groupCall_youAndroid),
        video = state.cameraOn,
        micOn = micShown(state),
    )

    /**
     * Микрофон на экране: пока идёт подключение, он включится сам при входе в комнату — показывать «выключен» нельзя
     * (Galaxy Flip, C-0074: казалось, что звонок начинается без звука).
     */
    private fun micShown(state: GroupCallState): Boolean =
        state.micOn || state.phase == GroupCallState.Phase.CONNECTING

    /** Плитка участника: имя по метке моего контакта, его камера и микрофон. */
    private fun tileOf(
        participant: GroupCallParticipant,
        entry: GroupEntry?,
        prefs: CommunicationPrefs,
    ): GroupCallUiState.Tile {
        // Метка моего контакта: участник группы может быть моим контактом (protocol/groups.md).
        val label = entry?.member(participant.memberId)?.contactId?.let(prefs::label)
        return GroupCallUiState.Tile(
            identity = participant.identity,
            name = if (label.isNullOrBlank()) UiText.Res(R.string.groups_member_unknown) else nameOf(label),
            initials = initialsOf(label),
            video = participant.cameraOn,
            speaking = participant.speaking,
            micOn = participant.micOn,
            secured = participant.secured,
        )
    }

    /** Название группы; каталог её не знает — «Группа», не пустая шапка. */
    private fun nameOfGroup(title: String?): UiText =
        if (title.isNullOrBlank()) UiText.Res(R.string.groups_chat_untitled) else UiText.Raw(title)

    /**
     * Сообщение об отказе: «В звонке уже 6 человек» или «Не удалось подключиться к звонку». Звонок кончился сам
     * (`group_call_ended`) — не отказ, сообщения нет.
     */
    private fun errorOf(error: String?): UiText? = when (error) {
        null, GROUP_CALL_ENDED -> null
        GROUP_CALL_FULL -> UiText.Res(R.string.groupCall_fullAndroid)
        else -> UiText.Res(R.string.groupCall_failedAndroid)
    }

    /** Значения экрана и коды ошибок сервера. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Звонок кончился (кадр `group_call_ended`): это не отказ подключения. */
        const val GROUP_CALL_ENDED = "group_call_ended"

        /** В комнате уже предел участников (`409 group_call_full`). */
        const val GROUP_CALL_FULL = "group_call_full"
    }
}
