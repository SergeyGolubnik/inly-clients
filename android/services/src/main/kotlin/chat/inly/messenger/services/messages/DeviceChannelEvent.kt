/*
 * DeviceChannelEvent.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: кадры, которые канал устройства `/v1/ws` присылает с сервера: подключение с курсором и присутствием,
 * «забери ленту», «печатает…», изменение присутствия, смена фото профиля собеседника.
 * Зачем: сервис сообщений реагирует на события, а не на JSON; разбор отдельно проверяется тестом.
 * Связи: создаёт DeviceChannelParser; принимает BackendMessagesService; аналог на iOS — DeviceChannelEvent.swift.
 */

package chat.inly.messenger.services.messages

/** Кадр канала устройства. */
internal sealed interface DeviceChannelEvent {
    /**
     * Подключено.
     *
     * @property seq курсор ленты сервера.
     * @property presence «в сети» контактов по id контакта.
     */
    data class Hello(val seq: Long, val presence: Map<String, PeerPresence>) : DeviceChannelEvent

    /**
     * На сервере есть новое в ленте.
     *
     * @property seq курсор ленты.
     */
    data class Sync(val seq: Long) : DeviceChannelEvent

    /**
     * Контакт печатает или перестал.
     *
     * @property contactId контакт.
     * @property on печатает сейчас.
     */
    data class Typing(val contactId: String, val on: Boolean) : DeviceChannelEvent

    /**
     * «В сети» контакта изменилось.
     *
     * @property contactId контакт.
     * @property presence новое присутствие.
     */
    data class Presence(val contactId: String, val presence: PeerPresence) : DeviceChannelEvent

    /**
     * Фото профиля контакта сменилось.
     *
     * @property contactId контакт.
     * @property avatarVersion новая версия; `null` — фото удалено.
     */
    data class Profile(val contactId: String, val avatarVersion: Int?) : DeviceChannelEvent

    /**
     * Входящий звонок через канал (protocol/ws/device.json, ServerCall; C-0027): нужен десктопу без пушей,
     * мобильные получают тот же звонок пушем и кадр не обрабатывают (MessagesEnvironment.onCall по умолчанию пуст).
     *
     * @property callId id звонка.
     * @property contactId моя строка контакта звонящего или null.
     * @property video видеозвонок.
     */
    data class Call(val callId: String, val contactId: String?, val video: Boolean) : DeviceChannelEvent

    /**
     * Устройство привязано к учётной записи (C-0040, ADR-055): десктопу — перед закрытием 4011,
     * телефону — новое в списке.
     *
     * @property deviceId привязанное устройство.
     */
    data class DeviceLinked(val deviceId: String) : DeviceChannelEvent

    /**
     * Устройство отвязано: отвязанному — вернуться к QR, остальным — обновить список.
     *
     * @property deviceId отвязанное устройство.
     */
    data class DeviceUnlinked(val deviceId: String) : DeviceChannelEvent

    /**
     * Входящий принят на другом устройстве учётной записи: погасить звонок здесь.
     *
     * @property callId id звонка.
     */
    data class CallAnsweredElsewhere(val callId: String) : DeviceChannelEvent

    /**
     * Метки контактов от телефона этому устройству, зашифрованные его ключом.
     *
     * @property box шифротекст.
     * @property keyBox ключ меток учётной записи (C-0042) тем же шифром — им десктоп шифрует
     * свои метки; у старых телефонов нет.
     */
    data class LabelsSync(val box: LabelsBox, val keyBox: LabelsBox? = null) : DeviceChannelEvent

    /**
     * Привязанное устройство в сети и просит метки (телефону).
     *
     * @property fromDeviceId кто просит.
     */
    data class LabelsRequest(val fromDeviceId: String) : DeviceChannelEvent

    /**
     * Метка контакта, данная на привязанном устройстве (C-0042, ADR-056): телефону — применить и разослать метки.
     *
     * @property fromDeviceId привязанное устройство.
     * @property box AES-GCM ключом меток: iv и ct, base64url.
     */
    data class LabelsSet(val fromDeviceId: String, val iv: String, val ct: String) : DeviceChannelEvent

    /**
     * Привязанное устройство просит историю (телефону): собрать и загрузить пакет.
     *
     * @property fromDeviceId кто просит.
     */
    data class HistoryRequest(val fromDeviceId: String) : DeviceChannelEvent

    /**
     * Пакет истории для этого устройства загружен (привязанному).
     *
     * @property id id пакета.
     * @property size размер шифротекста, байт.
     * @property parts частей.
     * @property box ключ пакета, ECIES ключом этого устройства.
     */
    data class HistoryReady(val id: String, val size: Long, val parts: Int, val box: LabelsBox) : DeviceChannelEvent

    /**
     * Привязанное устройство просит снимок фото из книги (телефону, C-0043).
     *
     * @property fromDeviceId кто просит.
     */
    data class PhotosRequest(val fromDeviceId: String) : DeviceChannelEvent

    /** Снимок фото из книги для этого устройства загружен (привязанному, C-0043); поля — как у [HistoryReady]. */
    data class PhotosReady(val id: String, val size: Long, val parts: Int, val box: LabelsBox) : DeviceChannelEvent

    /** Контакты учётной записи изменились (C-0042): перечитать список. */
    data object ContactsChanged : DeviceChannelEvent

    /**
     * Ключи шифрования собеседника [contactId] (или моих устройств — `null`) сменились (C-0049): связки заново.
     *
     * @property contactId моя строка контакта; `null` — мои устройства.
     */
    data class KeysChanged(val contactId: String?) : DeviceChannelEvent

    /** Группа [groupId] изменилась (C-0051): состав, роли, название, ссылка, заявки или жалобы. */
    data class GroupChanged(val groupId: String) : DeviceChannelEvent

    /** Групповой звонок группы начался или сменился состав (C-0071, кадр `group_call`). */
    data class GroupCall(val call: chat.inly.messenger.services.groupcall.GroupCallInfo) : DeviceChannelEvent

    /** Групповой звонок [callId] группы [groupId] закончился (кадр `group_call_ended`). */
    data class GroupCallEnded(val groupId: String, val callId: String) : DeviceChannelEvent

    /** Посты канала [groupId] изменились (C-0073, кадр `channel_post`): забрать ленту с курсора. */
    data class ChannelPost(val groupId: String) : DeviceChannelEvent

    /** Кому-то в канале [groupId] нужен ключ (C-0073, кадр `channel_key_needed`, только авторам). */
    data class ChannelKeyNeeded(val groupId: String) : DeviceChannelEvent
}
