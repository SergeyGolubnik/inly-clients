/*
 * PushTaps.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: контракт перехода по ссылке приложения: место (`inly://<место>` или место из касания уведомления), куда
 * вести, и его гашение после перехода.
 * Зачем: ссылка приходит интентом в MainActivity, а переход делает корень интерфейса, когда покажет вкладки; место ждёт
 * в состоянии, пока корень не погасит его (разовое событие — поле состояния, ADR-A04).
 * Связи: BackendPushTaps (боевая), PushLink; вызывает MainActivity (ссылка), читает RootViewModel (переход).
 * Аналог на iOS — AppNavigation.open.
 */

package chat.inly.messenger.services.push

import kotlinx.coroutines.flow.StateFlow

/** Переходы по ссылке приложения. */
public interface PushTaps {
    /** Место, куда надо перейти; `null` — переходить некуда или переход уже сделан. */
    public val link: StateFlow<PushLink?>

    /** Пришла ссылка `inly://<место>` или место из касания уведомления: место — в [link]. */
    public fun openLink(link: PushLink)

    /** Корень перешёл по ссылке: место погашено. */
    public fun linkHandled()
}
