/*
 * FakePushTaps.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: записывает касания пушей и держит место перехода в памяти.
 * Зачем: корень приложения проверяется без сервера и аналитики: тест задаёт место и видит, что корень его погасил.
 * Связи: подменяет PushTaps; боевая реализация — BackendPushTaps.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.push.PushLink
import chat.inly.messenger.services.push.PushTap
import chat.inly.messenger.services.push.PushTaps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Касания пушей в памяти. */
public class FakePushTaps : PushTaps {
    /** Изменяемое место перехода; тест может задать его напрямую. */
    public val mutableLink: MutableStateFlow<PushLink?> = MutableStateFlow(null)

    /** Место, куда надо перейти. */
    override val link: StateFlow<PushLink?> = mutableLink

    /** Касания по порядку. */
    public val taps: MutableList<PushTap> = mutableListOf()

    /** Записывает касание; место — в [link]. */
    override fun opened(tap: PushTap) {
        taps += tap
        tap.link?.let { mutableLink.value = it }
    }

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
