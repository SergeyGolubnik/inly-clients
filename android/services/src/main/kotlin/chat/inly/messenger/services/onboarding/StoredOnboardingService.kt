/*
 * StoredOnboardingService.kt
 * Inly Android · Services · Онбординг
 *
 * Что делает: читает отметку «онбординг показан» из настроек (DataStore), при первом запуске открывает
 * онбординг и запоминает его прохождение.
 * Зачем: решение «показывать ли» принимается сразу после чтения отметки, поэтому корень приложения не успевает
 * показать вкладки перед онбордингом. Ключ хранения не менять — иначе онбординг покажется всем снова.
 * Связи: реализует OnboardingService; создаёт ServicesGraph; ключ — StorageKeys.Settings.ONBOARDING_SEEN; флаги
 * запуска DEMO, OPEN_PAYWALL и SKIP_ONBOARDING онбординг не показывают, FIRST_LAUNCH сбрасывает отметку.
 */

package chat.inly.messenger.services.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.DispatcherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Онбординг с отметкой в настройках.
 *
 * @property store хранилище настроек приложения.
 * @property scope область приложения: чтение и запись переживают экраны.
 * @param dispatchers диспетчеры; состояние меняется на главном потоке.
 * @property launchOptions отладочные флаги запуска.
 */
internal class StoredOnboardingService(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    dispatchers: DispatcherProvider,
    private val launchOptions: LaunchOptions,
) : OnboardingService {
    /** Изменяемое состояние; наружу отдаётся только для чтения. */
    private val _state = MutableStateFlow(OnboardingState())

    /** Показан ли онбординг раньше и открыт ли он сейчас. */
    override val state: StateFlow<OnboardingState> = _state.asStateFlow()

    /** Флаги скриншотов и UI-тестов, при которых онбординг не показывается. */
    private val skippedByLaunchOptions: Boolean
        get() = SKIPPING_OPTIONS.any { launchOptions.isPresent(it) }

    init {
        scope.launch(dispatchers.main) { load() }
    }

    /** Запоминает прохождение и закрывает онбординг. */
    override fun finish(skipped: Boolean) {
        _state.update { it.copy(isSeen = true, isPresented = false) }
        scope.launch { save() }
    }

    /** Читает отметку и решает, показывать ли онбординг при этом запуске. */
    private suspend fun load() {
        // Отметка с диска; ошибка чтения — «не показан»: лишний показ лучше пропущенного.
        val seen = try {
            if (launchOptions.isPresent(LaunchOption.FIRST_LAUNCH)) store.edit { it.remove(ONBOARDING_SEEN) }
            store.data.first()[ONBOARDING_SEEN] ?: false
        } catch (error: IOException) {
            AppLog.note("онбординг: чтение не удалось (${error.javaClass.simpleName})")
            false
        }
        _state.update { current ->
            // Онбординг могли закрыть, пока шло чтение: тогда он уже показан.
            val resolved = seen || current.isSeen == true
            current.copy(isSeen = resolved, isPresented = !resolved && !skippedByLaunchOptions)
        }
    }

    /** Записывает отметку «показан» на диск. */
    private suspend fun save() {
        try {
            store.edit { it[ONBOARDING_SEEN] = true }
        } catch (error: IOException) {
            AppLog.note("онбординг: запись не удалась (${error.javaClass.simpleName})")
        }
    }

    /** Ключи записей и флаги. */
    private companion object {
        /** Отметка «онбординг показан». */
        val ONBOARDING_SEEN = booleanPreferencesKey(StorageKeys.Settings.ONBOARDING_SEEN)

        /** Флаги запуска, при которых онбординг не показывается. */
        val SKIPPING_OPTIONS = listOf(LaunchOption.DEMO, LaunchOption.OPEN_PAYWALL, LaunchOption.SKIP_ONBOARDING)
    }
}
