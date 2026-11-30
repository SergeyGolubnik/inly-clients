/*
 * CallSignalTransport.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: описывает сокет звонка — подключиться по адресу с токеном, слать текстовые команды, получать сигналы
 * сервера и код закрытия. Сокет — только сигналинг: звук и видео идут в WebRTC (ADR-015, ADR-033).
 * Зачем: CallSignalClient и движок проверяются на фейке без сети (FakeCallSignalTransport); боевой — на OkHttp,
 * отладочная заглушка — `--ez stubBackend true`.
 * Связи: реализуют OkHttpCallSignalTransport, StubCallSignalTransport (debug), FakeCallSignalTransport (тесты);
 * пользуется CallSignalClient. Аналог на iOS — CallSignalTransport.swift.
 */

package chat.inly.messenger.services.call

/** Сокет звонка. Колбэки слушателя приходят с любых потоков. */
internal interface CallSignalTransport {
    /** Слушатель событий сокета. */
    interface Listener {
        /** Сокет открыт. */
        fun onOpen()

        /** Текстовый кадр от сервера. */
        fun onText(text: String)

        /** Сокет закрыт: код закрытия WebSocket (4001…, 1006 — обрыв) и причина. */
        fun onClosed(code: Int, reason: String)
    }

    /** Подключается к [url] с подпротоколами `inly-call-v1` и [token]; прежний сокет закрывается молча. */
    fun connect(url: String, token: String, listener: Listener)

    /** Отправляет текстовый кадр; `false` — сокет не принял. */
    fun sendText(text: String): Boolean

    /** Закрывает сокет без события `onClosed`. */
    fun close()
}
