/*
 * CallTarget.kt
 * Inly Android · Models · Звонки
 *
 * Что делает: описывает, кому звонит этот телефон: контакту или по ссылке.
 * Зачем: поле `to` тела `POST /v1/calls` и заголовок экрана звонка зависят от адресата.
 * Связи: часть CallRequest; читают HttpCallBackend и CallViewModel. Аналог на iOS — CallRequest.Target.
 */

package chat.inly.messenger.models.call

/** Адресат исходящего звонка. */
public sealed interface CallTarget {
    /**
     * Контакт Сова.
     *
     * @property id строка контакта на сервере.
     */
    public data class Contact(val id: String) : CallTarget

    /**
     * Звонок по ссылке.
     *
     * @property code код прежней ссылки, чтобы перезвонить по ней; `null` — новая ссылка.
     */
    public data class Link(val code: String? = null) : CallTarget
}
