//
//  View+InlyPreview.swift
//  Inly · Кит «Sova» · Превью
//
//  Что делает: холст превью кита — отступ экрана, тёмный фон приложения и тёмная тема.
//  Зачем: все `#Preview` кита выглядят как в приложении (оно только тёмное), без повторения трёх модификаторов.
//  Связи: `#Preview` компонентов кита и `InlyKitGallery`; только DEBUG.
//

#if DEBUG
import SwiftUI

/// Холст превью кита для любой вью (только DEBUG).
extension View {
    /// Кладёт превью на фон экрана с отступом 24 и тёмной темой.
    func inlyPreviewCanvas() -> some View {
        padding(InlySpacing.screenPadding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(InlyColor.screenBackground)
            .preferredColorScheme(.dark)
    }
}
#endif
