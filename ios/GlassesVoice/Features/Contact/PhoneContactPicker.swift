//
//  PhoneContactPicker.swift
//  Inly iOS · Features · Contact
//
//  Что делает: системный выбор контакта телефона (CNContactPickerViewController) для «Добавить к существующему».
//  Зачем: C-0018 — запись Inly дописывается к выбранному пользователем контакту; сам выбор прав на контакты не требует.
//  Связи: ContactDetailSheet (`.sheet`), ContactDetailViewModel.saveToPhone(existingIdentifier:).
//

import ContactsUI
import SwiftUI

/// Выбор контакта телефона; `onPick(nil)` — отмена.
struct PhoneContactPicker: UIViewControllerRepresentable {
    let onPick: (String?) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onPick: onPick) }

    func makeUIViewController(context: Context) -> UINavigationController {
        // Пикер нельзя показывать встроенным — оборачиваем в контейнер и показываем его поверх.
        let host = UINavigationController()
        host.setNavigationBarHidden(true, animated: false)
        DispatchQueue.main.async {
            let picker = CNContactPickerViewController()
            picker.delegate = context.coordinator
            host.present(picker, animated: true)
        }
        return host
    }

    func updateUIViewController(_ controller: UINavigationController, context: Context) {}

    final class Coordinator: NSObject, CNContactPickerDelegate {
        let onPick: (String?) -> Void
        init(onPick: @escaping (String?) -> Void) { self.onPick = onPick }

        func contactPicker(_ picker: CNContactPickerViewController, didSelect contact: CNContact) {
            onPick(contact.identifier)
        }

        func contactPickerDidCancel(_ picker: CNContactPickerViewController) {
            onPick(nil)
        }
    }
}
