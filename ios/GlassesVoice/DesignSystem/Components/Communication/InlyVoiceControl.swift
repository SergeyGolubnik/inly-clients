//
//  InlyVoiceControl.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: данные и команды записи голосового (или видеокружка, C-0054) для композера: идёт ли запись, закреплена
//  ли «замком», сколько записано, подписи и действия (начать по удержанию, отмена влево, замок вверх, отпустить /
//  отправить); в режиме кружка на кнопке камера вместо микрофона и подпись переключения режима.
//  Зачем: Ф9b — голосовые «как в WhatsApp»; запись ведёт модель экрана, композер только рисует и ловит жест.
//  Связи: InlyComposer, ContactChatViewModel+Voice, ContactChatViewModel+VideoNote.
//

import Foundation

/// Запись голосового в композере.
struct InlyVoiceControl {
    /// Идёт запись.
    var isRecording = false
    /// Запись закреплена «замком» (палец отпущен, запись продолжается).
    var isLocked = false
    /// Сколько записано («0:07»).
    var elapsed = ""
    /// Кнопка пишет видеокружок, а не голосовое: на ней камера (C-0054).
    var videoMode = false
    /// Подпись VoiceOver переключения режима: «Нажми, чтобы переключить на кружок» (C-0054).
    var modeLabel = ""
    /// Подпись VoiceOver микрофона и подсказка коротким касанием.
    let recordLabel: String
    /// «Влево — отмена».
    let cancelHint: String
    /// Подпись VoiceOver «замка».
    let lockLabel: String
    /// Подпись VoiceOver «Удалить запись».
    let deleteLabel: String
    /// Подпись VoiceOver «Отправить».
    let sendLabel: String
    /// Палец лёг на микрофон.
    let onStart: () -> Void
    /// Отмена: влево или корзина.
    let onCancel: () -> Void
    /// Замок: вверх.
    let onLock: () -> Void
    /// Отпустить (без замка) или «Отправить» (с замком).
    let onFinish: () -> Void
}
