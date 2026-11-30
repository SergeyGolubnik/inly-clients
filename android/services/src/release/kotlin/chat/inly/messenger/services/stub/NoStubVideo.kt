/*
 * NoStubVideo.kt
 * Inly Android · Services · Магазинная сборка · Сервер-заглушка
 *
 * Что делает: сообщает графу сервисов, что «железа» видео-заглушки в этой сборке нет.
 * Зачем: код заглушки видео живёт только в отладочной сборке (`src/debug/…/stub/StubVideoMedia.kt`); в релизе режим
 * ServicesMode.STUB работает как боевой.
 * Связи: вызывает CallGraph.
 */

package chat.inly.messenger.services.stub

import android.content.Context
import chat.inly.messenger.services.call.video.VideoMediaProvider

/** Поставщик видео-заглушки: в магазинной сборке его нет — функция с той же сигнатурой, что в отладочной. */
@Suppress("FunctionOnlyReturningConstant", "UnusedParameter")
internal fun stubVideoProvider(context: Context): VideoMediaProvider? = null
