/*
 * MessagePrivacy.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описывает приватность сообщений: «Прочитано» и «Был в сети».
 * Зачем: выключение взаимное — выключил у себя, не видишь и чужие (API.md, вопрос 26); значения читает и меняет
 * MessagePrivacyService.
 * Связи: возвращает MessagePrivacyService; рисует ChatPrivacyScreen.
 */

package chat.inly.messenger.services.messages

/**
 * Приватность сообщений.
 *
 * @property readReceipts собеседник видит «Прочитано» и вы видите его отметки.
 * @property lastSeen собеседник видит «Был в сети» и вы видите его время.
 */
public data class MessagePrivacy(val readReceipts: Boolean = true, val lastSeen: Boolean = true)
