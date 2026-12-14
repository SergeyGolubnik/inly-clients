/*
 * DeviceChannelParser.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: разбирает текстовый кадр канала устройства в DeviceChannelEvent; служебный (`pong`), неизвестный и
 * неразборчивый кадры пропускает.
 * Зачем: сервер может добавить кадр — старое приложение обязано его пропустить (ADR-A11).
 * Связи: пользуется DeviceChannel; проверяет DeviceChannelTest.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.groupcall.GroupCallDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Разбор кадров канала устройства. */
internal object DeviceChannelParser {
    /** Разбор вложенного объекта звонка: лишние поля сервера — не ошибка. */
    private val LENIENT = Json { ignoreUnknownKeys = true }

    /** Событие по тексту кадра [text]; `null` — кадр не нужен приложению или не разобрать. */
    fun parse(text: String): DeviceChannelEvent? {
        // Объект кадра.
        val frame = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        // Курсор кадра.
        val seq = frame.long("seq") ?: 0L
        return deviceEvent(frame, seq) ?: contactEvent(frame)
    }

    /** Кадры устройства (C-0027, C-0040): звонок, привязка устройств, готовность к работе. */
    private fun deviceEvent(frame: JsonObject, seq: Long): DeviceChannelEvent? =
        when (frame.string("type")) {
            "hello" -> DeviceChannelEvent.Hello(seq, presenceOf(frame["presence"]))
            "sync" -> DeviceChannelEvent.Sync(seq)
            "call" -> callOf(frame)
            "device_linked" -> frame.string("device_id")?.lowercase()?.let(DeviceChannelEvent::DeviceLinked)
            "device_unlinked" -> frame.string("device_id")?.lowercase()?.let(DeviceChannelEvent::DeviceUnlinked)
            "call_answered_elsewhere" -> answeredElsewhereOf(frame)
            else -> null
        }

    /** Кадры про метки, историю и контакты (C-0042). */
    private fun contactEvent(frame: JsonObject): DeviceChannelEvent? =
        when (frame.string("type")) {
            "labels_sync" -> labelsOf(frame)
            "labels_request" -> frame.string("from_device_id")?.lowercase()?.let(DeviceChannelEvent::LabelsRequest)
            "labels_set" -> labelSetOf(frame)
            "history_request" -> frame.string("from_device_id")?.lowercase()?.let(DeviceChannelEvent::HistoryRequest)
            "history_ready" -> historyOf(frame)
            "photos_request" -> frame.string("from_device_id")?.lowercase()?.let(DeviceChannelEvent::PhotosRequest)
            "photos_ready" -> historyOf(frame)?.let { DeviceChannelEvent.PhotosReady(it.id, it.size, it.parts, it.box) }
            "contacts_changed" -> DeviceChannelEvent.ContactsChanged
            "keys_changed", "prekeys_low" -> DeviceChannelEvent.KeysChanged(frame.string("contact_id")?.lowercase())
            else -> groupEvent(frame) ?: contactFieldEvent(frame)
        }

    /**
     * Кадры групп (C-0051): group_changed и «печатает…» в группе (ключ чата — g:<id>; кто именно — member_id,
     * экран возьмёт его позже). Кадр не про группу — `null`.
     */
    private fun groupEvent(frame: JsonObject): DeviceChannelEvent? {
        val groupId = frame.string("group_id")?.lowercase() ?: return null
        return when (frame.string("type")) {
            "group_changed" -> DeviceChannelEvent.GroupChanged(groupId)
            "group_call" -> groupCallOf(frame["call"])
            "group_call_ended" ->
                frame.string("call_id")?.lowercase()?.let { DeviceChannelEvent.GroupCallEnded(groupId, it) }
            "typing" -> DeviceChannelEvent.Typing(GroupChat.key(groupId), frame.bool("on") ?: false)
            "channel_post" -> DeviceChannelEvent.ChannelPost(groupId)
            "channel_key_needed" -> DeviceChannelEvent.ChannelKeyNeeded(groupId)
            else -> null
        }
    }

