/*
 * InlyOnboardingArtwork.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: вписывает сцену онбординга в квадрат заданной стороны — сцена рисуется в своём поле 300 × 300 dp и
 * масштабируется целиком.
 * Зачем: на коротких экранах и при крупном шрифте картинка уменьшается, не меняя пропорций и не обрезаясь.
 * Связи: сцена — InlyOnboardingScene; сторону выбирает экран онбординга (InlySize.illustration*); аналог iOS —
 * InlyOnboardingArtwork.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlySize

/** Рисунок сцены онбординга квадратом `side` × `side`. Украшение: TalkBack его не читает. */
@Composable
public fun InlyOnboardingArtwork(scene: InlyOnboardingSceneKind, side: Dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(side), contentAlignment = Alignment.Center) {
        InlyOnboardingScene(
            scene = scene,
            modifier = Modifier
                .requiredSize(InlySize.illustrationCanvas)
                .scale(side / InlySize.illustrationCanvas),
        )
    }
}

@InlyPreviews
@Composable
private fun InlyOnboardingArtworkPreview() {
    InlyPreviewSurface {
        InlyOnboardingArtwork(scene = InlyOnboardingSceneKind.PEOPLE, side = InlySize.illustrationMin)
        InlyOnboardingArtwork(scene = InlyOnboardingSceneKind.PRIVACY, side = InlySize.illustrationLargeFontCap)
    }
}
