/*
 * InlyLevelMeter.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: индикатор уровня микрофона — пять столбиков растущей высоты, загорающихся по мере громкости.
 * Зачем: человек видит, что микрофон его слышит.
 * Связи: получает уровень отдельным потоком состояния (он меняется 30 раз в секунду — .tech/kotlin.md);
 * аналог iOS — InlyLevelMeter.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Индикатор уровня микрофона; `level` — 0…1. Украшение: TalkBack его не читает. */
@Composable
public fun InlyLevelMeter(level: Float, modifier: Modifier = Modifier) {
    // Палитра темы: горящий столбик — акцент, погасший — приглушённый.
    val colors = InlyTheme.colors
    Row(
        modifier = modifier.height(InlySize.levelMeterHeight),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.xxxs),
        verticalAlignment = Alignment.Bottom,
    ) {
        repeat(InlySize.levelBarCount) { index ->
            // Порог загорания столбика: равные доли уровня, последний горит на 80 %.
            val threshold = (index + 1).toFloat() / InlySize.levelBarCount * InlySize.levelMeterGain
            Box(
                modifier = Modifier
                    .size(
                        width = InlySize.levelBarWidth,
                        height = InlySize.levelBarBaseHeight + InlySize.levelBarStep * index,
                    )
                    .background(
                        color = if (level >= threshold) colors.accent else colors.levelMeterInactive,
                        shape = InlyRadius.meterBarShape,
                    ),
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlyLevelMeterPreview() {
    InlyPreviewSurface {
        InlyLevelMeter(level = 0f)
        InlyLevelMeter(level = 0.55f)
        InlyLevelMeter(level = 1f)
    }
}
