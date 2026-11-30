/*
 * ImagePolicy.kt
 * Inly Android · Services · Камера
 *
 * Что делает: задаёт правила снимков разговора: размер стороны, качество JPEG, детальность для модели и сколько
 * отвеченных снимков держать в контексте сервера.
 * Зачем: снимок — самая дорогая часть контекста, каждый следующий ход оплачивается вместе с ним; экономный режим
 * шлёт маленький снимок и сразу убирает его после ответа (значения — как на iOS, `AssistantMode.image`).
 * Связи: читают PhoneCameraSource, LookTool и AssistantToolRunner. Аналог на iOS — ImagePolicy.swift.
 */

package chat.inly.messenger.services.camera

/**
 * Правила снимков разговора.
 *
 * @property maxDimension длинная сторона снимка, пиксели.
 * @property quality качество JPEG, 0…100.
 * @property detail детальность для модели: `low` или `high`.
 * @property keepInContext сколько отвеченных снимков оставить в контексте сервера.
 */
public data class ImagePolicy(val maxDimension: Int, val quality: Int, val detail: String, val keepInContext: Int) {
    /** Готовые правила режимов. */
    public companion object {
        /** Экономный режим (единственный до Фазы 6а): 768 px, качество 55, `low`, снимки не копятся. */
        public val ECONOMY: ImagePolicy =
            ImagePolicy(maxDimension = 768, quality = 55, detail = "low", keepInContext = 0)
    }
}
