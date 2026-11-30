/*
 * InlyMeterBar.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: полоса остатка — капсула-трек и заполнение по доле; при низком остатке заполнение кораллом.
 * Зачем: баланс виден как полоса, без чисел минут и цен (правило бренда: в интерфейсе только баланс).
 * Связи: используют экраны баланса и paywall; аналог iOS — InlyMeterBar.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize

/**
 * Полоса остатка. `fraction` — доля заполнения 0…1; ненулевой остаток виден хотя бы на 8 dp; `isWarning` —
 * низкий остаток (заполнение кораллом). Украшение: число рядом читает TalkBack, полосу — нет.
 */
@Composable
public fun InlyMeterBar(fraction: Float, modifier: Modifier = Modifier, isWarning: Boolean = false) {
    // Палитра темы: трек и цвет заполнения.
    val colors = InlyTheme.colors
    // Доля в допустимых пределах: отрицательный или избыточный остаток не ломает раскладку.
    val filled = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(InlySize.meterBarHeight)
            .background(color = colors.progressTrack, shape = InlyRadius.capsule),
    ) {
        if (filled > 0f) {
            Box(
                modifier = Modifier
                    .widthIn(min = InlySize.meterBarMinVisible)
                    .fillMaxWidth(filled)
                    .fillMaxHeight()
                    .background(
                        color = if (isWarning) colors.languageUser else colors.accent,
                        shape = InlyRadius.capsule,
                    ),
            )
        }
    }
}

@InlyPreviews
@Composable
private fun InlyMeterBarPreview() {
    InlyPreviewSurface {
        InlyMeterBar(fraction = 0.6f)
        InlyMeterBar(fraction = 0.05f, isWarning = true)
        InlyMeterBar(fraction = 0f)
    }
}
