/*
 * InlyAttachmentKind.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: виды вложения, которые умеет рисовать кит: фото, видео, документ, голосовое.
 * Зачем: пузырь рисует каждый вид по-своему; кит не знает про сервер — вид приходит готовым.
 * Связи: поле InlyAttachmentModel; рисует InlyAttachmentView. Аналог на iOS — InlyAttachmentModel.Kind.
 */

package chat.inly.messenger.designsystem.components.communication

/** Вид вложения в пузыре. */
public enum class InlyAttachmentKind {
    /** Фото. */
    PHOTO,

    /** Видео. */
    VIDEO,

    /** Документ. */
    FILE,

    /** Голосовое. */
    VOICE,
}
