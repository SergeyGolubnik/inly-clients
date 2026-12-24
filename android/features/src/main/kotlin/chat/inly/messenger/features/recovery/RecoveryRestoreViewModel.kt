/*
 * RecoveryRestoreViewModel.kt
 * Inly Android · Резервная фраза · ViewModel восстановления
 *
 * Что делает: ведёт восстановление учётной записи по 12 словам: проверка слов на телефоне (счёт, словарь,
 * контрольная сумма), запрос `recover`, разбор отказа и предложение записать новую фразу; на итоговом шаге —
 * возврат переписки из копии в Google Drive.
 * Зачем: C-0050, ADR-069 — неверная фраза не уходит на сервер, а отказы сервера показываются своим текстом;
 * C-0065, ADR-070 — после восстановления переписка возвращается из копии.
 * Связи: RecoveryService, ChatBackup (:services), RecoveryCreateFlow, RecoveryFailureDisplay; показывает
 * RecoveryRestoreScreen. Аналог на iOS — RecoveryRestoreViewModel.swift.
 */

package chat.inly.messenger.features.recovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.backup.GoogleConsent
import chat.inly.messenger.features.backup.GoogleWindow
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backup.ChatBackup
import chat.inly.messenger.services.recovery.PhraseCheck
import chat.inly.messenger.services.recovery.RecoveryPhrase
import chat.inly.messenger.services.recovery.RecoveryService
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel восстановления по фразе.
 *
 * @property recovery резервная фраза телефона: проверка слов и восстановление учётной записи.
 * @property backup копия переписки: итог её возврата после восстановления; `null` — копии у экрана нет.
 */
public class RecoveryRestoreViewModel(
    private val recovery: RecoveryService,
    private val backup: ChatBackup? = null,
) : ViewModel() {
    /** Поток создания новой фразы после восстановления: прежняя погашена сервером. */
    public val create: RecoveryCreateFlow = RecoveryCreateFlow(recovery, viewModelScope)

    /** Изменяемое состояние экрана. */
    private val _uiState = MutableStateFlow(RecoveryRestoreUiState())

    /** Состояние экрана. */
    public val uiState: StateFlow<RecoveryRestoreUiState> = _uiState.asStateFlow()

    init {
        // Итог возврата переписки: ядро копии меняет состояние само, экран его показывает.
        backup?.let { chatBackup ->
            viewModelScope.launch {
                chatBackup.state.collect { state -> _uiState.update { it.copy(backup = state) } }
            }
        }
    }

    /** Слово [word] введено в поле [index]; фраза, вставленная целиком, расходится по всем полям (как на iPhone). */
    public fun onWordChange(index: Int, word: String) {
        _uiState.update { state ->
            if (index !in state.words.indices) return@update state
            // Слова фразы с заменённым: сервер и словарь знают только строчные.
            val words = state.words.toMutableList()
            // Вставка из заметки или письма: слова через пробел, запятую или с новой строки.
            val parts = word.lowercase().split(' ', ',', '\n', '\t').filter { it.isNotEmpty() }
            if (parts.size >= words.size) {
                words.indices.forEach { words[it] = parts[it] }
            } else {
                words[index] = word.trim().lowercase()
            }
            state.copy(words = words.toImmutableList(), wrongField = null, message = null)
        }
    }

    /** «Восстановить»: сначала проверка на телефоне, потом запрос к серверу. */
    public fun onRestore() {
        // Текущее состояние формы.
        val state = _uiState.value
        if (state.busy || state.restored) return
        // Первое незаполненное поле: неполную фразу на сервер не шлём.
        val blank = state.words.indexOfFirst { it.isBlank() }
        if (blank >= 0) {
            _uiState.value = state.copy(message = UiText.Res(R.string.recovery_restore_fillAll), wrongField = blank)
            return
        }
        when (val check = RecoveryPhrase.check(state.words)) {
            is PhraseCheck.Valid -> recover(check)
            is PhraseCheck.WrongCount ->
                _uiState.value = state.copy(message = UiText.Res(R.string.recovery_restore_fillAll))
            is PhraseCheck.UnknownWord -> _uiState.value = state.copy(
                message = UiText.Res(R.string.recovery_restore_unknownWord, check.index + 1),
                wrongField = check.index,
            )
            PhraseCheck.BadChecksum ->
                _uiState.value = state.copy(message = UiText.Res(R.string.recovery_restore_badChecksum))
        }
    }

    /** «Записать новую» после восстановления. */
    public fun onWriteNew() {
        create.start()
    }

    /** Поток создания закрыт: слова стёрты. */
    public fun onCreateClosed() {
        create.dismiss()
    }

    /** «Выбрать аккаунт Google» на шаге возврата переписки: окно Google отдаётся экрану. */
    public fun onChooseAccount(launch: (GoogleWindow) -> Unit) {
        viewModelScope.launch { backup?.connect()?.let(launch) }
    }

    /** Ответ окна Google на шаге возврата переписки. */
    public fun onConsent(data: GoogleConsent?) {
        viewModelScope.launch { backup?.onConsent(data) }
    }

    /** Отправляет верную фразу [phrase] на сервер. */
    private fun recover(phrase: PhraseCheck.Valid) {
        _uiState.update { it.copy(busy = true, message = null, wrongField = null) }
        viewModelScope.launch {
            when (val result = recovery.recover(phrase)) {
                is BackendResult.Success -> _uiState.update {
                    // Фраза погашена сервером — слова в памяти больше не держим.
                    it.copy(busy = false, restored = true, words = RecoveryRestoreUiState().words)
                }
                is BackendResult.Failure -> _uiState.update {
                    it.copy(busy = false, message = result.error.recoveryReason())
                }
            }
        }
    }
}
