/*
 * SosIntents.kt
 * Inly Android · Экраны · SOS
 *
 * Что делает: действия человека на экране SOS (C-0117).
 * Зачем: экран рисуется и проверяется без ViewModel.
 * Связи: SosScreen.
 */

package chat.inly.messenger.features.communication.sos

/**
 * Намерения экрана SOS.
 *
 * @property onHeld удержали кнопку; `true` — нажали через TalkBack.
 * @property onCancel отмена отсчёта.
 * @property onSafe отбой.
 * @property onRetry повтор.
 * @property onFinish закрыть законченный SOS.
 * @property onChoose выбор человека.
 * @property onPlace переключатель точки.
 */
internal class SosIntents(
    val onHeld: (Boolean) -> Unit = {},
    val onCancel: () -> Unit = {},
    val onSafe: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onChoose: (String, Boolean) -> Unit = { _, _ -> },
    val onPlace: (Boolean) -> Unit = {},
)
