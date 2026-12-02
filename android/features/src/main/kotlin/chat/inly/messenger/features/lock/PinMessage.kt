/*
 * PinMessage.kt
 * Inly Android · Блокировка · Модель
 *
 * Что делает: сообщение под точками кода (неверный код, пауза, коды не совпали) и его текст.
 * Зачем: экран блокировки и задание кода в Настройках показывают одни и те же сообщения (C-0047).
 * Связи: AppLockViewModel, AppLockSettingsViewModel, PinEntryContent. Аналог на iOS — PinMessage.swift.
 */

package chat.inly.messenger.features.lock

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R

/** Сообщение под точками кода. */
public sealed interface PinMessage {
    /**
     * Код неверный.
     *
     * @property attemptsLeft попыток до паузы.
     */
    public data class Wrong(val attemptsLeft: Int) : PinMessage

    /**
     * Ввод на паузе.
     *
     * @property seconds секунд до конца паузы.
     */
    public data class Paused(val seconds: Long) : PinMessage

    /** Повтор не совпал с новым кодом. */
    public data object Mismatch : PinMessage
}

/** Текст сообщения. */
@Composable
internal fun PinMessage.text(): String = when (this) {
    is PinMessage.Wrong -> pluralStringResource(R.plurals.lock_error_wrong, attemptsLeft, attemptsLeft)
    is PinMessage.Paused -> stringResource(R.string.lock_error_paused, seconds.toInt())
    PinMessage.Mismatch -> stringResource(R.string.lock_error_mismatch)
}
