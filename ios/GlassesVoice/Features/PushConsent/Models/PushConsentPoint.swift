//
//  PushConsentPoint.swift
//  Inly · Уведомления: лист согласия · Модель
//
//  Что делает: пункты листа согласия на уведомления — что будет приходить.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018): пользователь видит, на что соглашается, до системного запроса;
//  советы и новости — явно (Guideline 4.5.4).
//  Связи: PushConsentPoint+Display (символ и текст), PushConsentViewModel, PushConsentScreen.
//

import Foundation

/// Пункт листа согласия на уведомления.
enum PushConsentPoint: CaseIterable, Hashable, Identifiable {
    /// Отложенные звонок и сообщение ассистента.
    case actions
    /// Советы о возможностях.
    case tips
    /// Новости: редко, днём, не чаще раза в день.
    case news

    /// Идентичность для `ForEach` — сам пункт.
    var id: Self { self }
}
