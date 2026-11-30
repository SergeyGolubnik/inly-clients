/*
 * CallPlacement.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: описывает выбор в листе набора — кому звоним и видеозвонок ли это.
 * Зачем: имя, «Показывать моё имя» и ключ идемпотентности добавляет начало звонка (LiveCallLauncher): лист набора знает
 * только выбор человека.
 * Связи: создаёт CallSetupViewModel (:features); принимает CallLauncher. Аналог на iOS — параметры CallRequest в
 * CallSetupViewModel.place.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.models.call.CallTarget

/**
 * Выбор в листе набора.
 *
 * @property target кому звоним.
 * @property video видеозвонок: камера включается сразу после ответа (блок G).
 */
public data class CallPlacement(
    val target: CallTarget,
    val video: Boolean = false,
)
