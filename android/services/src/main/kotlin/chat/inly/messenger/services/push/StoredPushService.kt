/*
 * StoredPushService.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: пуши Inly на Android — лист согласия (после онбординга или при первом запуске сборки с пушами; второй
 * раз — через три дня после «Не сейчас»), согласие на советы и новости (включены по умолчанию и после «Не сейчас»;
 * выключает их только выключатель в Настройках; версия принятого текста), просьба системного разрешения (Android 13+)
 * через состояние, адрес FCM (Firebase Installation ID) и профиль устройства на сервер (при изменениях и раз в сутки).
 * Всё хранится в настройках.
 * Зачем: владелец 26.09 iOS — «пуш и на него согласие», «по умолчанию включено» (ADR-0018 iOS); владелец 04.10 —
 * советы включены по умолчанию и когда пользователь разрешил уведомления, поэтому «Не сейчас» только откладывает лист
 * (на iOS — отказ; ADR-A35). Без разрешения на уведомления приложение работает как прежде. Флаги снимков и UI-тестов
 * (`demo`, `openPaywall`, `skipOnboarding`) лист не показывают, `firstLaunch` сбрасывает ответы, как новая установка.
 * Связи: PushService, PushSystem (Android), PushBackend (сервер), PushProfile, PushTuning,
 * WallClock, StorageKeys; создаёт ServicesGraph. Аналог на iOS — PushService.swift.
 */

package chat.inly.messenger.services.push

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.DispatcherProvider
import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Пуши со сведениями в настройках.
 *
 * @property store хранилище настроек: ответы, счётчики, токен, отпечаток профиля.
 * @property system системные вызовы: разрешение, канал, токен, языки.
 * @property backend сервер пушей.
 * @property wallClock календарные часы: второй показ и суточная досылка переживают перезагрузку.
 * @property scope область приложения: запись и отправка переживают экраны.
 * @param dispatchers диспетчеры: шаги сервиса идут по одному на последовательном диспетчере.
 * @property launchOptions отладочные флаги запуска.
 */
