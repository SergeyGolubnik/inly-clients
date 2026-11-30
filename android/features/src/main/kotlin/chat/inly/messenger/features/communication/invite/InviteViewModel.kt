/*
 * InviteViewModel.kt
 * Inly Android · Общение · Приглашение · ViewModel
 *
 * Что делает: ведёт экран «Добавить контакт»: спрашивает имя, создаёт код (QR, ссылка, «XXXX-XXXX»), раз в три секунды
 * смотрит, не погасили ли код, гасит чужой код (QR или ручной ввод), спрашивает «Как записать?» и проверяет
 * уведомления, чтобы звонок дошёл (ERR-0204).
 * Зачем: ERR-0235 iOS — обновление кода после погашения идёт отдельной задачей `viewModelScope`, а не внутри
 * задачи опроса: иначе смена кода отменяла бы собственные запросы («Нет связи», вечное «Создаём код…»).
 * Связи: пользуется CommunicationService, CommunicationPreferences, AvatarService, PushService; показывает
 * InviteScreen; тексты — CommunicationFailureDisplay. Аналог на iOS — InviteViewModel.swift.
 */

package chat.inly.messenger.features.communication.invite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.CameraAccess
import chat.inly.messenger.features.communication.model.InviteTab
import chat.inly.messenger.features.communication.model.NamePrompt
import chat.inly.messenger.features.communication.presentation.inviteText
import chat.inly.messenger.models.communication.AvatarInitials
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.InviteLinkParser
import chat.inly.messenger.models.communication.InviteTicket
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushService
import chat.inly.messenger.services.push.PushState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * ViewModel экрана «Добавить контакт».
 *
 * @property communication контакты и приглашения.
 * @property preferences имя на телефоне.
 * @param avatars своё фото для «Моего QR»: ViewModel только подписывается на него.
 * @property push пуши: после добавления контакта профиль уходит на сервер, а при выключенных уведомлениях экран
 * предлагает включить.
 * @property locale язык интерфейса (оставлен, чтобы не менять вызовы экрана).
 * @property pollMillis пауза между проверками «код погашен?».
 */
