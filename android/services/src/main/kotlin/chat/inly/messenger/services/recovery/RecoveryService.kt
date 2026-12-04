/*
 * RecoveryService.kt
 * Inly Android · Services · Резервная фраза
 *
 * Что делает: резервная фраза телефона (C-0050, ADR-069, protocol/recovery.md): состояние, включение новой фразы после
 * проверки слов человеком, выключение и восстановление учётной записи на этом телефоне по 12 словам.
 * Зачем: экраны (Настройки → «Резервная фраза», «Восстановить по фразе» при первом входе) работают с интерфейсом,
 * тесты — с фейковым транспортом; ключи и подписи — только здесь.
 * Связи: реализация — HttpRecoveryService; ключи — RecoveryPhrase. Создаёт ServicesGraph. Аналог на iOS —
 * BackendSessionClient+Recovery.swift.
 */

package chat.inly.messenger.services.recovery

import chat.inly.messenger.services.backend.BackendResult

/** Резервная фраза. */
public interface RecoveryService {
    /** Включена ли фраза (для экрана настроек). */
    public suspend fun status(): BackendResult<RecoveryStatus>

    /** Новые 12 слов — только на экран; сервер узнает их проверку в [enable] после того, как человек их записал. */
    public fun newPhrase(): List<String> = RecoveryPhrase.generate()

    /** Включить или заменить фразу [words] (прежняя перестаёт работать). Неверная фраза — `Malformed`. */
    public suspend fun enable(words: List<String>): BackendResult<Unit>

    /** Выключить фразу. */
    public suspend fun disable(): BackendResult<Unit>

    /**
     * Восстановить учётную запись по фразе [phrase] на этом телефоне: ключ устройства меняется, прежняя учётная запись
     * телефона не удаляется (ERR-0087). Отказы: `recovery_invalid` (нет такой фразы или использована),
     * `rate_limited`, сеть. После успеха фраза погашена — предложить записать новую.
     */
    public suspend fun recover(phrase: PhraseCheck.Valid): BackendResult<Unit>
}
