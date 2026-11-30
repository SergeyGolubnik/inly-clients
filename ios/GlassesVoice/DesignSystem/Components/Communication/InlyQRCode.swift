//
//  InlyQRCode.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: QR-код ссылки на светлом поле со скруглением (тёмные модули на светлом в обеих темах), сторона
//  `InlySize.qrCode`; без интерполяции, VoiceOver читает подпись.
//  Зачем: «Мой QR» и «Ждём собеседника…» — собеседник наводит камеру через стол (план §5 сценарии 2 и 4).
//  Связи: QRCodeImage (генератор), InlyColor.qrModules/qrBackground, InviteSheet, CallWaitingView.
//

import SwiftUI

/// QR-код.
struct InlyQRCode: View {
    /// Что закодировать (ссылка).
    let text: String
    /// Подпись VoiceOver.
    let accessibilityLabel: String
    /// Сторона кода.
    var side: CGFloat = InlySize.qrCode

    /// Код на светлом поле; не удалось построить — пустое поле той же стороны.
    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: InlyRadius.card).fill(InlyColor.qrBackground)
            if let image = QRCodeImage.make(text, side: side) {
                Image(uiImage: image)
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
                    .padding(InlySpacing.l)
                    .foregroundStyle(InlyColor.qrModules)
            }
        }
        .frame(width: side + InlySpacing.l * 2, height: side + InlySpacing.l * 2)
        .accessibilityElement()
        .accessibilityLabel(accessibilityLabel)
        .accessibilityAddTraits(.isImage)
        .environment(\.layoutDirection, .leftToRight)
    }
}

#if DEBUG
#Preview("QR-код") {
    InlyQRCode(text: String("https://inly.chat/c/7K2M9QXA"), accessibilityLabel: String("QR code of the link"))
        .inlyPreviewCanvas()
}
#endif
