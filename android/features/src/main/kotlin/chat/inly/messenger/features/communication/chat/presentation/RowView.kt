/*
 * RowView.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: вид строки ленты, который зависит от экрана, а не от сообщения: закреп и подсветка.
 * Зачем: ChatRowBuilder собирается из небольших функций (предел сложности detekt), а их общие данные — отдельные типы.
 * Связи: пользуется ChatRowBuilder.
 */

package chat.inly.messenger.features.communication.chat.presentation

/**
 * Вид строки.
 *
 * @property isPinned закреплено.
 * @property highlighted подсвечено (переход из цитаты или закрепа).
 */
internal class RowView(
    val isPinned: Boolean = false,
    val highlighted: Boolean = false,
)
