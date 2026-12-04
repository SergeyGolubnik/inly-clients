/*
 * RecoveryCreateStep.kt
 * Inly Android · Резервная фраза · Шаг создания
 *
 * Что делает: перечисляет шаги потока создания резервной фразы: пояснение, 12 слов, проверка трёх слов, готово.
 * Зачем: экран показывает шаг по состоянию потока, а не держит свой счётчик (C-0050, ADR-069).
 * Связи: RecoveryCreateState, RecoveryCreateFlow, RecoveryCreateDialog. Аналог на iOS — RecoveryCreateStep.swift.
 */

package chat.inly.messenger.features.recovery

/** Шаг создания фразы. */
public enum class RecoveryCreateStep {
    /** Пояснение, зачем нужна фраза. */
    INTRO,

    /** 12 слов сеткой: человек записывает их на бумаге. */
    WORDS,

    /** Проверка: человек вводит три случайных слова. */
    CHECK,

    /** Фраза включена, сервер её принял. */
    DONE,
}
