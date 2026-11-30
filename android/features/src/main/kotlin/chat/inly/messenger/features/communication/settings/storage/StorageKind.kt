/*
 * StorageKind.kt
 * Inly Android · Настройки · Данные и хранилище · Модель
 *
 * Что делает: перечисляет виды файлов, для которых задаётся правило автозагрузки: фото, видео, документы.
 * Зачем: одно намерение ViewModel на три строки выбора (лимит методов класса, detekt `TooManyFunctions`);
 * голосовые сообщения загружаются всегда и в списке не показаны.
 * Связи: читают StorageViewModel и StorageScreen.
 */

package chat.inly.messenger.features.communication.settings.storage

/** Вид файлов с правилом автозагрузки. */
public enum class StorageKind {
    /** Фото. */
    PHOTOS,

    /** Видео. */
    VIDEOS,

    /** Документы. */
    DOCUMENTS,
}
