//
//  InlyShareSheet.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: системный лист «Поделиться» (`UIActivityViewController`) с текстом и ссылкой; по закрытию сообщает,
//  выбрал ли пользователь канал (Messages, WhatsApp, Telegram…) и какой.
//  Зачем: «Отправить ссылку» и «Поделиться ссылкой» (план §5 сценарии 2 и 4) — текст на языке получателя и ссылка
//  одним листом; канал уходит в аналитику `invite_shared{channel}` без содержимого.
//  Связи: CallSetupSheet, InviteSheet; UIKit.
//

import SwiftUI
import UIKit

/// Лист «Поделиться».
struct InlyShareSheet: UIViewControllerRepresentable {
    /// Что отправить (текст и ссылка).
    let items: [Any]
    /// Итог: тип выбранного канала (`UIActivity.ActivityType.rawValue`) или `nil` — отменили.
    var onComplete: (String?) -> Void = { _ in }

    /// Системный контроллер с обработчиком итога.
    func makeUIViewController(context: Context) -> UIActivityViewController {
        // Контроллер листа.
        let controller = UIActivityViewController(activityItems: items, applicationActivities: nil)
        controller.completionWithItemsHandler = { activity, completed, _, _ in
            onComplete(completed ? activity?.rawValue : nil)
        }
        return controller
    }

    /// Лист не меняется после показа.
    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}

#if DEBUG
#Preview("Поделиться") {
    InlyShareSheet(items: [String("Join my call: https://inly.chat/c/7K2M9QXA")])
}
#endif
