//
//  GallerySensitivity.swift
//  Inly · Кит «Sova» · Каталог (DEBUG)
//
//  Что делает: демо-перечисление из трёх вариантов для сегментированного выбора.
//  Зачем: `InlySegmentedPicker` обобщён по `CaseIterable`; каталогу и превью нужен вариант без зависимостей от экранов.
//  Связи: `InlyKitGallery`, превью `InlySegmentedPicker`; только DEBUG.
//

#if DEBUG
/// Демо-чувствительность для каталога и превью.
enum GallerySensitivity: CaseIterable, Hashable {
    /// Низкая.
    case low
    /// Средняя.
    case medium
    /// Высокая.
    case high
}
#endif
