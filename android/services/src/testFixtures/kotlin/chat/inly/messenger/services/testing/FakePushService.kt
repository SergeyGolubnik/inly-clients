/*
 * FakePushService.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: ведёт состояние пушей в памяти по тем же правилам, что боевой сервис, и записывает вызовы.
 * Зачем: корень приложения, лист согласия и Настройки проверяются без настроек, системы и сервера: тест видит, что
 * экран попросил и как изменилось состояние.
 * Связи: подменяет PushService; боевая реализация — StoredPushService.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushService
import chat.inly.messenger.services.push.PushState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Пуши в памяти.
 *
 * @param permission разрешение на старте.
 */
public class FakePushService(permission: PushPermission = PushPermission.NOT_DETERMINED) : PushService {
    /** Изменяемое состояние; тест может задать его напрямую. */
    public val mutableState: MutableStateFlow<PushState> = MutableStateFlow(PushState(permission = permission))

    /** Разрешение, согласие, лист и просьба системного запроса. */
    override val state: StateFlow<PushState> = mutableState

    /** Вызовы по порядку: имя метода, у предложений — с аргументами. */
    public val calls: MutableList<String> = mutableListOf()

    /** Записывает запуск. */
    override fun start() {
        calls += "start"
    }

    /** Записывает возврат на экран. */
    override fun refresh() {
        calls += "refresh"
    }

    /** Показывает лист. */
    override fun offerAfterOnboarding() {
        calls += "offerAfterOnboarding"
        mutableState.update { it.copy(isPresented = true) }
    }

    /** Записывает предложение с аргументами; лист не открывает — это решает боевой сервис. */
    override fun offerIfDue(isBlocked: Boolean, onboardingSeen: Boolean) {
        calls += "offerIfDue($isBlocked, $onboardingSeen)"
    }

    /** Согласие; без разрешения — просьба системного запроса. */
    override fun accept() {
        calls += "accept"
        mutableState.update {
            it.copy(
                isPresented = false,
                marketing = true,
                requestsPermission = it.permission == PushPermission.NOT_DETERMINED,
            )
        }
    }

    /** «Не сейчас»: лист закрыт, советы и новости не трогаются (как StoredPushService). */
    override fun decline() {
        calls += "decline"
        mutableState.update { it.copy(isPresented = false) }
    }

    /** Выключатель «Советы и новости». */
    override fun setTips(enabled: Boolean) {
        calls += "setTips($enabled)"
        mutableState.update { it.copy(marketing = enabled) }
    }

    /** Просьба системного запроса, если система ещё не спрашивала. */
    override fun requestPermission() {
        calls += "requestPermission"
        mutableState.update { it.copy(requestsPermission = it.permission == PushPermission.NOT_DETERMINED) }
    }

    /** Просьба погашена. */
    override fun permissionRequestHandled() {
        calls += "permissionRequestHandled"
        mutableState.update { it.copy(requestsPermission = false) }
    }

    /** Ответ системы. */
    override fun permissionAnswered(granted: Boolean) {
        calls += "permissionAnswered($granted)"
        mutableState.update {
            it.copy(permission = if (granted) PushPermission.GRANTED else PushPermission.DENIED)
        }
    }
}
