/*
 * InviteField.kt
 * Inly Android · Общение · Модель
 *
 * Что делает: перечисляет текстовые поля экрана «Добавить контакт»: своё имя и код, введённый руками.
 * Зачем: один намерение-метод ViewModel на оба поля (лимит методов класса, detekt `TooManyFunctions`).
 * Связи: аргумент InviteViewModel.onTextChange; поля рисуют InviteNameStep и InviteScanView.
 */

package chat.inly.messenger.features.communication.invite

/** Текстовое поле экрана приглашения. */
public enum class InviteField {
    /** Своё имя («Ваше имя»). */
    NAME,

    /** Код приглашения «XXXX-XXXX», введённый руками. */
    MANUAL_CODE,
}
