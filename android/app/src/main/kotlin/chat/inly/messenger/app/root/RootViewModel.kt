/*
 * RootViewModel.kt
 * Inly Android · App · Корень интерфейса · ViewModel
 *
 * Что делает: решает, что показывает корень приложения — онбординг, вкладки, лист уведомлений, — при появлении
 * экрана обновляет пуши, предлагает лист уведомлений (после онбординга и в свой срок), передаёт ответ на системный
 * запрос разрешения и гасит переход по касанию пуша.
 * Зачем: логика корня — не в Compose; состояние не копируется, а выводится из сервисов через `combine`. Лист
 * уведомлений не появляется поверх онбординга, другого листа и идущего звонка (как на iOS).
 * Связи: AppRoot, RootUiState, OnboardingService, PushService, PushTaps; создаёт InlyViewModelFactory. Аналог на
 * iOS — RootViewModel.swift.
 */

package chat.inly.messenger.app.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.onboarding.OnboardingService
import chat.inly.messenger.services.onboarding.OnboardingState
import chat.inly.messenger.services.push.PushService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel корня приложения.
 *
 * @property onboarding сервис онбординга: показ при первом запуске.
 * @property push пуши: лист согласия, разрешение, профиль.
 * @property ensureReturn ключ автоматического возврата есть у аккаунта (C-0125); до конца онбординга не зовётся.
 * @property links просьбы перейти на экран: касание пуша и ссылка приглашения.
 */
internal class RootViewModel(
    private val onboarding: OnboardingService,
    private val push: PushService,
    private val links: RootLinks,
    private val ensureReturn: suspend () -> Unit = {},
) : ViewModel() {
    /** Состояние корня: выводится из сервисов, пока на него кто-то подписан. */
    val uiState: StateFlow<RootUiState> =
        combine(onboarding.state, push.state, links.pushTaps.link) { onboardingState, pushState, link ->
            RootUiState(
                gate = gateOf(onboardingState),
                isPushConsentPresented = pushState.isPresented,
                requestsNotificationPermission = pushState.requestsPermission,
                pushLink = link,
            )
        }
            .combine(links.invites.code) { state, inviteCode -> state.copy(inviteCode = inviteCode) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RootUiState())

    /**
     * Экран появился или вернулся на передний план: разрешение на уведомления могли поменять в настройках телефона —
     * пуши перечитываются; лист уведомлений — если пришёл его срок.
     */
    fun onAppear() {
        push.refresh()
        if (onboarding.state.value.isSeen == true) viewModelScope.launch { ensureReturn() }
        push.offerIfDue(isBlocked = isBlocked(), onboardingSeen = onboarding.state.value.isSeen == true)
    }

    /** Онбординг закрыт: лист согласия на уведомления — после анимации закрытия. */
    fun onOnboardingClosed() {
        viewModelScope.launch { ensureReturn() }
        viewModelScope.launch {
            delay(PUSH_PROMPT_DELAY_MILLIS)
            push.offerAfterOnboarding()
        }
    }

    /** Корень показал системный запрос разрешения на уведомления: просьба погашена. */
    fun onNotificationRequestHandled() {
        push.permissionRequestHandled()
    }

    /** Ответ на системный запрос разрешения на уведомления. */
    fun onNotificationPermission(granted: Boolean) {
        push.permissionAnswered(granted)
    }

    /** Корень перешёл по касанию пуша: место погашено. */
    fun onPushLinkHandled() {
        links.pushTaps.linkHandled()
    }

    /** Корень перешёл по ссылке приглашения: код погашен. */
    fun onInviteCodeHandled() {
        links.invites.handled()
    }

    /** Экран занят: онбординг или лист уведомлений. */
    private fun isBlocked(): Boolean =
        onboarding.state.value.isPresented || push.state.value.isPresented

    /** Первый слой по состоянию онбординга: пока отметка читается — загрузка. */
    private fun gateOf(state: OnboardingState): RootGate = when {
        state.isSeen == null -> RootGate.LOADING
        state.isPresented -> RootGate.ONBOARDING
        else -> RootGate.MAIN
    }

    /** Постоянные значения корня. */
    companion object {
        /** Сколько состояние живёт без подписчиков: поворот экрана не пересобирает его заново. */
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Пауза между закрытием онбординга и листом уведомлений, мс: лист не наезжает на анимацию (как на iOS). */
        const val PUSH_PROMPT_DELAY_MILLIS = 700L
    }
}
