/*
 * RowQuote.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: цитата ответа в строке ленты: заголовок, начало текста и id исходного сообщения.
 * Зачем: ChatRowBuilder собирается из небольших функций (предел сложности detekt), а их общие данные — отдельные типы.
 * Связи: пользуется ChatRowBuilder.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.l10n.UiText

/**
 * Цитата ответа.
 *
 * @property title кому отвечали.
 * @property text начало текста исходного сообщения.
 * @property replyToId id исходного сообщения.
 */
internal class RowQuote(val title: UiText?, val text: UiText?, val replyToId: String?)
