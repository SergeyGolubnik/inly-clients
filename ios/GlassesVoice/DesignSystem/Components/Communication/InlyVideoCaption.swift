//
//  InlyVideoCaption.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: субтитр поверх видео звонка — подпись говорящего цветом его языка и реплика белым на затемнении
//  `InlyColor.mediaScrim` со скруглением баннера; промежуточная реплика полупрозрачная; направление текста — по языку.
//  Зачем: план finish-2.1, 7.2 (владелец 17.10): в видеозвонке с переводом субтитры обязательны и читаются на любом
//  кадре, как в кино, — а не списком по лицу собеседника.
//  Связи: CallSubtitlesView (режим поверх видео); `InlyColor.onVideo`, `InlyColor.mediaScrim`, `InlyRadius.banner`,
//  `.inlyParagraphDirection`.
//

import SwiftUI

/// Субтитр поверх видео.
struct InlyVideoCaption: View {
    /// Подпись говорящего («Вы» / имя).
    let speaker: String
    /// Цвет подписи (язык говорящего).
    let speakerColor: Color
    /// Реплика.
    let text: String
    /// Реплика ещё не закончена (полупрозрачная).
    var isPartial = false
    /// Справа налево (ar/he).
    var rightToLeft = false

    /// Подпись и реплика на затемнении.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
            Text(speaker)
                .inlyFont(.caption2Semibold)
                .foregroundStyle(speakerColor)
            Text(text)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.onVideo)
                .opacity(isPartial ? InlyOpacity.partial : 1)
                .inlyParagraphDirection(rightToLeft: rightToLeft)
        }
        .padding(InlySpacing.bannerPadding)
        .background(InlyColor.mediaScrim, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
        .accessibilityElement(children: .combine)
    }
}

#if DEBUG
#Preview("Субтитр поверх видео") {
    VStack(alignment: .leading, spacing: InlySpacing.s) {
        InlyVideoCaption(speaker: String("Anna"), speakerColor: InlyColor.languageOther, text: String("Hi! All good, thanks."))
        InlyVideoCaption(speaker: String("You"), speakerColor: InlyColor.languageUser, text: String("Me alegra oír"), isPartial: true)
    }
    .padding(InlySpacing.m)
    .background(InlyColor.mediaBackground)
}
#endif
