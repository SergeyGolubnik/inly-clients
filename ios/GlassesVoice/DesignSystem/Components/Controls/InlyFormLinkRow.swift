//
//  InlyFormLinkRow.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Управление
//
//  Что делает: строка формы «иконка + подпись», открывающая ссылку или выполняющая действие.
//  Зачем: «Как пользоваться», «Оценить», «Политика», «Пополнить» в настройках — один вид.
//  Связи: `InlySymbol`; «Настройки» (фаза 4). Идентификатор доступности — снаружи.
//

import SwiftUI

/// Строка формы со ссылкой или действием; `title` уже локализован.
struct InlyFormLinkRow: View {
    /// Подпись строки.
    let title: String
    /// Имя SF Symbol (`InlySymbol.*`).
    let symbol: String
    /// Ссылка (если строка открывает адрес).
    private let destination: URL?
    /// Действие (если строка не ссылка).
    private let action: () -> Void

    /// Строка-ссылка.
    init(_ title: String, symbol: String, destination: URL) {
        self.title = title
        self.symbol = symbol
        self.destination = destination
        self.action = {}
    }

    /// Строка-кнопка.
    init(_ title: String, symbol: String, action: @escaping () -> Void) {
        self.title = title
        self.symbol = symbol
        self.destination = nil
        self.action = action
    }

    /// `Link` или `Button` с подписью-меткой.
    var body: some View {
        if let destination {
            Link(destination: destination) { Label(title, sova: symbol) }
        } else {
            Button(action: action) { Label(title, sova: symbol) }
        }
    }
}

#if DEBUG
#Preview("Строка формы") {
    Form {
        Section {
            InlyFormLinkRow(String("How to use the app"), symbol: InlySymbol.guide) {}
            InlyFormLinkRow(String("Rate the app"), symbol: InlySymbol.rate, destination: URL(string: "https://example.com")!)
        }
    }
    .preferredColorScheme(.dark)
}
#endif
