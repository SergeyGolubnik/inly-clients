/*
 * InlyAttachmentState.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: состояние файла вложения в пузыре: готов, можно скачать, идёт передача с долей, недоступен.
 * Зачем: пузырь рисуется до загрузки файла (размеры приходят с сервера) и показывает кольцо прогресса только во время
 * передачи.
 * Связи: поле InlyAttachmentModel; рисует InlyAttachmentView. Аналог на iOS — InlyAttachmentModel.State.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.runtime.Immutable

/** Состояние файла вложения. */
@Immutable
public sealed interface InlyAttachmentState {
    /** Файл на телефоне: можно открыть или проиграть. */
    public data object Ready : InlyAttachmentState

    /** Файл на сервере: ждёт касания (автозагрузка выключена). */
    public data object Download : InlyAttachmentState

    /**
     * Идёт загрузка или скачивание.
     *
     * @property progress доля 0…1.
     */
    public data class Loading(val progress: Float) : InlyAttachmentState

    /** Файл стёрт на сервере и не лежит на телефоне. */
    public data object Gone : InlyAttachmentState
}
