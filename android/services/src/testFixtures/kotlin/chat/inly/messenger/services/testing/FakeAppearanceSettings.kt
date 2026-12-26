/*
 * FakeAppearanceSettings.kt
 * Inly Android · Services · Общие фейки для тестов
 *
 * Что делает: держит тему оформления в памяти.
 * Зачем: ViewModel Настроек и корень приложения проверяются без диска.
 * Связи: реализует AppearanceSettings; боевая реализация — StoredAppearanceSettings.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.AppearanceSettings
import chat.inly.messenger.services.settings.ReadingSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Тема оформления в памяти.
 *
 * @param initial тема в начале теста.
 */
public class FakeAppearanceSettings(initial: AppAppearance = AppAppearance.SYSTEM) : AppearanceSettings {
    /** Текущая тема, изменяемая тестом. */
    public val mutableAppearance: MutableStateFlow<AppAppearance> = MutableStateFlow(initial)

    /** Текущая тема. */
    override val appearance: StateFlow<AppAppearance> = mutableAppearance

    /** Меняет тему. */
    override fun setAppearance(value: AppAppearance) {
        mutableAppearance.value = value
    }

    /** Режим чтения. */
    override val reading: MutableStateFlow<ReadingSettings> = MutableStateFlow(ReadingSettings())

    /** Меняет режим чтения. */
    override fun setReading(value: ReadingSettings) {
        reading.value = value
    }
}
