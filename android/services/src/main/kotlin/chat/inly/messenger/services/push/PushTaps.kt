/*
 * PushTaps.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: контракт касаний пушей сервера: счёт открытия на сервере, событие аналитики и место, куда вести.
 * Зачем: касание приходит интентом в MainActivity, а переход делает корень интерфейса, когда покажет вкладки; место
 * ждёт в состоянии, пока корень не погасит его (разовое событие — поле состояния, ADR-A04).
 * Связи: BackendPushTaps (боевая), PushTap, PushLink; вызывает MainActivity (касание), читает RootViewModel (переход).
 * Аналог на iOS — PushService.handleTap и AppNavigation.open.
 */

package chat.inly.messenger.services.push

import kotlinx.coroutines.flow.StateFlow

/** Касания пушей сервера. */
public interface PushTaps {
    /** Место, куда надо перейти; `null` — переходить некуда или переход уже сделан. */
    public val link: StateFlow<PushLink?>

    /** Пользователь коснулся пуша сервера: открытие — на сервер, событие — в аналитику, место — в [link]. */
    public fun opened(tap: PushTap)

    /** Пришла ссылка `inly://<место>`: только место в [link], без отметки открытия и аналитики пуша. */
    public fun openLink(link: PushLink)

    /** Корень перешёл по ссылке: место погашено. */
    public fun linkHandled()
}
