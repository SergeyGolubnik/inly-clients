/*
 * AvatarService.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: описывает фото профиля: своё (выбрать, убрать, восстановить после переустановки) и фото контактов
 * (скачать один раз на версию и держать в кэше).
 * Зачем: контакты и гость по ссылке видят фото (владелец 15.10 iOS); модерации нет, поэтому фото уходит на сервер
 * только после того, как человек сам его выбрал. Это новые данные с телефона — Data safety «Фото» (play-policy).
 * Связи: реализует BackendAvatarService; пользуются профиль в Настройках, «Мой QR», список «Чатов» и карточка
 * контакта. Аналог на iOS — AvatarStore.swift.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Фото книги ещё не задавались (заглушка по умолчанию). */
private val noPhoneBookPhotos: StateFlow<Map<String, AvatarPhoto>?> = MutableStateFlow<Map<String, AvatarPhoto>?>(
    null
).asStateFlow()

/** Фото профиля. */
public interface AvatarService {
    /** Своё фото; `null` — его нет. */
    public val myPhoto: StateFlow<AvatarPhoto?>

    /** Идёт загрузка или удаление своего фото. */
    public val isBusy: StateFlow<Boolean>

    /**
     * Своё фото из выбранного файла: кадр по центру 512 × 512, JPEG до 200 КБ, затем на сервер.
     *
     * @param source байты картинки, выбранной пользователем (любой формат, который читает Android).
     * @return `true` — фото сохранено на сервере и на телефоне.
     */
    public suspend fun setMyPhoto(source: ByteArray): Boolean

    /** Убирает своё фото на сервере и на телефоне; `true` — убрано. */
    public suspend fun removeMyPhoto(): Boolean

    /** Сверяет своё фото с сервером: после переустановки возвращает его. */
    public suspend fun refreshMine()

    /**
     * Фото контакта [contact]: своё фото в Inly (скачивается один раз на версию), иначе фото из связанного контакта
     * телефонной книги; `null` — фото нет (кружок с буквами).
     */
    public suspend fun contactPhoto(contact: Contact): AvatarPhoto?

    /** Фото из телефонной книги для связанных контактов (C-0018, ADR-043): только в памяти. */
    public fun setPhonePhotos(photos: Map<String, AvatarPhoto>)

    /**
     * Последние фото из книги ([setPhonePhotos]); `null` — ещё не задавались. Телефон шлёт их снимком привязанным
     * устройствам, десктоп пересчитывает аватарки (C-0043, ADR-057).
     */
    public val phoneBookPhotos: StateFlow<Map<String, AvatarPhoto>?> get() = noPhoneBookPhotos

    /** Стирает все фото на телефоне («Удалить мои данные»). */
    public suspend fun clearLocal()
}
