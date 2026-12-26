/*
 * AppearanceSettings.kt
 * Inly Android · Services · Настройки
 *
 * Что делает: описывает выбор темы оформления как поток значений и команду записи.
 * Зачем: раздел «Оформление» Настроек меняет тему, а корень приложения перекрашивает всё сразу — без перезапуска.
 * Связи: реализация — StoredAppearanceSettings; читают MainActivity и SettingsViewModel. Аналог на iOS —
 * `AppSettings.appearance`.
 */

package chat.inly.messenger.services.settings

import kotlinx.coroutines.flow.StateFlow

/** Выбор темы оформления. */
public interface AppearanceSettings {
    /** Текущий вариант; до чтения с диска — «как в системе». */
    public val appearance: StateFlow<AppAppearance>

    /** Запоминает вариант [value]: поток показывает его сразу, запись на диск идёт в фоне. */
    public fun setAppearance(value: AppAppearance)

    /** Режим чтения (C-0126); до чтения с диска — обычный вид. */
    public val reading: StateFlow<ReadingSettings>

    /** Запоминает режим чтения [value]. */
    public fun setReading(value: ReadingSettings)
}
