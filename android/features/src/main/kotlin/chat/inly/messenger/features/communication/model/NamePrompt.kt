/*
 * NamePrompt.kt
 * Inly Android · Общение · Модель
 *
 * Что делает: описывает вопрос «Как записать?» после добавления контакта: чей контакт и какое имя предложить.
 * Зачем: имя контакта хранит только телефон; предложение — имя, под которым пригласивший представился (приходит один
 * раз, `from_label`).
 * Связи: поле состояния InviteViewModel, IncomingLinkViewModel и ContactViewModel («Переименовать»).
 */

package chat.inly.messenger.features.communication.model

import androidx.compose.runtime.Immutable

/**
 * Вопрос «Как записать?».
 *
 * @property contactId контакт, которому дают имя.
 * @property suggestion предложенное имя; пустое — поле пустое.
 */
@Immutable
public data class NamePrompt(val contactId: String, val suggestion: String)
