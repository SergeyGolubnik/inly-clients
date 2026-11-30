/*
 * InlyAttachmentModel.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: описание вложения для пузыря: вид, состояние, подпись размера или длительности, соотношение сторон,
 * миниатюра, имя документа и, у голосового, ход проигрывания и скорость.
 * Зачем: пузырь не знает ни сервера, ни файлов — все данные приходят готовыми, тексты локализованы выше.
 * Связи: рисует InlyAttachmentView; собирает ChatRowBuilder в :features. Аналог на iOS — InlyAttachmentModel.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Вложение в пузыре.
 *
 * @property kind вид.
 * @property detail размер файла или длительность, уже в виде текста («1,2 МБ», «0:07»).
 * @property state состояние файла.
 * @property aspect соотношение сторон фото и видео (ширина / высота); `null` — не известно.
 * @property thumbnail миниатюра фото и кадр видео; `null` — ещё нет.
 * @property title имя документа.
 * @property isPlaying голосовое играет.
 * @property progress ход проигрывания голосового, 0…1.
 * @property speedTitle подпись скорости голосового («1×»); `null` — кнопки скорости нет.
 * @property labels подписи кнопок и состояния для TalkBack и экрана.
 */
@Immutable
public data class InlyAttachmentModel(
    val kind: InlyAttachmentKind,
    val detail: String,
    val state: InlyAttachmentState = InlyAttachmentState.Ready,
    val aspect: Float? = null,
    val thumbnail: ImageBitmap? = null,
    val title: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val speedTitle: String? = null,
    val labels: InlyAttachmentLabels = InlyAttachmentLabels(),
)
