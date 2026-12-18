/*
 * MessagesEnvironment.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: собирает то, что сервису сообщений подсказывает остальное приложение: свой язык, есть ли контакт
 * в списке, включены ли сообщения на сервере, Wi‑Fi ли сейчас.
 * Зачем: сервис не знает ни контактов, ни настроек, ни сети — граф сервисов подставляет функции, а тесты — свои.
 * Связи: создаёт ServicesGraph; читают MessagesSyncer и AttachmentTransfersImpl.
 */

package chat.inly.messenger.services.messages

/**
 * Окружение сервиса сообщений.
 *
 * @property myLanguage мой язык (язык интерфейса).
 * @property knowsContact контакт есть в списке (удалённый чат возвращается новым сообщением).
 * @property onUnknownSender пришло сообщение от контакта, которого нет в списке: обновить контакты.
 * @property onProfile фото профиля контакта сменилось (id контакта, версия; `null` — удалено).
 * @property isUnmetered сеть без счётчика трафика (Wi‑Fi): от неё зависит автозагрузка видео и документов.
 * @property isAvailable сообщения включены на сервере (`features.messages`).
 * @property onCall входящий звонок кадром канала (C-0027): нужен только десктопу, мобильные получают звонок пушем.
 * @property onConnected канал открыт (кадр hello): передаём id открытой группы для сверки звонка.
 * @property onAccount кадры учётной записи (C-0040): привязка, отвязка, ответ на другом устройстве, метки.
 * @property onGroupChanged кадр group_changed (C-0051): состав, роли или название группы изменились — перечитать её.
 * @property onKeysChanged ключи шифрования собеседника (`null` — моих устройств) сменились или кончаются (C-0049).
 * @property onChannelPost кадр channel_post (C-0073): посты канала изменились — забрать ленту.
 * @property onChannelKeyNeeded кадр channel_key_needed (C-0073): раздать ключ канала, если я автор.
 * @property groupTimer таймер исчезающих группы по id (`disappear_s`, C-0068), секунды; `0` — выключен.
 */
internal class MessagesEnvironment(
    val myLanguage: () -> String,
    val knowsContact: (String) -> Boolean = { true },
    val onUnknownSender: () -> Unit = {},
    val onProfile: (String, Int?) -> Unit = { _, _ -> },
    val isUnmetered: () -> Boolean = { true },
    val isAvailable: () -> Boolean = { true },
    val onCall: (DeviceChannelEvent.Call) -> Unit = {},
    val onAccount: (DeviceChannelEvent) -> Unit = {},
    val onKeysChanged: (String?) -> Unit = {},
    val onGroupChanged: (String) -> Unit = {},
    val onConnected: (String?) -> Unit = {},
    val groupTimer: (String) -> Int = { 0 },
    val onChannelPost: (String) -> Unit = {},
    val onChannelKeyNeeded: (String) -> Unit = {},
)
