//
//  InlyTextField.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: поле ввода текста в карточке — подпись сверху, поле с подсказкой, пояснение снизу; без автоисправления
//  для кодов (`isCode`: заглавные, моноширинный шрифт).
//  Зачем: «Как вас называть?», «Как записать?» и ручной ввод кода `XXXX-XXXX` (план §5 сценарии 1 и 4) — одним видом.
//  Связи: InviteSheet, ContactNameSheet, QRScanView; `.inlyCard()`, `.inlyFont`.
//

import SwiftUI

/// Поле ввода с подписью.
struct InlyTextField: View {
    /// Подпись над полем.
    let title: String
    /// Текст поля.
    @Binding var text: String
    /// Подсказка в пустом поле.
    let prompt: String
    /// Пояснение под полем; `nil` — без него.
    var footnote: String?
    /// Поле для кода: заглавные, моноширинный, без автоисправления.
    var isCode = false
    /// Действие по «Готово» на клавиатуре.
    var onSubmit: () -> Void = {}

    /// Подпись, поле, пояснение.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            Text(title).inlyFont(.subheadlineEmphasized)
            TextField(prompt, text: $text)
                .inlyFont(isCode ? .headline : .body)
                .fontDesign(isCode ? .monospaced : .default)
                .textInputAutocapitalization(isCode ? .characters : .words)
                .autocorrectionDisabled(true)
                .submitLabel(.done)
                .onSubmit(onSubmit)
                .padding(InlySpacing.m)
                .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
                .overlay(RoundedRectangle(cornerRadius: InlyRadius.banner).stroke(InlyColor.surfaceCardStroke))
            if let footnote { InlyHintText(text: footnote) }
        }
    }
}

#if DEBUG
#Preview("Поле ввода") {
    // Значения полей превью.
    @Previewable @State var name = ""
    @Previewable @State var code = String("7K2M-9QXA")
    VStack(spacing: InlySpacing.xxl) {
        InlyTextField(title: String("Your name"), text: $name, prompt: String("Inly user"),
                      footnote: String("The other person will see this name"))
        InlyTextField(title: String("Code"), text: $code, prompt: String("XXXX-XXXX"), isCode: true)
    }
    .inlyPreviewCanvas()
}
#endif
