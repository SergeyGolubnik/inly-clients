//
//  InlyURLField.swift
//  Inly · Кит «Sova» · Поле адреса
//
//  Что делает: поле ввода адреса (URL) — клавиатура адресов, без автозаглавных и автоисправления.
//  Зачем: железное правило ADR-0009 — повторяющийся набор модификаторов поля адреса живёт в ките, а экран берёт
//  готовый компонент (адрес сервера в разделах разработчика «Настроек»).
//  Связи: DeveloperBackendURLSection (DEBUG), InlySecureField (соседний компонент полей).
//

import SwiftUI

/// Поле ввода адреса.
struct InlyURLField: View {
    /// Подсказка в пустом поле (пример адреса).
    let placeholder: String
    /// Текст адреса.
    @Binding var text: String

    /// Поле с клавиатурой адресов, без автозаглавных и автоисправления.
    var body: some View {
        TextField(placeholder, text: $text)
            .keyboardType(.URL)
            .textContentType(.URL)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
    }
}

#if DEBUG
#Preview("Поле адреса") {
    @Previewable @State var address = ""
    @Previewable @State var filled = "https://voice.example.com"
    Form {
        Section {
            InlyURLField(placeholder: String("https://api.example.com"), text: $address)
            InlyURLField(placeholder: String("https://api.example.com"), text: $filled)
        }
    }
    .preferredColorScheme(.dark)
}
#endif
