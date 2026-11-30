//
//  InlyDocumentPicker.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: системный выбор документа (`UIDocumentPickerViewController`, копия файла в tmp приложения) поверх
//  верхнего экрана — открывается один раз по `isPresented` и живёт сам по себе; выбран — `onPick` (копия после него
//  удаляется), закрыт или смахнут — `isPresented = false`.
//  Зачем: ERR-0244 (16.10) — лист не зависит от перерисовок SwiftUI и отдаёт копию файла (файл iCloud скачивается до
//  выбора). Сброс поиска на iPhone владельца — перезапуск системного сервиса листа на запросе из одной буквы (тысячи
//  совпадений), он не лечится ни этим листом, ни `.fileImporter`.
//  Связи: ChatAttachmentPresentation (чат контакта), ContactChatViewModel.documentPicked.
//
import SwiftUI
import UIKit
import UniformTypeIdentifiers

/// Выбор документа без `.fileImporter`.
struct InlyDocumentPicker: ViewModifier {
    /// Лист показан.
    @Binding var isPresented: Bool
    /// Типы файлов.
    let types: [UTType]
    /// Выбран файл (копия во временной папке; удаляется после вызова).
    let onPick: (Result<URL, Error>) -> Void
    /// Держатель листа UIKit (переживает перерисовки).
    @State private var presenter = Presenter()

    /// Экран и лист по `isPresented`.
    func body(content: Content) -> some View {
        content.onChange(of: isPresented) { _, shown in
            guard shown else { return }
            presenter.present(types: types, onPick: onPick) { isPresented = false }
        }
    }

    /// Лист UIKit и его делегат.
    @MainActor
    final class Presenter: NSObject, UIDocumentPickerDelegate, UIAdaptivePresentationControllerDelegate {
        /// Открытый лист; nil — закрыт.
        private var picker: UIDocumentPickerViewController?
        /// Выбран файл.
        private var onPick: ((Result<URL, Error>) -> Void)?
        /// Лист закрыт.
        private var onDismiss: (() -> Void)?

        /// Показывает лист поверх верхнего экрана; показывать не над чем — сразу «закрыт».
        func present(types: [UTType], onPick: @escaping (Result<URL, Error>) -> Void, onDismiss: @escaping () -> Void) {
            guard picker == nil else { return }
            guard let top = Self.topController() else {
                onDismiss()
                return
            }
            let made = UIDocumentPickerViewController(forOpeningContentTypes: types, asCopy: true)
            made.delegate = self
            made.allowsMultipleSelection = false
            self.onPick = onPick
            self.onDismiss = onDismiss
            picker = made
            top.present(made, animated: true)
            made.presentationController?.delegate = self
        }

        /// Выбран файл: передать и удалить копию.
        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            if let url = urls.first {
                onPick?(.success(url))
                try? FileManager.default.removeItem(at: url)
            }
            finish()
        }

        /// «Отменить».
        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
            finish()
        }

        /// Смахнули вниз.
        func presentationControllerDidDismiss(_ presentationController: UIPresentationController) {
            finish()
        }

        /// Лист закрыт: сброс и `isPresented = false`.
        private func finish() {
            picker = nil
            onPick = nil
            let dismissed = onDismiss
            onDismiss = nil
            dismissed?()
        }

        /// Верхний показанный экран ключевого окна.
        private static func topController() -> UIViewController? {
            let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap(\.windows)
            var top = (windows.first { $0.isKeyWindow } ?? windows.first)?.rootViewController
            while let next = top?.presentedViewController, !next.isBeingDismissed { top = next }
            return top
        }
    }
}

/// Выбор документа на любом экране.
extension View {
    /// Системный выбор документа по `isPresented` (типы `types`; выбран — `onPick`).
    func inlyDocumentPicker(isPresented: Binding<Bool>, types: [UTType], onPick: @escaping (Result<URL, Error>) -> Void) -> some View {
        modifier(InlyDocumentPicker(isPresented: isPresented, types: types, onPick: onPick))
    }
}

#if DEBUG
#Preview("Выбор документа") {
    @Previewable @State var shown = false
    Button(String("Pick")) { shown = true }
        .inlyDocumentPicker(isPresented: $shown, types: [.pdf]) { _ in }
}
#endif
