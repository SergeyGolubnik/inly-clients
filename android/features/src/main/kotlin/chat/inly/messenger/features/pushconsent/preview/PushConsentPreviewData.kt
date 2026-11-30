/*
 * PushConsentPreviewData.kt
 * Inly Android · Уведомления: лист согласия · Данные превью
 *
 * Что делает: хранит данные листа уведомлений для превью студии: состояние и сервис пушей без хранилища и системы.
 * Зачем: превью не ходят в сервисы, хранилище и сеть (.tech/conventions.md §11); в боевом коде эти данные не
 * используются (правило R6).
 * Связи: превью PushConsentScreen.
 */

package chat.inly.messenger.features.pushconsent.preview

import chat.inly.messenger.features.pushconsent.PushConsentUiState
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushService
import chat.inly.messenger.services.push.PushState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Данные листа уведомлений для превью. */
internal object PushConsentPreviewData {
    /** Сервис пушей для превью листа целиком: лист открыт, ответы ничего не меняют. */
    val service: PushService = object : PushService {
        /** Лист открыт, система ещё не спрашивала. */
        override val state: StateFlow<PushState> =
            MutableStateFlow(PushState(permission = PushPermission.NOT_DETERMINED, isPresented = true))

        /** В превью ничего не делает. */
        override fun start() = Unit

        /** В превью ничего не делает. */
        override fun refresh() = Unit

        /** В превью ничего не делает. */
        override fun offerAfterOnboarding() = Unit

        /** В превью ничего не делает. */
        override fun offerIfDue(isBlocked: Boolean, onboardingSeen: Boolean) = Unit

        /** В превью «Разрешить» ничего не делает. */
        override fun accept() = Unit

        /** В превью «Не сейчас» ничего не делает. */
        override fun decline() = Unit

        /** В превью ничего не делает. */
        override fun setTips(enabled: Boolean) = Unit

        /** В превью ничего не делает. */
        override fun requestPermission() = Unit

        /** В превью ничего не делает. */
        override fun permissionRequestHandled() = Unit

        /** В превью ничего не делает. */
        override fun permissionAnswered(granted: Boolean) = Unit
    }

    /** Все пункты листа. */
    val state: PushConsentUiState = PushConsentUiState()
}
