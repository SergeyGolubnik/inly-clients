/*
 * PushConsentViewModelTest.kt
 * Inly Android · Тесты · Уведомления: лист согласия
 *
 * Что делает: проверяет лист согласия на уведомления: пункты по порядку модели, «Разрешить» — согласие и просьба
 * системного запроса, «Не сейчас» — лист позже, советы не трогаются; лист закрывается в обоих случаях.
 * Зачем: ответ на лист — согласие на маркетинговые уведомления; он должен дойти до сервиса пушей ровно таким, каким
 * его дал пользователь.
 * Связи: PushConsentViewModel, FakePushService.
 */

package chat.inly.messenger.features.pushconsent

import chat.inly.messenger.features.pushconsent.model.PushConsentPoint
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushState
import chat.inly.messenger.services.testing.FakePushService
import org.junit.Assert.assertEquals
import org.junit.Test

/** Тесты ViewModel листа согласия на уведомления. */
class PushConsentViewModelTest {
    /** Пуши в памяти: лист открыт, система ещё не спрашивала. */
    private val push = FakePushService().also { fake ->
        fake.mutableState.value = PushState(permission = PushPermission.NOT_DETERMINED, isPresented = true)
    }

    /** ViewModel под проверкой. */
    private val viewModel = PushConsentViewModel(push)

    /** Пункты — советы и новости, в порядке модели. */
    @Test
    fun pointsFollowModelOrder() {
        assertEquals(
            listOf(PushConsentPoint.ACTIONS, PushConsentPoint.TIPS, PushConsentPoint.NEWS),
            viewModel.uiState.value.points.toList(),
        )
    }

    /** «Разрешить»: согласие, лист закрыт, корень должен показать системный запрос. */
    @Test
    fun allowAcceptsAndAsksSystem() {
        // Когда: нажата «Разрешить».
        viewModel.onAllowClick()

        // Тогда: согласие ушло в сервис, лист закрыт, просьба системного запроса есть.
        assertEquals(listOf("accept"), push.calls)
        assertEquals(
            PushState(permission = PushPermission.NOT_DETERMINED, marketing = true, requestsPermission = true),
            push.state.value,
        )
    }

    /** «Не сейчас» (и системная «Назад»): ответ ушёл в сервис, лист закрыт, советы остались включёнными. */
    @Test
    fun laterDeclines() {
        // Когда: нажата «Не сейчас».
        viewModel.onLaterClick()

        // Тогда: ответ ушёл в сервис, лист закрыт, советы включены.
        assertEquals(listOf("decline"), push.calls)
        assertEquals(PushState(permission = PushPermission.NOT_DETERMINED, marketing = true), push.state.value)
    }
}
