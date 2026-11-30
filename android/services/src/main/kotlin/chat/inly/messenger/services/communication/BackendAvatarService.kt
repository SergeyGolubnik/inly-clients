/*
 * BackendAvatarService.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: держит своё фото (файл + сервер) и кэш фото контактов: выбор → кадр 512 × 512 → JPEG → сервер →
 * файл; чужое фото скачивается один раз на версию (`avatar_version`).
 * Зачем: контакты видят фото друг друга без повторных загрузок; после переустановки своё фото возвращается с
 * сервера; фото контакта, который вас заблокировал или удалил данные, не показывается.
 * Связи: реализует AvatarService; пользуется AvatarBackend, AvatarFiles, AvatarEncoder. Аналог на iOS —
 * AvatarStore.swift и BackendAvatarService.swift.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Фото профиля через сервер.
 *
 * @property backend маршруты фото на сервере.
 * @property files файлы фото на телефоне.
 * @property encoder кодировщик выбранной картинки.
 * @param scope область приложения: чтение своего фото при старте.
 * @property io диспетчер ввода-вывода: кодирование картинки.
 */
internal class BackendAvatarService(
    private val backend: AvatarBackend,
    private val files: AvatarFiles,
    private val encoder: AvatarEncoder,
    scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : AvatarService {
    /** Своё фото. */
    private val _myPhoto = MutableStateFlow<AvatarPhoto?>(null)

    /** Своё фото только для чтения. */
    override val myPhoto: StateFlow<AvatarPhoto?> = _myPhoto.asStateFlow()

    /** Идёт операция со своим фото. */
    private val _isBusy = MutableStateFlow(false)

    /** Признак занятости только для чтения. */
    override val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    /** Фото контактов в памяти: id → (версия, фото). */
    private val contactCache = mutableMapOf<String, Pair<Int, AvatarPhoto>>()

    /** Фото из телефонной книги: id контакта → фото; `null` — книга ещё не читалась. */
    private val phonePhotos = MutableStateFlow<Map<String, AvatarPhoto>?>(null)

    override val phoneBookPhotos: StateFlow<Map<String, AvatarPhoto>?> = phonePhotos.asStateFlow()

    init {
        // Своё фото с диска — сразу, без сети.
        scope.launch(io) { files.readMine()?.let { jpeg -> _myPhoto.value = mine(jpeg) } }
    }

    /** Кадр, JPEG, сервер, файл; любой отказ — `false`, прежнее фото остаётся. */
    override suspend fun setMyPhoto(source: ByteArray): Boolean {
        _isBusy.value = true
        try {
            // JPEG для сервера; не картинка или не сжимается — отказ.
            val jpeg = withContext(io) { encoder.encode(source) } ?: return false
            if (backend.uploadAvatar(jpeg) is BackendResult.Failure) {
                AppLog.note("общение: фото профиля не загружено")
                return false
            }
            files.writeMine(jpeg)
            _myPhoto.value = mine(jpeg)
            AppLog.note("общение: фото профиля обновлено")
            return true
        } finally {
            _isBusy.value = false
        }
    }

    /** Удаление на сервере, затем на телефоне. */
    override suspend fun removeMyPhoto(): Boolean {
        _isBusy.value = true
        try {
            if (backend.deleteAvatar() is BackendResult.Failure) return false
            files.deleteMine()
            _myPhoto.value = null
            return true
        } finally {
            _isBusy.value = false
        }
    }

    /** Если на сервере фото есть, а на телефоне нет (переустановка) — скачивает своё. */
    override suspend fun refreshMine() {
        if (_myPhoto.value != null) return
        // Версия фото.
        val version = (backend.profileAvatarVersion() as? BackendResult.Success)?.value ?: return
        // JPEG фото.
        val jpeg = (backend.myAvatar() as? BackendResult.Success)?.value ?: return
        files.writeMine(jpeg)
        _myPhoto.value = mine(jpeg)
        AppLog.note("общение: своё фото возвращено с сервера (версия $version)")
    }

    /** Фото контакта: память → файл → сервер. */
    override suspend fun contactPhoto(contact: Contact): AvatarPhoto? {
        // У заблокированного и удалившего данные фото не показываем.
        if (contact.blocked || contact.deleted) return null
        // Своё фото в Inly; нет — фото из телефонной книги.
        val version = contact.avatarVersion ?: return phonePhotos.value?.get(contact.id)
        // Фото из памяти, если версия та же.
        val cached = contactCache[contact.id]?.takeIf { it.first == version }?.second
        return cached ?: load(contact.id, version) ?: phonePhotos.value?.get(contact.id)
    }

    override fun setPhonePhotos(photos: Map<String, AvatarPhoto>) {
        phonePhotos.value = photos
    }

    /** Фото контакта из файла или с сервера, с записью в кэш памяти; `null` — фото нет. */
    private suspend fun load(id: String, version: Int): AvatarPhoto? {
        // Файл нужной версии или скачанное с сервера.
        val jpeg = files.readContact(id, version) ?: download(id, version) ?: return null
        return AvatarPhoto(key = "$id:$version", jpeg = jpeg).also { photo -> contactCache[id] = version to photo }
    }

    /** Стирает фото на телефоне. */
    override suspend fun clearLocal() {
        files.clear()
        contactCache.clear()
        _myPhoto.value = null
    }

    /** Скачивает фото контакта и кладёт в файл; `null` — фото нет или сервер не ответил. */
    private suspend fun download(id: String, version: Int): ByteArray? {
        // JPEG фото.
        val jpeg = (backend.contactAvatar(id) as? BackendResult.Success)?.value ?: return null
        files.writeContact(id, version, jpeg)
        return jpeg
    }

    /** Своё фото по байтам: ключ по содержимому, поэтому новая картинка всегда перерисовывается. */
    private fun mine(jpeg: ByteArray): AvatarPhoto = AvatarPhoto(key = "me:${jpeg.contentHashCode()}", jpeg = jpeg)
}
