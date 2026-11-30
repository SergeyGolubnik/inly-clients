//
//  PickedMovie.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: видео из галереи (PhotosPicker) временным файлом — копия, которую можно сжать и отправить.
//  Зачем: Ф9b — галерея отдаёт видео файлом только через Transferable с FileRepresentation.
//  Связи: ContactChatViewModel+Attachments.
//

import CoreTransferable
import UniformTypeIdentifiers

/// Видео из галереи.
struct PickedMovie: Transferable {
    /// Временный файл.
    let url: URL

    /// Видео → копия во временной папке.
    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(contentType: .movie) { movie in SentTransferredFile(movie.url) } importing: { received in
            // Копия с расширением источника.
            let copy = FileManager.default.temporaryDirectory.appendingPathComponent("picked-\(UUID().uuidString).\(received.file.pathExtension)")
            try FileManager.default.copyItem(at: received.file, to: copy)
            return PickedMovie(url: copy)
        }
    }
}
