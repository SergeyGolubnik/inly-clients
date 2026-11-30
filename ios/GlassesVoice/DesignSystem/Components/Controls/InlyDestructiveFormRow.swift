//
//  InlyDestructiveFormRow.swift
//  Inly · Кит «Sova» · Разрушительная строка формы
//
//  Что делает: строка формы «иконка + подпись» с ролью `.destructive` (красная), по касанию — действие.
//  Зачем: железное правило ADR-0009 — вид необратимого действия в формах один на всё приложение («Удалить мои
//  данные» в «Настройках»); подтверждение показывает экран.
//  Связи: SettingsMyDataSection; соседний компонент InlyFormLinkRow (обычная строка).
//

import SwiftUI

/// Строка формы с необратимым действием.
struct InlyDestructiveFormRow: View {
    /// Подпись строки.
    let title: String
    /// Имя SF Symbol из `InlySymbol`.
    let symbol: String
    /// Действие по касанию (обычно — показать подтверждение).
    let action: () -> Void

    /// Кнопка с ролью `.destructive` и меткой «иконка + подпись».
    var body: some View {
        Button(role: .destructive, action: action) {
            Label(title, sova: symbol)
        }
    }
}

#if DEBUG
#Preview("Разрушительная строка") {
    Form {
        Section {
            InlyDestructiveFormRow(title: String("Delete my data on the server"), symbol: InlySymbol.delete) {}
            InlyDestructiveFormRow(title: String("Deleting…"), symbol: InlySymbol.delete) {}
                .disabled(true)
        }
    }
    .preferredColorScheme(.dark)
}
#endif
