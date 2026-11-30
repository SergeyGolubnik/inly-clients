/*
 * CallEnvironment.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: собирает вместе то, что движку звонка нужно от остального приложения: разрешение на микрофон, согласие,
 * кошелёк, остановка других сессий, имя собеседника, разрешение на уведомления.
 * Зачем: движок остаётся маленьким и проверяется на фейках; одна пара «окружение» вместо россыпи параметров (лимит
 * параметров конструктора, detekt).
 * Связи: создаёт CallGraph; читает LiveCallEngine.
 */

package chat.inly.messenger.services.call

/**
 * Окружение движка звонка.
 *
 * @property microphoneGranted разрешение на микрофон выдано (запрашивает экран).
 * @property peerName имя собеседника для системы и уведомления: контакт, «Сова» или «Inly».
 * @property startsOnSpeaker «Начинать звонок на динамике» (настройка): без гарнитуры звонок идёт на динамик.
 */
internal class CallEnvironment(
    val microphoneGranted: () -> Boolean,
    val peerName: (contactId: String?, isTest: Boolean) -> String,
    val startsOnSpeaker: () -> Boolean = { false },
)
