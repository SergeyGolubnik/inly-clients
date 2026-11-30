//
//  InlyDocumentPreview.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: системный просмотр документа (QuickLook: PDF, Word, Excel, текст, архивы — что умеет iOS) с её же
//  «Поделиться» и нашим «Закрыть».
//  Зачем: Ф9b — документы из чата открываются на месте, без своих экранов под каждый формат.
//  Связи: AttachmentViewerScreen.
//

import QuickLook
import SwiftUI

/// Просмотр документа QuickLook.
struct InlyDocumentPreview: UIViewControllerRepresentable {
    /// Файл документа (имя файла — заголовок QuickLook).
    let url: URL
    /// Подпись «Закрыть».
    let closeLabel: String
    /// Закрыть.
    let onClose: () -> Void

    /// Навигация с QuickLook внутри и «Закрыть» слева.
    func makeUIViewController(context: Context) -> UINavigationController {
        let preview = QLPreviewController()
        preview.dataSource = context.coordinator
        preview.navigationItem.leftBarButtonItem = UIBarButtonItem(title: closeLabel, primaryAction: UIAction { _ in onClose() })
        return UINavigationController(rootViewController: preview)
    }

    /// Файл тот же — обновлять нечего.
    func updateUIViewController(_ controller: UINavigationController, context: Context) {}

    /// Источник данных QuickLook.
    func makeCoordinator() -> Coordinator { Coordinator(url: url) }

    /// Один документ для QuickLook.
    final class Coordinator: NSObject, QLPreviewControllerDataSource {
        /// Файл.
        let url: URL

        /// Источник над файлом.
        init(url: URL) {
            self.url = url
        }

        /// Один документ.
        func numberOfPreviewItems(in controller: QLPreviewController) -> Int { 1 }

        /// Документ.
        func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem { url as NSURL }
    }
}

#if DEBUG
#Preview("Документ") {
    InlyDocumentPreview(url: URL(fileURLWithPath: "/tmp/report.pdf"), closeLabel: String("Close")) {}
}
#endif
