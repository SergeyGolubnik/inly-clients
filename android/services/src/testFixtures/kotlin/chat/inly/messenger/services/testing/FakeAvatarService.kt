/*
 * FakeAvatarService.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: держит фото профиля в памяти: своё и фото контактов; записывает, что у него просили.
 * Зачем: ViewModel профиля, чатов и контакта проверяются без сети и файлов.
 * Связи: реализует AvatarService; боевая реализация — BackendAvatarService.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.communication.AvatarService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Фото профиля в памяти. */
public class FakeAvatarService : AvatarService {
    /** Своё фото, изменяемое тестом. */
    public val mutablePhoto: MutableStateFlow<AvatarPhoto?> = MutableStateFlow(null)

    /** Занятость, изменяемая тестом. */
    public val mutableBusy: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** Фото контактов по id; тест кладёт сюда готовые. */
    public val contactPhotos: MutableMap<String, AvatarPhoto> = mutableMapOf()

    /** Следующая загрузка и удаление фото заканчиваются отказом. */
    public var fails: Boolean = false

    /** Сколько раз просили сверку своего фото. */
    public var refreshCount: Int = 0

    /** Байты, которые прислал экран при выборе фото. */
    public var lastSource: ByteArray? = null

    /** Своё фото. */
    override val myPhoto: StateFlow<AvatarPhoto?> = mutablePhoto

    /** Занятость. */
    override val isBusy: StateFlow<Boolean> = mutableBusy

    /** Выбор фото: при успехе фото появляется. */
    override suspend fun setMyPhoto(source: ByteArray): Boolean {
        lastSource = source
        if (fails) return false
        mutablePhoto.value = AvatarPhoto(key = "me:${source.contentHashCode()}", jpeg = source)
        return true
    }

    /** Удаление фото. */
    override suspend fun removeMyPhoto(): Boolean {
        if (fails) return false
        mutablePhoto.value = null
        return true
    }

    /** Сверка своего фото. */
    override suspend fun refreshMine() {
        refreshCount += 1
    }

    /** Фото контакта из заготовленных. */
    override suspend fun contactPhoto(contact: Contact): AvatarPhoto? = contactPhotos[contact.id]

    /** Стирание локальных фото. */
    override suspend fun clearLocal() {
        mutablePhoto.value = null
        contactPhotos.clear()
    }

    /** Фото из телефонной книги, переданные сервису. */
    public var phonePhotos: Map<String, AvatarPhoto> = emptyMap()
        private set

    /** Запоминает фото из телефонной книги. */
    override fun setPhonePhotos(photos: Map<String, AvatarPhoto>) {
        phonePhotos = photos
    }
}