    /** Кадры про один контакт: «печатает…», «в сети», смена фото; без `contact_id` и неизвестные — мимо. */
    private fun contactFieldEvent(frame: JsonObject): DeviceChannelEvent? {
        val id = frame.contact() ?: return null
        return when (frame.string("type")) {
            "typing" -> DeviceChannelEvent.Typing(id, frame.bool("on") ?: false)
            "presence" -> DeviceChannelEvent.Presence(id, presenceOf(frame))
            "profile" -> DeviceChannelEvent.Profile(id, frame.int("avatar_version"))
            else -> null
        }
    }

    /** Звонок группы из кадра `group_call` (C-0071); не разобран — мимо. */
    private fun groupCallOf(element: JsonElement?): DeviceChannelEvent.GroupCall? {
        val call = element as? JsonObject ?: return null
        return runCatching { LENIENT.decodeFromJsonElement(GroupCallDto.serializer(), call).model() }
            .getOrNull()?.let(DeviceChannelEvent::GroupCall)
    }

    /** Звонок отвечен на другом устройстве; без `call_id` — мимо. */
    private fun answeredElsewhereOf(frame: JsonObject): DeviceChannelEvent.CallAnsweredElsewhere? {
        // id звонка в нижнем регистре.
        val id = frame.string("call_id")?.lowercase() ?: return null
        return DeviceChannelEvent.CallAnsweredElsewhere(id)
    }

    /** Входящий звонок кадром канала (C-0027); без `call_id` — мимо. */
    private fun callOf(frame: JsonObject): DeviceChannelEvent.Call? {
        val id = frame.string("call_id")?.lowercase() ?: return null
        return DeviceChannelEvent.Call(id, frame.contact(), frame.bool("video") ?: false)
    }

    /** Метки от телефона: `box` с полями epk, iv, ct; без них — мимо. */
    private fun labelsOf(frame: JsonObject): DeviceChannelEvent.LabelsSync? {
        val box = boxOf(frame["box"]) ?: return null
        return DeviceChannelEvent.LabelsSync(box, boxOf(frame["key_box"]))
    }

    /** Коробка ECIES {epk, iv, ct}; неполная — `null`. */
    private fun boxOf(element: JsonElement?): LabelsBox? {
        val box = element as? JsonObject ?: return null
        val epk = box.string("epk") ?: return null
        val iv = box.string("iv") ?: return null
        val ct = box.string("ct") ?: return null
        return LabelsBox(epk, iv, ct)
    }

    /** Метка с привязанного устройства (C-0042): от кого и шифротекст. */
    private fun labelSetOf(frame: JsonObject): DeviceChannelEvent.LabelsSet? {
        val from = frame.string("from_device_id")?.lowercase() ?: return null
        val box = frame["box"] as? JsonObject ?: return null
        return DeviceChannelEvent.LabelsSet(from, box.string("iv") ?: return null, box.string("ct") ?: return null)
    }

    /** Готовый пакет истории (C-0042). */
    private fun historyOf(frame: JsonObject): DeviceChannelEvent.HistoryReady? {
        val id = frame.string("id")?.lowercase() ?: return null
        val box = boxOf(frame["box"]) ?: return null
        return DeviceChannelEvent.HistoryReady(
            id,
            frame.long("size") ?: return null,
            frame.int("parts") ?: return null,
            box
        )
    }

    /** «В сети» контактов из массива `presence` кадра `hello`. */
    private fun presenceOf(array: JsonElement?): Map<String, PeerPresence> =
        (array as? JsonArray).orEmpty().mapNotNull { entry ->
            // Запись одного контакта.
            val item = entry as? JsonObject ?: return@mapNotNull null
            item.contact()?.let { id -> id to presenceOf(item) }
        }.toMap()

    /** Присутствие из объекта с полями `online` и `last_seen_at`. */
    private fun presenceOf(item: JsonObject): PeerPresence =
        PeerPresence(online = item.bool("online") ?: false, lastSeenAt = item.long("last_seen_at"))

    /** Id контакта кадра в нижнем регистре. */
    private fun JsonObject.contact(): String? = string("contact_id")?.lowercase()

    /** Строка поля; `null` — нет поля или оно не строка. */
    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    /** Число поля; `null` — нет или не число. */
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    /** Целое поля; `null` — нет или не целое. */
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

    /** Логическое поля; `null` — нет или не логическое. */
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}
