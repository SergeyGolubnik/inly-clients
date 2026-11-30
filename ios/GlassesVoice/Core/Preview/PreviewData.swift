//
//  PreviewData.swift
//  Inly · Ядро: превью (DEBUG)
//
//  Что делает: демо-данные холстов Xcode. Реплики разговора и переписка — в `CommunicationPreviewData` и
//  `ChatPreviewData` (те же, что на скриншотах магазина).
//  Зачем: превью показывают экраны в разных состояниях без сети, микрофона, Keychain и Firebase (ADR-0009).
//  Связи: AppContainer+Preview, превью экранов.
//

#if DEBUG
import Foundation

/// Демо-данные превью.
enum PreviewData {
    /// Подпись контакта в превью (пусто — «Без имени»).
    static let contactLabel = "Anna"
}
#endif
