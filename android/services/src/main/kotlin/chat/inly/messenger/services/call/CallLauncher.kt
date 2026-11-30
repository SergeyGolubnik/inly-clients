/*
 * CallLauncher.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: начинает звонки из экранов «Общения»: выбор из листа набора («Позвонить» контакту, «Позвонить по
 * ссылке») и «Отклонить» ссылку-звонок, открытую в приложении.
 * Зачем: заявка на звонок собирается в одном месте — выбор человека (перевод и языки), своё имя для страницы
 * собеседника (только при «Показывать моё имя»), ключ идемпотентности; экраны не знают ни про движок, ни про тело
 * запроса.
 * Связи: реализует LiveCallLauncher; пользуются CallSetupViewModel и IncomingLinkViewModel; звонок ведёт CallService.
 * Аналог на iOS — CallSetupViewModel.place.
 */

package chat.inly.messenger.services.call

/** Начало звонков из экранов «Общения». */
public interface CallLauncher {
    /** На этом телефоне возможен видеозвонок. */
    public val videoSupported: Boolean
        get() = false

    /**
     * Звонок по выбору [placement] из листа набора: контакту или по ссылке (приложение создаёт ссылку и ждёт
     * собеседника), с переводом или без.
     */
    public suspend fun place(placement: CallPlacement)

    /** «Отклонить» ссылку-звонок [callId], открытую в приложении, на которую не ответили. */
    public suspend fun declineLinkCall(callId: String)
}
