/*
 * MessagesParts.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: собирает зависимости сервиса сообщений в одно значение: история, сервер, вложения, локальные данные,
 * окружение, аналитика и часы.
 * Зачем: у классов сообщений общий набор зависимостей; один параметр вместо девяти держит конструкторы в пределах
 * detekt и делает тестовую сборку короткой.
 * Связи: создают ServicesGraph и тесты; читает MessagesCore.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.util.WallClock

/**
 * Зависимости сервиса сообщений.
 *
 * @property store история на телефоне.
 * @property backend маршруты сообщений.
 * @property attachments маршруты вложений.
 * @property prefs локальные данные чатов.
 * @property env окружение: языки, сеть, контакты.
 * @property wallClock календарные часы: время своих сообщений.
 */
internal class MessagesParts(
    val store: MessagesStore,
    val backend: MessagesBackend,
    val attachments: AttachmentsBackend,
    val prefs: ChatPreferences,
    val env: MessagesEnvironment,
    val wallClock: WallClock,
)
