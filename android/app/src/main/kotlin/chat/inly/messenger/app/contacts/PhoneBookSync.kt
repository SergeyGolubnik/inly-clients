/*
 * PhoneBookSync.kt
 * Inly Android · App · Системные контакты
 *
 * Что делает: читает имя и фото связанных карточек телефонной книги и отдаёт их «Общению»: имя заменяет метку,
 * фото показывается, если у собеседника нет своего фото в Inly.
 * Зачем: «Связка с контактом телефона» (C-0018, ADR-043) — человек видит собеседника так, как записал его в книге;
 * правки в книге подтягиваются при каждом открытии приложения. На сервер ничего не уходит.
 * Связи: PhoneContacts (чтение книги), CommunicationPreferences.setPhoneNames, AvatarService.setPhonePhotos;
 * вызывают MainActivity.onStart и PhoneContactsHost после сохранения или снятия связки.
 */

package chat.inly.messenger.app.contacts

import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Перенос имён и фото из телефонной книги в «Общение». */
class PhoneBookSync(
    private val phoneContacts: PhoneContacts,
    private val preferences: CommunicationPreferences,
    private val avatars: AvatarService,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Перечитывает связанные карточки; ошибки чтения книги — пустой результат. */
    suspend fun refresh() {
        val cards = withContext(io) { runCatching { phoneContacts.readLinked() }.getOrDefault(emptyMap()) }
        preferences.setPhoneNames(cards.mapValues { it.value.name })
        avatars.setPhonePhotos(
            cards.mapNotNull { (id, card) ->
                card.photo?.let { id to AvatarPhoto(key = "phone:$id:${it.contentHashCode()}", jpeg = it) }
            }.toMap(),
        )
    }
}
