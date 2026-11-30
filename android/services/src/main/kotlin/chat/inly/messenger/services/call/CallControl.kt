/*
 * CallControl.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: перечисляет управление идущим звонком: микрофон, удержание (входящий сотовый), выбор звука.
 * Зачем: одно намерение на все кнопки панели звонка и события системы (лимит методов интерфейса, detekt
 * `TooManyFunctions`).
 * Связи: принимает CallService.perform; создают CallViewModel и системная часть звонка (:app).
 */

package chat.inly.messenger.services.call

/** Управление идущим звонком. */
public sealed interface CallControl {
    /**
     * Микрофон выключен или включён: звук в реле не уходит, собеседник видит «Звук выкл.».
     *
     * @property muted микрофон выключен.
     */
    public data class Mute(val muted: Boolean) : CallControl

    /**
     * Удержание: система поставила звонок на паузу (входящий сотовый) или сняла; собеседник слышит паузу.
     *
     * @property onHold звонок на удержании.
     */
    public data class Hold(val onHold: Boolean) : CallControl

    /** «Продолжить» после удержания: звук возвращается, собеседнику уходит `resume`. */
    public data object ResumeFromHold : CallControl

    /**
     * Моя камера: включить или выключить (разрешение камеры экран уже получил).
     *
     * @property on камера включена.
     */
    public data class Camera(val on: Boolean) : CallControl

    /** Переключить фронтальную и основную камеру. */
    public data object SwitchCamera : CallControl

    /** Камеру не разрешили: экран предложит «Открыть настройки». */
    public data object CameraDenied : CallControl

    /**
     * Приложение ушло в фон или вернулось: камера в фоне выключается (звонок идёт), при возвращении включается.
     *
     * @property foreground экран звонка на виду.
     */
    public data class AppForeground(val foreground: Boolean) : CallControl

    /**
     * Выбор звука в меню «Звук».
     *
     * @property route куда играть.
     */
    public data class SelectRoute(val route: CallRoute) : CallControl
}
