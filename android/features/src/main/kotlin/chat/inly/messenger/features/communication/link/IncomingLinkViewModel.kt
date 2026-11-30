/*
 * IncomingLinkViewModel.kt
 * Inly Android · Общение · Ссылка · ViewModel
 *
 * Что делает: проверяет у сервера код из открытой ссылки (`GET /v1/links/:code`): приглашение показывает «Добавить в
 * контакты?», по «Добавить» гасит код, спрашивает «Как записать?» и закрывается; ссылка-звонок — «Ответить» (звонок
 * идёт на своём экране) и «Отклонить»; отказ — текст причины.
 * Зачем: ссылка из браузера или мессенджера открывает приложение сразу на нужном шаге (App Links + `inly://c/…`);
 * человек добавляет контакт одним касанием, а не вводит код.
 * Связи: пользуется CommunicationService, CommunicationPreferences, PushService; показывает IncomingLinkScreen;
 * тексты — CommunicationFailureDisplay. Аналог на iOS — IncomingLinkViewModel.swift.
 */

package chat.inly.messenger.features.communication.link

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.NamePrompt
import chat.inly.messenger.features.communication.presentation.inviteText
import chat.inly.messenger.models.communication.LinkInfo
import chat.inly.messenger.models.communication.LinkKind
import chat.inly.messenger.services.call.CallLauncher
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.push.PushService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel экрана ссылки с кодом [code].
 *
 * @property code код приглашения в каноническом виде.
 * @property communication контакты и приглашения.
 * @property preferences метки контактов на телефоне.
 * @property push пуши: после добавления контакта профиль уходит на сервер.
 * @property calls звонки: «Ответить» на ссылку-звонок.
 * @property callLauncher «Отклонить» ссылку-звонок.
 */
public class IncomingLinkViewModel(
    private val code: String,
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val push: PushService,
    private val calls: CallService,
    private val callLauncher: CallLauncher,
) : ViewModel() {
    /** Состояние экрана. */
    private val _uiState = MutableStateFlow(IncomingLinkUiState())

    /** Состояние экрана только для чтения. */
    public val uiState: StateFlow<IncomingLinkUiState> = _uiState.asStateFlow()

    /** Ссылка-звонок, на которую можно ответить; `null` — это не звонок. */
    private var link: LinkInfo? = null

    /** Нужен для проверки ссылки: уже проверенное приглашение не запрашивается снова при повороте экрана. */
    private var loaded = false

    /** Экран открыт: сервер говорит, что за ссылка. */
    public fun onAppear() {
        if (loaded) return
        loaded = true
        viewModelScope.launch {
            when (val result = communication.link(code)) {
                is CommunicationResult.Done -> show(result.value)
                is CommunicationResult.Failed -> fail(result.failure.inviteText())
            }
        }
    }

    /** «Добавить в контакты». */
    public fun onAdd() {
        if (_uiState.value.isBusy || _uiState.value.stage != IncomingLinkStage.CONTACT) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            when (val result = communication.redeem(code, via = "link")) {
                is CommunicationResult.Done -> {
                    push.refresh()
                    // Вопрос «Как записать?» с именем, под которым пригласивший представился.
                    val prompt = NamePrompt(result.value.contact.id, result.value.fromLabel.orEmpty())
                    _uiState.update { it.copy(isBusy = false, namePrompt = prompt) }
                }
                is CommunicationResult.Failed -> {
                    _uiState.update { it.copy(isBusy = false) }
                    fail(result.failure.inviteText())
                }
            }
        }
    }

    /** «Ответить» на ссылку-звонок: звонок идёт на своём экране, этот закрывается. */
    public fun onAnswer() {
        // Ссылка-звонок, на которую отвечаем, и её звонок.
        val ringing = link?.takeIf { _uiState.value.stage == IncomingLinkStage.CALL } ?: return
        val callId = ringing.callId ?: return
        _uiState.update { it.copy(isFinished = true) }
        viewModelScope.launch { calls.answerByLink(callId, ringing.fromLabel) }
    }

    /** «Отклонить» ссылку-звонок: собеседник услышит отказ, экран закрывается. */
    public fun onDecline() {
        // Звонок по ссылке, если это ссылка-звонок.
        val callId = link?.callId
        _uiState.update { it.copy(isFinished = true) }
        if (_uiState.value.stage == IncomingLinkStage.CALL && callId != null) {
            viewModelScope.launch { callLauncher.declineLinkCall(callId) }
        }
    }

    /** «Не сейчас»: экран закрывается. */
    public fun onDismiss() {
        _uiState.update { it.copy(isFinished = true) }
    }

    /** «Как записать?» сохранено: имя остаётся на телефоне, экран закрывается. */
    public fun onNameSaved(name: String) {
        _uiState.value.namePrompt?.let { prompt -> preferences.setLabel(prompt.contactId, name) }
        _uiState.update { it.copy(namePrompt = null, isFinished = true) }
    }

    /** «Как записать?» пропущено: контакт остаётся «Контактом Inly», экран закрывается. */
    public fun onNameSkipped() {
        _uiState.update { it.copy(namePrompt = null, isFinished = true) }
    }

    /** Показывает ссылку [info]: приглашение — предложение; звонок — «Ответить»; закончившийся звонок — отказ. */
    private fun show(info: LinkInfo) {
        link = info
        when {
            info.kind == LinkKind.CALL && info.callId != null && info.state == STATE_RINGING -> _uiState.update {
                it.copy(
                    stage = IncomingLinkStage.CALL,
                    title = info.fromLabel?.let { name -> UiText.Res(R.string.incoming_call_title, name) }
                        ?: UiText.Res(R.string.incoming_call_titleNoName),
                )
            }
            info.kind == LinkKind.CALL -> fail(UiText.Res(R.string.call_failure_linkExpired))
            info.kind == LinkKind.CONTACT && info.isRedeemed -> fail(UiText.Res(R.string.invite_error_expired))
            info.kind == LinkKind.CONTACT -> _uiState.update {
                it.copy(
                    stage = IncomingLinkStage.CONTACT,
                    title = info.fromLabel?.let { name -> UiText.Res(R.string.incoming_contact_title, name) }
                        ?: UiText.Res(R.string.incoming_contact_titleNoName),
                )
            }
            else -> fail(UiText.Res(R.string.communication_unavailable))
        }
    }

    /** Показывает отказ [text]. */
    private fun fail(text: UiText) {
        _uiState.update {
            it.copy(
                stage = IncomingLinkStage.FAILED,
                title = UiText.Res(R.string.incoming_failedTitle),
                failure = text,
            )
        }
    }

    /** Значения ссылки. */
    private companion object {
        /** Состояние ссылки-звонка, на которую можно ответить. */
        const val STATE_RINGING = "ringing"
    }
}
