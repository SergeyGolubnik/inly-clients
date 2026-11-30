/*
 * StubVideoSwitch.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: переключатель заглушки видео: «этот телефон не умеет видео» (сценарий `-novideo` контакта) — тогда
 * звонок «Видео» идёт со звуком, а экран объясняет, что видео недоступно.
 * Зачем: «видео недоступно» (по аналогии ADR-0026 iOS) проверяется на эмуляторе без телефона без камеры или H.264.
 * Связи: ставит StubCallRoutes при создании звонка; читает StubVideoMediaProvider.
 */

package chat.inly.messenger.services.stub

/** Переключатель заглушки видео (только отладочная сборка). */
internal object StubVideoSwitch {
    /** Следующие звонки идут на «телефоне без видео». */
    @Volatile
    var unsupported: Boolean = false
}
