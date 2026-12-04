/*
 * RecoveryCreateFlowTest.kt
 * Inly Android · Тесты · Резервная фраза
 *
 * Что делает: проверяет поток создания фразы: неверное слово на проверке не включает фразу, три верных включают её
 * всеми 12 словами, закрытие стирает слова.
 * Зачем: на сервер должна уходить только проверенная человеком фраза (C-0050, ADR-069).
 * Связи: RecoveryCreateFlow, FakeRecovery, RecoveryPhrase (:services).
 */

package chat.inly.messenger.features.recovery

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты потока создания фразы. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryCreateFlowTest {
    /** Неверное слово на проверке: сообщение, повтор и никакого включения. */
    @Test
    fun wrongWordDoesNotEnable() = runTest {
        // Дано: поток дошёл до проверки трёх слов.
        val recovery = FakeRecovery()
        val flow = openCheckStep(recovery, this)
        // Слова фразы и номера, которые проверяются.
        val state = flow.state.value
        assertNotNull(state)
        // Слова новой фразы.
        val words = state?.words.orEmpty()
        // Номера слов, которые человек вводит на проверке.
        val numbers = state?.checkNumbers.orEmpty()

        // Когда: первое слово введено неверно, остальные верно.
        flow.onAnswer(0, wrongWordFor(words, numbers[0]))
        flow.onAnswer(1, wordAt(words, numbers[1]))
        flow.onAnswer(2, wordAt(words, numbers[2]))
        flow.onVerify()
        advanceUntilIdle()

        // Тогда: фраза не включена, подсвечен первый ответ, шаг проверки остался.
        assertNull(recovery.enabledWords)
        assertEquals(0, flow.state.value?.wrongAnswer ?: NOTHING)
        assertNotNull(flow.state.value?.message)
        assertEquals(RecoveryCreateStep.CHECK, flow.state.value?.step)
    }

    /** Три верных слова: фраза включена всеми 12 словами, шаг «Готово». */
    @Test
    fun rightWordsEnableWholePhrase() = runTest {
        // Дано: поток дошёл до проверки, слова фразы известны.
        val recovery = FakeRecovery()
        val flow = openCheckStep(recovery, this)
        // Слова фразы и номера, которые проверяются.
        val state = flow.state.value
        val words = state?.words.orEmpty()
        val numbers = state?.checkNumbers.orEmpty()

        // Когда: все три слова введены верно.
        numbers.forEachIndexed { index, number -> flow.onAnswer(index, wordAt(words, number)) }
        flow.onVerify()
        advanceUntilIdle()

        // Тогда: включена вся фраза целиком, шаг «Готово».
        assertEquals(words, recovery.enabledWords)
        assertEquals(RecoveryCreateStep.DONE, flow.state.value?.step)
        assertNull(flow.state.value?.message)
    }

    /** Закрытие потока: слов в памяти не остаётся. */
    @Test
    fun dismissClearsWords() = runTest {
        // Дано: поток с новыми словами.
        val flow = RecoveryCreateFlow(FakeRecovery(), this)
        flow.start()
        assertTrue(flow.state.value?.words?.isNotEmpty() == true)

        // Когда: поток закрыт.
        flow.dismiss()

        // Тогда: слов нет.
        assertNull(flow.state.value)
    }

    /** Поток на шаге проверки: слова новые, номера случайные. */
    private fun openCheckStep(recovery: FakeRecovery, scope: CoroutineScope): RecoveryCreateFlow {
        // Поток в области теста: включение фразы живёт в ней.
        val flow = RecoveryCreateFlow(recovery, scope)
        flow.start()
        flow.onIntroDone()
        flow.onWordsDone()
        return flow
    }

    /** Слово фразы под номером [number] (с 1). */
    private fun wordAt(words: List<String>, number: Int): String = words[number - 1]

    /** Слово словаря, которого нет на месте проверяемого. */
    private fun wrongWordFor(words: List<String>, number: Int): String =
        if (wordAt(words, number) == WRONG_WORD) OTHER_WRONG_WORD else WRONG_WORD

    /** Постоянные. */
    private companion object {
        /** Слово словаря BIP39 для неверного ответа. */
        const val WRONG_WORD = "abandon"

        /** Второе слово словаря — на случай, если проверяется «abandon». */
        const val OTHER_WRONG_WORD = "ability"

        /** Значение «номера нет» для сравнения. */
        const val NOTHING = -1
    }
}
