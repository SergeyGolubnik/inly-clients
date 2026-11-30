//
//  InlySecureField.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Управление
//
//  Что делает: поле секрета — `SecureField` с типом «пароль», без автозаглавных и автоисправления.
//  Зачем: ключ OpenAI и токен приложения в DEBUG-настройках вводятся одинаково.
//  Связи: «Настройки» (фаза 4). Идентификатор доступности — снаружи.
//

import SwiftUI

/// Поле секрета; `placeholder` уже локализован.
struct InlySecureField: View {
    /// Подсказка в пустом поле.
    let placeholder: String
    /// Значение.
    @Binding var text: String

    /// Системное поле секрета с отключёнными подсказками ввода.
    var body: some View {
        SecureField(placeholder, text: $text)
            .textContentType(.password)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
    }
}

#if DEBUG
#Preview("Поле секрета") {
    @Previewable @State var key = ""
    Form {
        Section {
            InlySecureField(placeholder: String("sk-…"), text: $key)
        }
    }
    .preferredColorScheme(.dark)
}
#endif
