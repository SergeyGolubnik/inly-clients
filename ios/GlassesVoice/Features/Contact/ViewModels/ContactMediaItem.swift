//
//  ContactMediaItem.swift
//  Inly · Контакт · Модель
//
//  Что делает: вложение чата для «Медиа и файлы»: id сообщения, файл, вид и модель кита (миниатюра, имя, размер).
//  Зачем: Ф9b — сетка фото и видео и список документов и голосовых из файлов на этом iPhone.
//  Связи: ContactMediaViewModel, ContactMediaSheet.
//

import Foundation

/// Вложение в «Медиа и файлы».
struct ContactMediaItem: Identifiable {
    /// Id сообщения.
    let id: String
    /// Файл на телефоне.
    let url: URL
    /// Вид.
    let kind: ChatAttachment.Kind
    /// Модель кита.
    var model: InlyAttachmentModel
}
