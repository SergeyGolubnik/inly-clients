/*
 * PhotoGeometry.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: считает размер уменьшенного фото вложения: большая сторона не больше предела (2048 px, «HD» — 4096),
 * пропорции сохраняются, меньшее остаётся как есть.
 * Зачем: ADR-0037 iOS — меньше трафика и места на сервере; расчёт вынесен из Android-кода и проверяется тестом.
 * Связи: пользуется AndroidAttachmentPreparer; тест — PhotoGeometryTest.
 */

package chat.inly.messenger.services.messages

/** Размеры фото вложения. */
internal object PhotoGeometry {
    /** Большая сторона обычного фото, px. */
    const val STANDARD_SIDE: Int = 2_048

    /** Большая сторона «HD», px. */
    const val HD_SIDE: Int = 4_096

    /** Качество JPEG обычного фото, процентов. */
    const val STANDARD_QUALITY: Int = 80

    /** Качество JPEG «HD», процентов. */
    const val HD_QUALITY: Int = 90

    /** Большая сторона картинки превью ссылки, px (protocol/e2e.md § «Превью ссылок»). */
    const val LINK_SIDE: Int = 600

    /** Предел картинки превью ссылки, байт. */
    const val LINK_MAX_BYTES: Int = 150 * 1024

    /** Качества JPEG картинки превью: по очереди, пока не уложится в [LINK_MAX_BYTES]. */
    val LINK_QUALITIES: List<Int> = listOf(STANDARD_QUALITY, LINK_QUALITY_LOWER, LINK_QUALITY_LOWEST)

    /** Качество картинки превью второй попытки, процентов. */
    private const val LINK_QUALITY_LOWER: Int = 65

    /** Качество картинки превью последней попытки, процентов. */
    private const val LINK_QUALITY_LOWEST: Int = 50

    /** Размер после уменьшения: ширина и высота; меньшее [limit] возвращается как есть. */
    fun fit(width: Int, height: Int, limit: Int): Pair<Int, Int> {
        // Большая сторона исходного кадра.
        val longest = maxOf(width, height)
        if (longest <= limit || longest <= 0) return width to height
        // Коэффициент уменьшения; стороны не меньше одного пикселя.
        val factor = limit.toDouble() / longest
        return maxOf(1, Math.round(width * factor).toInt()) to maxOf(1, Math.round(height * factor).toInt())
    }
}
