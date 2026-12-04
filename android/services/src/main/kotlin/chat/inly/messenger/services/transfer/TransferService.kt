/*
 * TransferService.kt
 * Inly Android · Services · Перенос на новый телефон
 *
 * Что делает: перенос учётной записи и переписки на новый телефон по QR (C-0065, ADR-070,
 * protocol/history-transfer.md § А): новый телефон показывает QR и ждёт, старый сканирует, отдаёт пакет истории и
 * учётную запись.
 * Зачем: экраны работают с интерфейсом, тесты — с фейковым сервером; ключи и подписи — только в реализации.
 * Связи: реализация — HttpTransferService; пакет — HistoryTransferService. Создаёт ServicesGraph.
 */

package chat.inly.messenger.services.transfer

import chat.inly.messenger.services.backend.BackendResult

/** Этап переноса — для экрана. */
public enum class TransferStage {
    /** Новый: QR на экране, старый ещё не отсканировал. */
    WAITING_SCAN,

    /** Новый: старый отсканировал и собирает пакет. Старый: собирает и загружает пакет. */
    SENDING,

    /** Старый: передаёт учётную запись. Новый: получает токен. */
    HANDOVER,

    /** Новый: скачивает и разбирает переписку. */
    IMPORTING,

    /** Готово. */
    DONE,
}

/** Итог переноса на новом телефоне. */
public data class TransferReceived(
    /** Переписка разобрана (false — учётная запись перенесена, а пакет не открылся/не скачался). */
    val historyImported: Boolean,
)

/** Перенос по QR. */
public interface TransferService {
    /**
     * Новый телефон: создаёт ключ устройства (прежний id и токен забываются, учётная запись не удаляется — ERR-0087),
     * отдаёт строку QR в [onQr], ждёт старый телефон, получает токен и импортирует переписку. Отмена — отменой корутины
     * (тогда этот телефон зарегистрирует новый ключ отдельной пустой учётной записью). Отказы: `transfer_invalid`
     * (отменено или просрочено — показать новый QR), сеть надолго, срок ожидания QR (10 мин) — `Http 408`.
     */
    public suspend fun receive(
        onQr: (String) -> Unit,
        onStage: (TransferStage) -> Unit,
    ): BackendResult<TransferReceived>

    /**
     * Старый телефон: [qr] — строка из сканера. Заявка, пакет переписки, передача учётной записи. После успеха токен
     * этого телефона не действует — экран «Перенесено», данные стираются по кнопке. Отказы: `Malformed` (не тот QR),
     * `key_in_use`, `transfer_expired`, `phone_only`, сеть.
     */
    public suspend fun send(qr: String, onStage: (TransferStage) -> Unit): BackendResult<Unit>
}
