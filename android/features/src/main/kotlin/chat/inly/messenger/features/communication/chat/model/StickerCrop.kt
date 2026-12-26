/*
 * StickerCrop.kt
 * Inly Android · Features · Общение · Чат · Модель
 *
 * Что делает: кадр нового стикера (C-0126): форма, масштаб и сдвиг фото в квадратной рамке, в долях её стороны.
 * Зачем: на экране и в готовой картинке 512 px кадр обязан совпасть, поэтому считается в одном месте.
 * Связи: ChatStickerEditor рисует и сохраняет по нему; аналог на iOS — StickerCrop.swift.
 */

package chat.inly.messenger.features.communication.chat.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Форма стикера. */
public enum class StickerShape {
    /** Квадрат со скруглёнными углами. */
    SQUARE,

    /** Круг. */
    CIRCLE,

    /** Всё фото, прозрачный фон остаётся прозрачным. */
    FULL,
}

/**
 * Кадр.
 *
 * @property zoom масштаб сверх начального, 1…[MAX_ZOOM].
 * @property x сдвиг центра фото вправо, доля стороны рамки.
 * @property y сдвиг вниз.
 */
public data class StickerCrop(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    /** Прямоугольник фото [width]×[height] в рамке формы [shape]: левый край, верх, ширина, высота — доли стороны. */
    public fun rect(width: Int, height: Int, shape: StickerShape): Frame {
        // Квадрат и круг фото закрывает целиком, «Целиком» — вписывается.
        val base = 1f / if (shape == StickerShape.FULL) max(width, height) else min(width, height)
        val w = width * base * zoom
        val h = height * base * zoom
        return Frame((1f - w) / 2 + x, (1f - h) / 2 + y, w, h)
    }

    /** Новый кадр: масштаб в [zoomBy] раз и сдвиг на [dx], [dy]; фото не уходит из рамки. */
    public fun moved(
        dx: Float,
        dy: Float,
        zoomBy: Float,
        width: Int,
        height: Int,
        shape: StickerShape,
    ): StickerCrop {
        val next = copy(zoom = (zoom * zoomBy).coerceIn(1f, MAX_ZOOM))
        // Сдвиг растёт вместе с масштабом: точка в центре рамки остаётся на месте.
        val grown = next.zoom / zoom
        val size = next.rect(width, height, shape)
        val limitX = abs(size.width - 1f) / 2
        val limitY = abs(size.height - 1f) / 2
        return next.copy(
            x = (x * grown + dx).coerceIn(-limitX, limitX),
            y = (y * grown + dy).coerceIn(-limitY, limitY),
        )
    }

    /**
     * Прямоугольник фото в долях стороны рамки.
     *
     * @property left левый край.
     * @property top верх.
     * @property width ширина.
     * @property height высота.
     */
    public data class Frame(val left: Float, val top: Float, val width: Float, val height: Float)

    /** Пределы. */
    public companion object {
        /** Самое большое увеличение. */
        public const val MAX_ZOOM: Float = 5f

        /** Сторона готовой картинки, px (e2e.md § «Свой стикер»). */
        public const val SIDE: Int = 512

        /** Радиус углов квадрата, доля стороны. */
        public const val CORNER: Float = 0.2f

        /** Белая кромка вокруг квадрата и круга, как у базового набора, доля стороны. */
        public const val EDGE: Float = 0.028f

        /** Эмодзи на выбор: по нему стикер подписан в списке чатов. */
        public val EMOJI: List<String> = listOf(
            "😀", "😂", "😍", "😎", "🥰", "😘", "🤗", "🤔", "😴", "😢", "😡", "😱",
            "👍", "👋", "🙏", "💪", "❤️", "🔥", "🎉", "🌹", "🐱", "🐶", "☕", "🏠",
        )
    }
}
