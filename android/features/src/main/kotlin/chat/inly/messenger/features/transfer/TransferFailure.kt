/*
 * TransferFailure.kt
 * Inly Android · Перенос на новый телефон · Отказ нового телефона
 *
 * Что делает: перечисляет, чем может закончиться неудачный приём учётной записи на новом телефоне: код устарел, нет
 * связи или прочий отказ.
 * Зачем: экран выбирает текст и кнопки по этому понятию, а не по HTTP-статусу (conventions.md §2); C-0065, ADR-070.
 * Связи: создаёт TransferFailureDisplay; читают TransferReceiveUiState и TransferReceiveViewModel.
 */

package chat.inly.messenger.features.transfer

/** Чем закончился перенос на этом телефоне, если он не удался. */
public enum class TransferFailure {
    /** Код устарел или заявку отменили — показать новый QR. */
    EXPIRED,

    /** Связи с сервером нет дольше, чем сервер ждёт опроса. */
    NETWORK,

    /** Прочий отказ сервера или непонятный ответ. */
    OTHER,
}
