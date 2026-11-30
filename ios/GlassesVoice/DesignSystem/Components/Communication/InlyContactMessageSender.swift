//
//  InlyContactMessageSender.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: «Отправить из контактов» — системный выбор контакта iPhone (только с номером телефона), затем системное
//  окно «Сообщения» с готовым текстом приглашения этому номеру; по закрытию сообщает, ушло ли сообщение. Оба системных
//  окна показывает невидимый UIKit-хозяин (`CNContactPickerViewController` внутри SwiftUI-листа закрывается сам).
//  Зачем: план «Общение» §5 сценарий 4 (хвост Ф4): пригласить человека из телефонной книги в два касания, текст — на
//  языке получателя (его готовит экран).
//  Связи: InviteMyQRView, InviteViewModel; Contacts, MessageUI.
//

import Contacts
import ContactsUI
import MessageUI
import SwiftUI

/// «Отправить из контактов»: выбор контакта и «Сообщения» с текстом.
struct InlyContactMessageSender: UIViewControllerRepresentable {
    /// Итог.
    enum Result: Equatable {
        /// Сообщение ушло.
        case sent
        /// Пользователь передумал (выбор контакта или окно сообщения).
        case cancelled
        /// Сообщения на этом устройстве не отправить (iPad без SIM, симулятор).
        case unavailable
    }

    /// Показать выбор контакта (сбрасывается по закрытию).
    @Binding var isPresented: Bool
    /// Текст сообщения (уже на языке получателя).
    let text: String
    /// Закрыто: итог.
    let onComplete: (Result) -> Void

    /// Сообщения на этом устройстве отправить можно.
    static var canSendText: Bool { MFMessageComposeViewController.canSendText() }

    /// Координатор: делегат выбора контакта и окна сообщения.
    func makeCoordinator() -> Coordinator {
        Coordinator(owner: self)
    }

    /// Невидимый хозяин системных окон.
    func makeUIViewController(context: Context) -> UIViewController {
        UIViewController()
    }

    /// Показ выбора контакта, когда `isPresented` стал true.
    func updateUIViewController(_ host: UIViewController, context: Context) {
        context.coordinator.owner = self
        guard isPresented, host.presentedViewController == nil, !context.coordinator.isShowing else { return }
        guard Self.canSendText else {
            DispatchQueue.main.async {
                isPresented = false
                onComplete(.unavailable)
            }
            return
        }
        context.coordinator.isShowing = true
        // Выбор контакта: только с номером, сразу номер.
        let picker = CNContactPickerViewController()
        picker.delegate = context.coordinator
        picker.displayedPropertyKeys = [CNContactPhoneNumbersKey]
        picker.predicateForEnablingContact = NSPredicate(format: "phoneNumbers.@count > 0")
        picker.predicateForSelectionOfProperty = NSPredicate(format: "key == 'phoneNumbers'")
        context.coordinator.host = host
        // Показ — от верхнего контроллера активной сцены: скрытый хост в окно не попадает, и от него UIKit молча не
        // показывал выбор, а `isShowing` оставался true и глушил следующие нажатия (17.10, ERR-0264).
        Self.topPresenter(from: host).present(picker, animated: true)
    }

    /// Верхний показанный контроллер окна (лист, поверх которого можно показать системный экран): скрытый хост в окно
    /// не попадает (`window == nil`), поэтому окно берётся у активной сцены.
    static func topPresenter(from host: UIViewController) -> UIViewController {
        // Ключевое окно активной сцены.
        let keyWindow = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
            .filter { $0.activationState == .foregroundActive }.flatMap(\.windows).first(where: \.isKeyWindow)
        // Начало — корень окна хоста или ключевого окна (иначе сам хост).
        var top = host.view.window?.rootViewController ?? keyWindow?.rootViewController ?? host
        while let next = top.presentedViewController, !next.isBeingDismissed { top = next }
        return top
    }

    /// Делегаты системных окон.
    final class Coordinator: NSObject, CNContactPickerDelegate, MFMessageComposeViewControllerDelegate {
        /// Текущая версия компонента (текст, привязка, итог).
        var owner: InlyContactMessageSender
        /// Хозяин окон.
        weak var host: UIViewController?
        /// Окна уже показаны.
        var isShowing = false

        /// Координатор компонента.
        init(owner: InlyContactMessageSender) {
            self.owner = owner
        }

        /// Выбран номер — окно «Сообщения» с текстом (после закрытия выбора контакта).
        func contactPicker(_ picker: CNContactPickerViewController, didSelect contactProperty: CNContactProperty) {
            guard let number = (contactProperty.value as? CNPhoneNumber)?.stringValue else { return finish(.cancelled) }
            // Окно сообщения этому номеру.
            let composer = MFMessageComposeViewController()
            composer.messageComposeDelegate = self
            composer.recipients = [number]
            composer.body = owner.text
            DispatchQueue.main.async { [weak self] in
                guard let host = self?.host else { return }
                self?.present(composer, after: host)
            }
        }

        /// Выбор контакта отменён.
        func contactPickerDidCancel(_ picker: CNContactPickerViewController) {
            finish(.cancelled)
        }

        /// Окно сообщения закрыто: ушло или нет.
        func messageComposeViewController(_ controller: MFMessageComposeViewController, didFinishWith result: MessageComposeResult) {
            controller.dismiss(animated: true)
            finish(result == .sent ? .sent : .cancelled)
        }

        /// Окно сообщения — когда выбор контакта закроется окончательно.
        private func present(_ composer: MFMessageComposeViewController, after host: UIViewController) {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { [weak self, weak host] in
                guard let host else { return self?.finish(.cancelled) ?? () }
                InlyContactMessageSender.topPresenter(from: host).present(composer, animated: true)
            }
        }

        /// Итог наружу, привязка сброшена.
        private func finish(_ result: Result) {
            isShowing = false
            owner.isPresented = false
            owner.onComplete(result)
        }
    }
}

#if DEBUG
#Preview("Отправить из контактов: хозяин окон") {
    // Хозяин невидим: превью показывает пустое место под ним.
    InlyContactMessageSender(isPresented: .constant(false), text: String("Join me in Inly"), onComplete: { _ in })
        .frame(height: InlySize.minTapHeight)
        .inlyPreviewCanvas()
}
#endif