@Suppress("TooManyFunctions") // шаги жизненного цикла листа и профиля — один сервис
internal class StoredPushService(
    private val store: DataStore<Preferences>,
    private val system: PushSystem,
    private val backend: PushBackend,
    private val wallClock: WallClock,
    private val scope: CoroutineScope,
    dispatchers: DispatcherProvider,
    private val launchOptions: LaunchOptions = LaunchOptions.NONE,
) : PushService {
    /** Изменяемое состояние; наружу — только для чтения. */
    private val _state = MutableStateFlow(PushState())

    /** Разрешение, согласие, лист и просьба системного запроса. */
    override val state: StateFlow<PushState> = _state.asStateFlow()

    /** Последовательный диспетчер: шаги начинаются в порядке вызова. */
    private val serial = dispatchers.default.limitedParallelism(1)

    /**
     * Замок шагов: шаг читает и пишет настройки и ходит в сеть с приостановками, а последовательный диспетчер на них
     * пускает следующий шаг — без замка два шага прочитали бы одно и то же и потеряли запись друг друга.
     */
    private val mutex = Mutex()

    /** Сведения с диска; `null` — ещё не читались. Меняются только под [mutex]. */
    private var saved: Saved? = null

    /** «Разрешить» ждёт ответа на системный запрос: событие согласия уйдёт с ответом. Только под [mutex]. */
    private var consentAwaitsAnswer = false

    /** Снимки магазина и UI-тесты без листа уведомлений. */
    private val sheetSuppressed: Boolean
        get() = SUPPRESSING_OPTIONS.any { launchOptions.isPresent(it) }

    /** Запуск: ответы с диска (`firstLaunch` их сбрасывает), затем разрешение, токен и профиль. */
    override fun start() {
        step {
            if (launchOptions.isPresent(LaunchOption.FIRST_LAUNCH)) save { Saved(token = it.token) }
            // «Не сейчас» прежней версии записывал отказ, а выключатель не трогали: советы снова по умолчанию.
            if (saved().marketing == false && !saved().tipsAnswered) {
                save { it.copy(marketing = null, consentVersion = null) }
                AppLog.note("пуши: советы и новости снова включены — «Не сейчас» их больше не выключает")
            }
            // Согласие с диска: нет записи — включено.
            val marketing = saved().marketing ?: true
            _state.update { it.copy(marketing = marketing) }
        }
        refresh()
    }

    /** Разрешение — сразу; адрес FCM — с недолгим ожиданием, затем профиль на сервер. */
    override fun refresh() {
        step { readPermission() }
        scope.launch {
            // Адрес FCM: без Google Play services задача может не кончиться — ждём недолго.
            val token = withTimeoutOrNull(PushTuning.TOKEN_TIMEOUT_MILLIS) { system.token() }
            mutex.withLock {
                if (token != null && token != saved().token) {
                    save { it.copy(token = token) }
                    AppLog.note("пуши: адрес FCM получен")
                }
                sync()
            }
        }
    }

    /** Первый показ листа после онбординга. */
    override fun offerAfterOnboarding() {
        step {
            if (sheetSuppressed) return@step
            // Ответы с диска.
            val current = saved()
            if (current.promptCount == 0 && !current.hasAnsweredConsent && readPermission() != PushPermission.DENIED) {
                showPrompt()
            }
        }
    }

    /** Первый показ тем, у кого онбординг был раньше; второй — через три дня после первого. */
    override fun offerIfDue(isBlocked: Boolean, onboardingSeen: Boolean) {
        step {
            if (isBlocked || sheetSuppressed || _state.value.isPresented) return@step
            // Ответы с диска.
            val current = saved()
            if (current.hasAnsweredConsent || readPermission() == PushPermission.DENIED) return@step
            // Пора ли второй показ: прошло три дня с первого.
            val secondDue = current.firstPromptAt?.let { first ->
                wallClock.nowEpochSeconds() - first >= PushTuning.SECOND_PROMPT_DELAY_SECONDS
            } ?: false
            // Пора ли показ: первый — тем, у кого онбординг был раньше; второй — через три дня; третьего нет.
            val due = when (current.promptCount) {
                0 -> onboardingSeen
                1 -> secondDue
                else -> false
            }
            if (due) showPrompt()
        }
    }

    /** Согласие; системный запрос — через корень, если система ещё не спрашивала. */
    override fun accept() {
        _state.update { it.copy(isPresented = false, marketing = true) }
        step {
            setMarketing(true)
            if (readPermission() == PushPermission.NOT_DETERMINED) {
                consentAwaitsAnswer = true
                _state.update { it.copy(requestsPermission = true) }
            } else {
                consentAnswered(authorized = _state.value.permission == PushPermission.GRANTED)
                sync(force = true)
            }
        }
    }

    /** «Не сейчас»: лист закрывается до второго показа; советы и новости не трогаются — по умолчанию включены. */
    override fun decline() {
        _state.update { it.copy(isPresented = false) }
        step {
            AppLog.note("пуши: «Не сейчас» (показ ${saved().promptCount}) — лист позже, советы и новости не тронуты")
        }
    }

    /** Выключатель «Советы и новости»: состояние — сразу, ответ — окончательный. */
    override fun setTips(enabled: Boolean) {
        _state.update { it.copy(marketing = enabled) }
        step {
            setMarketing(enabled)
            save { it.copy(tipsAnswered = true) }
            AppLog.note(if (enabled) "пуши: советы и новости включены" else "пуши: советы и новости выключены")
            if (enabled && readPermission() == PushPermission.NOT_DETERMINED) {
                _state.update { it.copy(requestsPermission = true) }
            }
            sync(force = true)
        }
    }

    /** «Включить уведомления»: системный запрос, если система ещё не спрашивала. */
    override fun requestPermission() {
        step {
            if (readPermission() == PushPermission.NOT_DETERMINED) _state.update { it.copy(requestsPermission = true) }
        }
    }

    /** Корень показал системный запрос. */
    override fun permissionRequestHandled() {
        _state.update { it.copy(requestsPermission = false) }
    }

    /** Ответ на системный запрос: отказ — на диск, событие согласия — если его ждали, профиль — на сервер. */
    override fun permissionAnswered(granted: Boolean) {
        step {
            if (!granted) save { it.copy(permissionDenied = true) }
            // Разрешение после ответа.
            val permission = readPermission()
            AppLog.note(if (granted) "пуши: уведомления разрешены" else "пуши: уведомления не разрешены")
            if (consentAwaitsAnswer) {
                consentAwaitsAnswer = false
                consentAnswered(authorized = permission == PushPermission.GRANTED)
            }
            sync(force = true)
        }
    }

    override fun resync() {
        step { sync(force = true) }
    }

    /** Шаг сервиса: по порядку вызова и под замком. */
    private fun step(block: suspend () -> Unit) {
        scope.launch(serial) { mutex.withLock { block() } }
    }

    /** Показывает лист и считает показ. */
    private suspend fun showPrompt() {
        // Номер этого показа.
        val attempt = saved().promptCount + 1
        // Время показа для паузы до второго.
        val now = wallClock.nowEpochSeconds()
        save { it.copy(promptCount = attempt, firstPromptAt = if (attempt == 1) now else it.firstPromptAt) }
        _state.update { it.copy(isPresented = true) }
        AppLog.note("пуши: лист согласия, показ $attempt")
    }

    /** Журнал согласия после ответа системы. */
    private fun consentAnswered(authorized: Boolean) {
        AppLog.note(
            "пуши: согласие на советы и новости (версия ${PushTuning.CONSENT_VERSION}), " +
                if (authorized) "уведомления разрешены" else "уведомления не разрешены",
        )
    }

    /** Запоминает согласие (с версией текста) или отказ. */
    private suspend fun setMarketing(enabled: Boolean) {
        save { it.copy(marketing = enabled, consentVersion = if (enabled) PushTuning.CONSENT_VERSION else null) }
    }

    /** Разрешение сейчас: включены — разрешено; Android 13+ без нашего отказа — можно спросить; иначе — запрещено. */
    private suspend fun readPermission(): PushPermission {
        // Разрешение по системе и по отказу, запомненному на диске.
        val permission = when {
            system.notificationsEnabled() -> PushPermission.GRANTED
            system.canRequestPermission() && !saved().permissionDenied -> PushPermission.NOT_DETERMINED
            else -> PushPermission.DENIED
        }
        _state.update { it.copy(permission = permission) }
        return permission
    }

    /** Профиль на сервер, если он изменился, устарел (сутки) или [force]; ошибка — попытка в следующий раз. */
    private suspend fun sync(force: Boolean = false) {
        // Сведения с диска и профиль сейчас.
        val current = saved()
        val profile = profile(current)
        val now = wallClock.nowEpochSeconds()
        // Профиль уходил меньше суток назад.
        val fresh = current.syncedAt?.let { now - it < PushTuning.RESYNC_INTERVAL_SECONDS } ?: false
        if (!force && fresh && profile.fingerprint == current.syncedFingerprint) return
        when (val result = backend.registerPush(profile.toRequest())) {
            is BackendResult.Success -> save { it.copy(syncedFingerprint = profile.fingerprint, syncedAt = now) }
            is BackendResult.Failure -> AppLog.note("пуши: профиль не ушёл на сервер (${result.error})")
        }
    }

    /** Профиль устройства сейчас. */
    private suspend fun profile(current: Saved): PushProfile {
        // Советы и новости: нет записи — включены.
        val marketing = current.marketing ?: true
        return PushProfile(
            token = current.token,
            authorized = readPermission() == PushPermission.GRANTED && system.newsChannelEnabled(),
            marketing = marketing,
            consentVersion = if (marketing) current.consentVersion else null,
            languages = system.languages(),
            region = system.region(),
            timeZone = system.timeZone(),
            app = system.appInfo(),
        )
    }

    /** Сведения: из памяти или с диска; ошибка чтения — как у новой установки. */
    private suspend fun saved(): Saved = saved ?: run {
        // Записи настроек.
        val prefs = try {
            store.data.first()
        } catch (error: IOException) {
            AppLog.note("пуши: настройки не прочитаны (${error.javaClass.simpleName})")
            null
        }
        Saved(
            marketing = prefs?.get(MARKETING),
            tipsAnswered = prefs?.get(TIPS_ANSWERED) ?: false,
            consentVersion = prefs?.get(CONSENT_VERSION),
            promptCount = prefs?.get(PROMPT_COUNT) ?: 0,
            firstPromptAt = prefs?.get(FIRST_PROMPT_AT),
            token = prefs?.get(TOKEN),
            syncedFingerprint = prefs?.get(SYNCED_FINGERPRINT),
            syncedAt = prefs?.get(SYNCED_AT),
            permissionDenied = prefs?.get(PERMISSION_DENIED) ?: false,
        ).also { saved = it }
    }

    /** Меняет сведения в памяти и на диске; ошибка записи — в журнал (в памяти они уже новые). */
    private suspend fun save(transform: (Saved) -> Saved) {
        // Новые сведения.
        val next = transform(saved())
        saved = next
        try {
            store.edit { prefs -> next.writeTo(prefs) }
        } catch (error: IOException) {
            AppLog.note("пуши: настройки не записаны (${error.javaClass.simpleName})")
        }
    }

    /**
     * Сведения пушей в настройках.
     *
     * @property marketing ответ про советы и новости; `null` — не отвечал (включены по умолчанию).
     * @property tipsAnswered выключатель в Настройках трогали.
     * @property consentVersion версия принятого текста; `null` — явно не соглашался.
     * @property promptCount сколько раз показан лист.
     * @property firstPromptAt когда лист показан впервые, секунды с 1970.
     * @property token последний адрес FCM (Firebase Installation ID).
     * @property syncedFingerprint отпечаток профиля, последним ушедшего на сервер.
     * @property syncedAt когда профиль ушёл на сервер, секунды с 1970.
     * @property permissionDenied системный запрос получил отказ.
     */
    private data class Saved(
        val marketing: Boolean? = null,
        val tipsAnswered: Boolean = false,
        val consentVersion: Int? = null,
        val promptCount: Int = 0,
        val firstPromptAt: Long? = null,
        val token: String? = null,
        val syncedFingerprint: String? = null,
        val syncedAt: Long? = null,
        val permissionDenied: Boolean = false,
    ) {
        /** Ответил так, что лист больше не нужен: «Разрешить» на листе или выключатель в Настройках. */
        val hasAnsweredConsent: Boolean
            get() = marketing == true || tipsAnswered

        /** Пишет сведения в настройки; пустые поля удаляются. */
        fun writeTo(prefs: MutablePreferences) {
            prefs.put(MARKETING, marketing)
            prefs[TIPS_ANSWERED] = tipsAnswered
            prefs.put(CONSENT_VERSION, consentVersion)
            prefs[PROMPT_COUNT] = promptCount
            prefs.put(FIRST_PROMPT_AT, firstPromptAt)
            prefs.put(TOKEN, token)
            prefs.put(SYNCED_FINGERPRINT, syncedFingerprint)
            prefs.put(SYNCED_AT, syncedAt)
            prefs[PERMISSION_DENIED] = permissionDenied
        }

        /** Значение [value] под ключом [key]; `null` — запись удаляется. */
        private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
            if (value == null) remove(key) else set(key, value)
        }
    }

    /** Ключи записей и флаги. */
    private companion object {
        /** Советы и новости. */
        val MARKETING = booleanPreferencesKey(StorageKeys.Settings.PUSH_MARKETING)

        /** Выключатель в Настройках трогали. */
        val TIPS_ANSWERED = booleanPreferencesKey(StorageKeys.Settings.PUSH_TIPS_ANSWERED)

        /** Версия принятого текста. */
        val CONSENT_VERSION = intPreferencesKey(StorageKeys.Settings.PUSH_CONSENT_VERSION)

        /** Показы листа. */
        val PROMPT_COUNT = intPreferencesKey(StorageKeys.Settings.PUSH_PROMPT_COUNT)

        /** Первый показ листа. */
        val FIRST_PROMPT_AT = longPreferencesKey(StorageKeys.Settings.PUSH_FIRST_PROMPT_AT)

        /** Адрес FCM. */
        val TOKEN = stringPreferencesKey(StorageKeys.Settings.PUSH_TOKEN)

        /** Отпечаток отправленного профиля. */
        val SYNCED_FINGERPRINT = stringPreferencesKey(StorageKeys.Settings.PUSH_SYNCED_FINGERPRINT)

        /** Время отправки профиля. */
        val SYNCED_AT = longPreferencesKey(StorageKeys.Settings.PUSH_SYNCED_AT)

        /** Отказ на системный запрос. */
        val PERMISSION_DENIED = booleanPreferencesKey(StorageKeys.Settings.PUSH_PERMISSION_DENIED)

        /** Флаги запуска, при которых лист не показывается: снимки магазина и UI-тесты без онбординга. */
        val SUPPRESSING_OPTIONS = listOf(LaunchOption.DEMO, LaunchOption.OPEN_PAYWALL, LaunchOption.SKIP_ONBOARDING)
    }
}
