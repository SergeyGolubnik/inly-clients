//
//  InlySegmentedPicker.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Управление
//
//  Что делает: сегментированный выбор по любому `CaseIterable`-перечислению; подпись варианта даёт замыкание.
//  Зачем: режим звука переводчика, чувствительность микрофона, режим и место ключа в настройках — один компонент.
//  Связи: «Перевод», «Настройки» (фаза 4). Идентификатор доступности — снаружи.
//

import SwiftUI

/// Сегментированный выбор.
struct InlySegmentedPicker<Value: CaseIterable & Hashable>: View where Value.AllCases: RandomAccessCollection {
    /// Заголовок выбора для VoiceOver (уже локализован).
    let title: String
    /// Выбранное значение.
    @Binding var selection: Value
    /// Подпись варианта (уже локализована).
    let label: (Value) -> String

    /// Системный `.segmented`-пикер по всем вариантам.
    var body: some View {
        Picker(title, selection: $selection) {
            ForEach(Value.allCases, id: \.self) { value in
                Text(label(value)).tag(value)
            }
        }
        .pickerStyle(.segmented)
    }
}

#if DEBUG
#Preview("Сегментированный выбор") {
    @Previewable @State var value = GallerySensitivity.medium
    VStack(alignment: .leading, spacing: InlySpacing.m) {
        InlySegmentedPicker(title: String("Sensitivity"), selection: $value) { "\($0)".capitalized }
        InlyHintText(text: String("Selected: \(value)"), kind: .meta)
    }
    .inlyPreviewCanvas()
}
#endif
