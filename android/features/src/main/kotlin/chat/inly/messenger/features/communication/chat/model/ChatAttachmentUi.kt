/*
 * ChatAttachmentUi.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: вложение сообщения для экрана: вид, состояние файла, размер и длительность, соотношение сторон кадра,
 * имя документа и файл на телефоне.
 * Зачем: строка ленты хранит неизменяемые данные; подпись («1,2 МБ», «0:07») и миниатюру добавляет экран — размер файла
 * форматирует система с учётом языка.
 * Связи: поле ChatMessageRow; строит ChatRowBuilder; рисует ChatBubble через InlyAttachmentModel.
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentKind
import chat.inly.messenger.designsystem.components.communication.InlyAttachmentState

/**
 * Вложение в строке ленты.
 *
 * @property kind вид для кита.
 * @property state состояние файла.
 * @property sizeBytes размер файла, байт.
 * @property durationMs длительность голосового и видео, мс.
 * @property aspect соотношение сторон кадра; `null` — не известно.
 * @property name имя документа.
 * @property localFile имя файла в папке вложений; `null` — файла на телефоне нет.
 * @property mime тип содержимого: документ открывается приложением по нему.
 * @property kindTitle название вида («Фото», «Голосовое сообщение») для превью и цитаты.
 * @property videoNote видеокружок (C-0054): квадратное видео рисуется кругом с проигрыванием на месте.
 * @property stickerEmoji эмодзи своего стикера (C-0126): картинка рисуется без пузыря; `null` — обычное вложение.
 */
@Immutable
public data class ChatAttachmentUi(
    val kind: InlyAttachmentKind,
    val state: InlyAttachmentState,
    val sizeBytes: Long,
    val durationMs: Int?,
    val aspect: Float?,
    val name: String?,
    val localFile: String?,
    val mime: String,
    val kindTitle: UiText,
    val videoNote: Boolean = false,
    val stickerEmoji: String? = null,
)
