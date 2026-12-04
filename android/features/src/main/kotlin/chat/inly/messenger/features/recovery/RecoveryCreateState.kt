/*
 * RecoveryCreateState.kt
 * Inly Android · Резервная фраза · Состояние создания
 *
 * Что делает: описывает поток создания фразы: шаг, 12 слов, номера слов для проверки, ответы и сообщение.
 * Зачем: экран рисует состояние и ничего не решает сам (MVVM, .tech/conventions.md §2); слова живут только здесь и
 * стираются при закрытии потока.
 * Связи: создаёт RecoveryCreateFlow; рисует RecoveryCreateDialog. Аналог на iOS — RecoveryCreateState.swift.
 */

package chat.inly.messenger.features.recovery

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние потока создания фразы.
 *
 * @property step текущий шаг.
 * @property words 12 слов фразы; сервер узнаёт их только в `enable` после проверки.
 * @property checkNumbers номера слов (с 1), которые человек вводит на проверке.
 * @property answers введённые на проверке слова.
 * @property wrongAnswer номер ответа (с 0) с неверным словом; `null` — ошибки нет.
 * @property message сообщение под формой.
 * @property busy идёт включение фразы на сервере.
 */
@Immutable
public data class RecoveryCreateState(
    val step: RecoveryCreateStep = RecoveryCreateStep.INTRO,
    val words: ImmutableList<String> = persistentListOf(),
    val checkNumbers: ImmutableList<Int> = persistentListOf(),
    val answers: ImmutableList<String> = persistentListOf(),
    val wrongAnswer: Int? = null,
    val message: UiText? = null,
    val busy: Boolean = false,
)
