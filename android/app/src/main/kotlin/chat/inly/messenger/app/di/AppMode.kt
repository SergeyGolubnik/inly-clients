/*
 * AppMode.kt
 * Inly Android · App · Корень композиции
 *
 * Что делает: перечисляет режимы, в которых собирается приложение: боевой сервер или сервер-заглушка.
 * Зачем: UI-тесты, скриншоты и проверка на эмуляторе не должны ходить в боевой сервер и тратить деньги; режим
 * выбирается один раз при создании контейнера по флагу запуска `stubBackend` (в магазинной сборке флагов нет).
 * Связи: выбирает AppContainer; в режим графа сервисов переводит `servicesMode`. Аналог на iOS — AppMode.
 */

package chat.inly.messenger.app.di

import chat.inly.messenger.services.ServicesMode

/**
 * Режим приложения.
 *
 * @property servicesMode соответствующий режим графа сервисов.
 */
enum class AppMode(val servicesMode: ServicesMode) {
    /** Боевой сервер Inly. */
    LIVE(ServicesMode.LIVE),

    /** Сервер-заглушка без сети (флаг запуска `stubBackend`, только отладочная сборка). */
    STUBBED_BACKEND(ServicesMode.STUB),
}
