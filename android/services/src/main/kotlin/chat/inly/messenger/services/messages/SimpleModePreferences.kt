/*
 * SimpleModePreferences.kt
 * Inly Android · Services · Простой режим
 *
 * Что делает: описывает две настройки домашней страницы чатов.
 * Зачем: отделить выбор близких от закрепов и от переписки.
 * Связи: ChatPreferences, StoredSimpleModePreferences.
 */

package chat.inly.messenger.services.messages

/** Локальный выбор режима и избранного для Android и десктопа. */
public interface SimpleModePreferences {
    /** Включает или выключает простой режим на этом устройстве, сохраняя выбор. */
    public fun setSimpleMode(enabled: Boolean)

    /** Добавляет чат [contactId] в конец избранного или убирает его, не затрагивая закрепы. */
    public fun setFavorite(contactId: String, favorite: Boolean)
}
