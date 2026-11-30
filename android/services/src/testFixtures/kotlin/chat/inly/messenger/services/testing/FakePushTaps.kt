/*
 * FakePushTaps.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: записывает ссылки приложения и держит место перехода в памяти.
 * Зачем: корень приложения проверяется без перехода: тест задаёт место и видит, что корень его погасил.
 * Связи: подменяет PushTaps; боевая реализация — BackendPushTaps.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.push.PushLink
import chat.inly.messenger.services.push.PushTaps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Переходы по ссылке приложения в памяти. */
public class FakePushTaps : PushTaps {
    /** Изменяемое место перехода; тест может задать его напрямую. */
    public val mutableLink: MutableStateFlow<PushLink?> = MutableStateFlow(null)

    /** Место, куда надо перейти. */
    override val link: StateFlow<PushLink?> = mutableLink

    /** Ссылки приложения по порядку. */
    public val links: MutableList<PushLink> = mutableListOf()

    /** Записывает ссылку; место — в [link]. */
    override fun openLink(link: PushLink) {
        links += link
        mutableLink.value = link
    }

    /** Место погашено. */
    override fun linkHandled() {
        mutableLink.value = null
    }
}