@Suppress("TooManyFunctions") // по функции на каждое намерение экрана
public class InviteViewModel(
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    avatars: AvatarService,
    private val push: PushService,
    @Suppress("UnusedPrivateProperty") // язык интерфейса: оставлен, чтобы не менять вызовы экрана
    private val locale: () -> Locale = Locale::getDefault,
    private val pollMillis: Long = REDEMPTION_POLL_MILLIS,
) : ViewModel() {
    /**
     * Часть состояния, которой владеет сам экран: вкладка, код, ввод, камера, вопросы.
     *
     * @property tab выбранная вкладка.
     * @property nameConfirmed имя подтверждено (или уже было); `null` — ещё не проверяли.
     * @property ticket выданный код; `null` — ещё создаётся.
     * @property isCreating код создаётся.
     * @property error текст последней ошибки.
     * @property manualCode код, введённый руками.
     * @property isRedeeming код гасится.
     * @property cameraAccess доступ к камере.
     * @property namePrompt вопрос «Как записать?».
     */
    private data class Local(
        val tab: InviteTab = InviteTab.MY_QR,
        val nameConfirmed: Boolean? = null,
        val ticket: InviteTicket? = null,
        val isCreating: Boolean = false,
        val error: UiText? = null,
        val manualCode: String = "",
        val isRedeeming: Boolean = false,
        val cameraAccess: CameraAccess = CameraAccess.UNKNOWN,
        val namePrompt: NamePrompt? = null,
    )

    /** Состояние, которым владеет экран. */
    private val local = MutableStateFlow(Local())

    /** Задача опроса «код погашен?»; одна на экран. */
    private var watcher: Job? = null

    /** Последний добавившийся по личной ссылке, о котором уже знаем (C-0018). */
    private var seenContactId: String? = null

    /**
     * Лист «Мои приглашения»: действующие коды и их отзыв. Область корутин — этого экрана: лист живёт вместе с ним, а
     * отзыв своего кода приходит сюда через [onInviteRevoked].
     */
    public val inviteList: InviteListViewModel =
        InviteListViewModel(communication, viewModelScope, ::onInviteRevoked)

    /** Состояние экрана: свои данные + данные телефона + фото + уведомления. */
    public val uiState: StateFlow<InviteUiState> =
        combine(local, preferences.prefs, avatars.myPhoto, push.state) { own, prefs, photo, pushState ->
            stateOf(own, prefs, photo, pushState)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            stateOf(local.value, preferences.prefs.value, avatars.myPhoto.value, push.state.value),
        )

    /**
     * Экран появился ([visible] = `true`): если имя уже есть, создаётся первый код и начинается опрос; экран закрыт
     * ([visible] = `false`): опрос останавливается.
     */
    public fun onVisibilityChange(visible: Boolean) {
        if (!visible) {
            watcher?.cancel()
            watcher = null
            return
        }
        viewModelScope.launch {
            // Имя уже введено раньше — экран не спрашивает его снова.
            val prefs = preferences.prefs.value
            if (local.value.nameConfirmed == null) {
                local.update { it.copy(nameConfirmed = prefs.trimmedName != null) }
            }
            if (local.value.nameConfirmed == true && local.value.ticket == null) createInvite()
        }
    }

    /** Изменён текст в поле [field]: имя запоминается на телефоне, код — в состоянии экрана. */
    public fun onTextChange(field: InviteField, text: String) {
        when (field) {
            InviteField.NAME -> preferences.setDisplayName(text)
            InviteField.MANUAL_CODE -> local.update { it.copy(manualCode = text, error = null) }
        }
    }

    /** «Продолжить» после имени: создаётся первый код. */
    public fun onNameConfirm() {
        local.update { it.copy(nameConfirmed = true) }
        viewModelScope.launch { createInvite() }
    }

    /** Выбрана вкладка: «Мой QR» запускает опрос, «Сканировать» останавливает. */
    public fun onTabSelect(tab: InviteTab) {
        local.update { it.copy(tab = tab, error = null) }
        if (tab == InviteTab.MY_QR) startWatching() else watcher?.cancel()
    }

    /**
     * Код [code] отозван из «Моих приглашений». Если это код «Моего QR», экран выдаёт новый: иначе на экране остался бы
     * мёртвый QR, который собеседник уже не погасит.
     */
    public fun onInviteRevoked(code: String) {
        if (local.value.ticket?.code != code) return
        local.update { it.copy(ticket = null) }
        viewModelScope.launch { createInvite() }
    }

    /** «Добавить» в ручном вводе. */
    public fun onAddByCode() {
        // Код из поля; не похож на код — подсказка.
        val code = InviteLinkParser.codeFromText(local.value.manualCode)
        if (code == null) {
            local.update { it.copy(error = UiText.Res(R.string.invite_scan_invalid)) }
            return
        }
        redeem(code, via = "manual_code")
    }

    /** Сканер прочитал QR: текст проходит тот же разбор, что и ручной ввод. */
    public fun onScanned(text: String) {
        if (local.value.isRedeeming || local.value.namePrompt != null) return
        // Код из QR; чужой QR — подсказка.
        val code = InviteLinkParser.codeFromText(text)
        if (code == null) {
            local.update { it.copy(error = UiText.Res(R.string.invite_scan_invalid)) }
            return
        }
        redeem(code, via = "qr")
    }

    /** Ответ системы на запрос камеры. */
    public fun onCameraPermission(granted: Boolean) {
        local.update { it.copy(cameraAccess = if (granted) CameraAccess.GRANTED else CameraAccess.DENIED) }
    }

    /** Ответ на «Как записать?»: [name] сохраняется как метка; `null` — пропущено («Контакт Inly»). */
    public fun onNameAnswered(name: String?) {
        if (name != null) local.value.namePrompt?.let { prompt -> preferences.setLabel(prompt.contactId, name) }
        local.update { it.copy(namePrompt = null) }
    }

    /** «Разрешить уведомления» под подсказкой. */
    public fun onAllowNotifications() {
        push.requestPermission()
    }

    /**
     * Код для «Моего QR» и опрос; не создаёт второй, пока идёт первый. «Мой QR» — личная ссылка (ADR-041): сервер
     * на повторный запрос отдаёт ту же, поэтому открытия экрана коды не плодят (H-0006).
     */
    private suspend fun createInvite() {
        if (local.value.isCreating) return
        local.update { it.copy(isCreating = true) }
        // Свой язык для страницы-приглашения на сервере берётся из настроек в CommunicationService.
        val result = communication.createInvite()
        if (result is CommunicationResult.Done && result.value.reusable) {
            seenContactId = currentContactId(result.value.code)
        }
        when (result) {
            is CommunicationResult.Done -> {
                local.update { it.copy(ticket = result.value, isCreating = false, error = null) }
                startWatching()
            }
            is CommunicationResult.Failed ->
                local.update { it.copy(isCreating = false, error = result.failure.inviteText()) }
        }
    }

    /** Запускает опрос «код погашен?» (одна задача на экран) на вкладке «Мой QR». */
    private fun startWatching() {
        watcher?.cancel()
        watcher = viewModelScope.launch {
            // Круг опроса: пауза, затем вопрос серверу; опрос кончается, когда код погашен или экран ушёл с вкладки.
            do {
                delay(pollMillis)
            } while (isActive && local.value.tab == InviteTab.MY_QR && !checkRedeemed())
        }
    }

    /** Спрашивает у сервера, погашен ли свой код; погашен — запускает обработку и возвращает `true`. */
    private suspend fun checkRedeemed(): Boolean {
        // Свой код и ответ сервера о нём; нет кода или ответа — ждём следующий круг.
        val code = local.value.ticket?.code ?: return false
        val link = (communication.link(code) as? CommunicationResult.Done)?.value ?: return false
        if (link.reusable) {
            // Личная ссылка не гаснет: новый добавившийся виден по смене contact_id; опрос идёт дальше.
            val contactId = link.contactId ?: return false
            if (contactId == seenContactId) return false
            seenContactId = contactId
            onPersonalLinkUsed(contactId)
            return false
        }
        if (!link.isRedeemed) return false
        onRedeemedByOther(link.contactId)
        return true
    }

    /** Последний добавившийся по личной ссылке [code] на момент выдачи: от него «Как записать?» не спрашиваем. */
    private suspend fun currentContactId(code: String): String? =
        (communication.link(code) as? CommunicationResult.Done)?.value?.contactId

    /** По личной ссылке добавился [contactId]: «Как записать?», код на экране остаётся тем же. */
    private fun onPersonalLinkUsed(contactId: String) {
        local.update { it.copy(namePrompt = NamePrompt(contactId, "")) }
        push.refresh()
        viewModelScope.launch { communication.refresh() }
    }

    /**
     * Собеседник погасил код: спрашиваем имя контакта, а обновление списка и новый код запускаем отдельной задачей —
     * эта задача опроса завершается, и дочерние запросы в ней были бы отменены (ERR-0235 iOS).
     */
    private fun onRedeemedByOther(contactId: String?) {
        local.update { it.copy(ticket = null, namePrompt = contactId?.let { id -> NamePrompt(id, "") }) }
        push.refresh()
        viewModelScope.launch {
            communication.refresh()
            createInvite()
        }
    }

    /** Гасит код [code], полученный способом [via] (`qr`, `manual_code`); итог — «Как записать?» или отказ. */
    private fun redeem(code: String, via: String) {
        if (local.value.isRedeeming) return
        local.update { it.copy(isRedeeming = true, error = null) }
        viewModelScope.launch {
            // Итог погашения.
            when (val result = communication.redeem(code, via)) {
                is CommunicationResult.Done -> {
                    local.update {
                        it.copy(
                            isRedeeming = false,
                            manualCode = "",
                            namePrompt = NamePrompt(result.value.contact.id, result.value.fromLabel.orEmpty()),
                        )
                    }
                    push.refresh()
                }
                is CommunicationResult.Failed ->
                    local.update { it.copy(isRedeeming = false, error = result.failure.inviteText()) }
            }
        }
    }

    /** Состояние экрана по своим данным, телефону, фото и уведомлениям. */
    private fun stateOf(
        own: Local,
        prefs: CommunicationPrefs,
        photo: AvatarPhoto?,
        pushState: PushState,
    ): InviteUiState {
        return InviteUiState(
            tab = own.tab,
            isLoaded = prefs.isLoaded,
            asksName = own.nameConfirmed == false,
            name = prefs.displayName,
            inviteUrl = own.ticket?.url,
            displayCode = own.ticket?.displayCode,
            isCreating = own.isCreating,
            shareText = own.ticket?.let { UiText.Res(R.string.invite_share_contactText, it.url) },
            initials = AvatarInitials.of(prefs.displayName),
            photo = photo,
            error = own.error,
            manualCode = own.manualCode,
            canAddByCode = InviteLinkParser.codeFromText(own.manualCode) != null && !own.isRedeeming,
            isRedeeming = own.isRedeeming,
            cameraAccess = own.cameraAccess,
            namePrompt = own.namePrompt,
            notificationsOff = pushState.permission != null && pushState.permission != PushPermission.GRANTED,
        )
    }

    /** Значения экрана. */
    public companion object {
        /** Сколько держать подписку после ухода с экрана. */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Пауза между проверками «код погашен?», мс (как на iOS). */
        public const val REDEMPTION_POLL_MILLIS: Long = 3_000L
    }
}
