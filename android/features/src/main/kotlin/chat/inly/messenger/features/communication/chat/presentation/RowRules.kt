/*
 * RowRules.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: что можно сделать с сообщением: ответить, изменить, удалить у всех, повторить, отреагировать,
 * пожаловаться на чужое в группе.
 * Зачем: ChatRowBuilder собирается из небольших функций (предел сложности detekt), а их общие данные — отдельные типы.
 * Связи: пользуется ChatRowBuilder.
 */

package chat.inly.messenger.features.communication.chat.presentation

/**
 * Правила «что можно».
 *
 * @property canReply можно ответить цитатой.
 * @property canEdit можно изменить.
 * @property canDeleteForEveryone можно удалить у всех.
 * @property canRetry можно повторить отправку.
 * @property canReact можно поставить реакцию, переслать и закрепить.
 * @property canReport можно пожаловаться: чужое сообщение группы.
 */
internal class RowRules(
    val canReply: Boolean = false,
    val canEdit: Boolean = false,
    val canDeleteForEveryone: Boolean = false,
    val canRetry: Boolean = false,
    val canReact: Boolean = false,
    val canReport: Boolean = false,
)
