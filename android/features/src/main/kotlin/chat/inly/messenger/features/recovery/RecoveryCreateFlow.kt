/*
 * RecoveryCreateFlow.kt
 * Inly Android · Резервная фраза · Поток создания
 *
 * Что делает: ведёт создание резервной фразы: пояснение, 12 слов из `newPhrase()`, проверка трёх случайных слов и
 * включение `enable(words)`; слова живут только в состоянии потока и стираются при закрытии.
 * Зачем: один и тот же поток открывается из Настроек и после восстановления учётной записи (C-0050, ADR-069),
 * поэтому он не ViewModel, а общая часть двух ViewModel со своей областью корутин.
 * Связи: RecoveryService (:services), RecoveryCreateState; показывают RecoverySettingsSection и
 * RecoveryRestoreScreen через RecoveryCreateDialog. Аналог на iOS — RecoveryCreateModel.swift.
 */

package chat.inly.messenger.features.recovery

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.recovery.RecoveryPhrase
import chat.inly.messenger.services.recovery.RecoveryService
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Поток создания фразы.
 *
 * @property recovery резервная фраза телефона: новые слова и включение.
 * @property scope область корутин своего ViewModel: включение переживает уход с шага, но не уход экрана.
 * @property random выбор номеров слов для проверки; в тестах подменяется.
 */
public class RecoveryCreateFlow(
    private val recovery: RecoveryService,
    private val scope: CoroutineScope,
    private val random: Random = Random.Default,
) {
    /** Изменяемое состояние; `null` — поток закрыт, слов в памяти нет. */
    private val _state = MutableStateFlow<RecoveryCreateState?>(null)

    /** Состояние потока; `null` — поток закрыт. */
    public val state: StateFlow<RecoveryCreateState?> = _state.asStateFlow()

    /** «Создать фразу»: новые 12 слов и пояснение. */
    public fun start() {
        // Новые слова фразы: на сервер уйдёт только их проверка после шага «проверка».
        val words = recovery.newPhrase().toImmutableList()
        _state.value = RecoveryCreateState(words = words)
    }

    /** Пояснение прочитано: показываем слова. */
    public fun onIntroDone() {
        _state.update { it?.copy(step = RecoveryCreateStep.WORDS) }
    }

    /** Слова записаны: переходим к проверке трёх случайных номеров. */
    public fun onWordsDone() {
        _state.update {
            it?.copy(
                step = RecoveryCreateStep.CHECK,
                checkNumbers = randomNumbers(),
                answers = List(CHECK_WORDS) { "" }.toImmutableList(),
                wrongAnswer = null,
                message = null,
            )
        }
    }

    /** Слово [answer] введено в ответ [index] проверки. */
    public fun onAnswer(index: Int, answer: String) {
        _state.update { state ->
            if (state == null || index !in state.answers.indices) return@update state
            // Ответы проверки с заменённым словом: словарь фразы — только строчными.
            val answers = state.answers.toMutableList()
            answers[index] = answer.trim().lowercase()
            state.copy(answers = answers.toImmutableList(), wrongAnswer = null, message = null)
        }
    }

    /** «Проверить»: верные слова включают фразу, неверное — сообщение и повтор. */
    public fun onVerify() {
        // Открытый поток и его текущий шаг.
        val state = _state.value ?: return
        if (state.busy) return
        // Номер первого неверного ответа; `null` — все три слова совпали.
        val wrong = wrongAnswer(state)
        if (wrong != null) {
            _state.value = state.copy(
                wrongAnswer = wrong,
                message = UiText.Res(R.string.recovery_create_check_error),
            )
            return
        }
        enable(state)
    }

    /** «Отмена» и закрытие экрана: слова стёрты. */
    public fun dismiss() {
        _state.value = null
    }

    /** Включает фразу [state] на сервере. */
    private fun enable(state: RecoveryCreateState) {
        _state.value = state.copy(busy = true, wrongAnswer = null, message = null)
        scope.launch {
            when (val result = recovery.enable(state.words)) {
                is BackendResult.Success -> _state.update { it?.copy(step = RecoveryCreateStep.DONE, busy = false) }
                is BackendResult.Failure ->
                    _state.update { it?.copy(busy = false, message = result.error.recoveryReason()) }
            }
        }
    }

    /** Номер первого ответа, не совпавшего со словом фразы; `null` — все верны. */
    private fun wrongAnswer(state: RecoveryCreateState): Int? = state.answers.indices.firstOrNull { index ->
        // Номер слова фразы (с 1) для этого ответа и само слово фразы.
        val number = state.checkNumbers.getOrNull(index) ?: return@firstOrNull true
        state.answers[index] != state.words.getOrNull(number - 1)
    }

    /** Три разных номера слов (с 1) для проверки. */
    private fun randomNumbers(): ImmutableList<Int> =
        (1..RecoveryPhrase.WORD_COUNT).shuffled(random).take(CHECK_WORDS).toImmutableList()

    /** Постоянные. */
    private companion object {
        /** Сколько слов человек вводит на проверке. */
        const val CHECK_WORDS = 3
    }
}
