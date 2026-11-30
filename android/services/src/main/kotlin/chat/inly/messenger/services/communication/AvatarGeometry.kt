/*
 * AvatarGeometry.kt
 * Inly Android · Services · Общение · Фото профиля
 *
 * Что делает: считает кадр фото профиля: центральный квадрат исходной картинки и шаг уменьшения при чтении.
 * Зачем: размер и качество общие с iOS (`AvatarImage`: сторона 512, до 200 КБ, качества 0,85…0,25), а арифметика
 * проверяется юнит-тестом без Android.
 * Связи: пользуется AndroidAvatarEncoder; проверяет AvatarGeometryTest.
 */

package chat.inly.messenger.services.communication

/** Размеры и качества фото профиля. */
internal object AvatarGeometry {
    /** Сторона квадрата, пикселей (контракт: JPEG ≤ 512 px). */
    const val SIDE: Int = 512

    /** Предел размера файла, байт (как на iOS). */
    const val MAX_BYTES: Int = 200 * 1024

    /** Первое (лучшее) качество JPEG, процентов (как на iOS: 0,85). */
    private const val QUALITY_FIRST = 85

    /** Шаг снижения качества, процентов: 85, 70, 55, 40, 25 (как на iOS). */
    private const val QUALITY_STEP = 15

    /** Сколько качеств пробуется. */
    private const val QUALITY_COUNT = 5

    /** Качества JPEG по убыванию, процентов. */
    val QUALITIES: List<Int> = List(QUALITY_COUNT) { index -> QUALITY_FIRST - QUALITY_STEP * index }

    /**
     * Квадрат центра картинки [width] × [height]: левый край, верхний край и сторона.
     *
     * @return тройка (x, y, сторона); сторона 0 — картинка пустая.
     */
    fun centerSquare(width: Int, height: Int): Triple<Int, Int, Int> {
        // Короткая сторона — сторона квадрата.
        val edge = minOf(width, height)
        return Triple((width - edge) / 2, (height - edge) / 2, edge)
    }

    /** Во сколько раз можно уменьшить чтение: степень двойки, при которой квадрат не меньше [SIDE]. */
    fun sampleSize(width: Int, height: Int): Int {
        // Короткая сторона исходника.
        val edge = minOf(width, height)
        // Шаг уменьшения, начиная с 1.
        var sample = 1
        while (edge / (sample * 2) >= SIDE) sample *= 2
        return sample
    }
}
