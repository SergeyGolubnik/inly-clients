/*
 * PhoneContactActions.kt
 * Inly Android · Features · Контакт
 *
 * Что делает: намерения строки «Сохранить в контакты» карточки контакта (C-0018).
 * Зачем: запись в Контакты телефона и право на них живут в :app (PhoneContacts, ADR-042); карточке нужны только
 * состояние и лямбды. Право на контакты спрашивается внутри [onSaveNew] / [onSaveToExisting], не раньше.
 * Связи: ContactScreen, ContactActions (рисуют), ContactSheetsFactory в :app (собирает).
 */

package chat.inly.messenger.features.communication.contact

/**
 * Намерения строки «Сохранить в контакты» карточки контакта (C-0018); право спрашивается внутри лямбд.
 *
 * @property isSaved контакт уже записан в телефон.
 * @property onSaveNew записать новым контактом телефона.
 * @property onSaveToExisting выбрать существующий контакт телефона и добавить к нему.
 * @property onUnlink снять связку (запись Inly пропадает из Контактов, сам контакт телефона остаётся).
 */
public data class PhoneContactActions(
    val isSaved: Boolean,
    val onSaveNew: () -> Unit,
    val onSaveToExisting: () -> Unit,
    val onUnlink: () -> Unit,
)
