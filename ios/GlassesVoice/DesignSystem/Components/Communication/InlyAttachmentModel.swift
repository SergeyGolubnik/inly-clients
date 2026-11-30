//
//  InlyAttachmentModel.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: данные для вида вложения в пузыре — вид (фото, видео, документ, голосовое), миниатюра, пропорции кадра,
//  имя и подпись (размер, длительность), состояние (готово, скачать, передаётся, недоступно) и проигрывание голосового.
//  Зачем: Ф9b — кит рисует вложение, ничего не зная о сервере и файлах (ADR-0009: тексты и картинки приходят готовыми).
//  Связи: InlyAttachmentView, InlyMessageBubble, ChatMessageRow (собирает модель из ChatAttachment).
//

import UIKit

/// Вложение для пузыря.
struct InlyAttachmentModel: Equatable {
    /// Вид.
    enum Kind: Equatable {
        /// Фото, видео, документ, голосовое.
        case photo, video, file, voice
    }

    /// Состояние файла.
    enum State: Equatable {
        /// Файл на телефоне.
        case ready
        /// Можно скачать (касание — скачать).
        case download
        /// Передаётся: доля 0…1 или nil — без доли.
        case transferring(Double?)
        /// Файла нет ни здесь, ни на сервере.
        case gone
    }

    /// Вид.
    let kind: Kind
    /// Миниатюра фото или кадр видео; nil — заглушка.
    var thumbnail: UIImage?
    /// Ширина к высоте кадра (до загрузки — с сервера); nil — квадрат.
    var aspect: CGFloat?
    /// Имя документа или вид («Голосовое сообщение»).
    var title: String?
    /// Подпись: размер, длительность.
    var detail: String
    /// Состояние файла.
    var state: State
    /// Голосовое играет.
    var isPlaying = false
    /// Голосовое: доля проигранного 0…1.
    var playback = 0.0
    /// Голосовое: подпись скорости («1,5×»); nil — без кнопки скорости.
    var speedTitle: String?
    /// Подпись VoiceOver главного действия (открыть, скачать, слушать, пауза).
    var actionLabel = ""
}
