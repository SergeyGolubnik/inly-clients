//
//  InlyHorizontalPan.swift
//  Inly · Кит / Управление
//
//  Что делает: горизонтальный жест на `UIPanGestureRecognizer`: начинается только если палец пошёл вбок (скорость по x
//  больше, чем по y), тогда отменяет касание под пальцем (кнопка строки не срабатывает); вертикальное движение он не
//  берёт — список прокручивается как обычно.
//  Зачем: 2.0-B, Ф9c, приёмка 15.10 (владелец): свайп строки чата «сложно выловить», а после пары пикселей свайпа всё
//  равно открывался чат — `DragGesture` SwiftUI в `ScrollView` не умеет ни того, ни другого.
//  Связи: InlySwipeRow.
//

import SwiftUI
import UIKit

/// Горизонтальный жест для строки со свайпом.
struct InlyHorizontalPan: UIGestureRecognizerRepresentable {
    /// Палец двигается: сдвиг по x от начала.
    let onChange: (CGFloat) -> Void
    /// Палец отпущен (или жест отменён): итоговый сдвиг и скорость по x.
    let onEnd: (CGFloat, CGFloat) -> Void

    /// Распознаватель с делегатом-координатором.
    func makeUIGestureRecognizer(context: Context) -> UIPanGestureRecognizer {
        // Жест сдвига: отменяет касания под собой, как только начался.
        let pan = UIPanGestureRecognizer()
        pan.delegate = context.coordinator
        return pan
    }

    /// Состояния жеста → сдвиг и конец.
    func handleUIGestureRecognizerAction(_ recognizer: UIPanGestureRecognizer, context: Context) {
        // Положение пальца по x; точка касания запоминается в начале жеста.
        let x = recognizer.location(in: recognizer.view).x
        switch recognizer.state {
        case .began:
            context.coordinator.startX = x
            onChange(0)
        case .changed:
            onChange(x - context.coordinator.startX)
        case .ended, .cancelled, .failed:
            onEnd(x - context.coordinator.startX, recognizer.velocity(in: recognizer.view).x)
        default:
            break
        }
    }

    /// Делегат: решает, начинать ли жест.
    func makeCoordinator(converter: CoordinateSpaceConverter) -> Coordinator {
        Coordinator()
    }

    /// Делегат распознавателя: только горизонтальное движение.
    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        /// Где палец коснулся экрана в начале жеста (x).
        var startX: CGFloat = 0

        /// Начать, если палец идёт вбок сильнее, чем вверх или вниз.
        func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
            guard let pan = recognizer as? UIPanGestureRecognizer else { return false }
            // Скорость в момент решения.
            let velocity = pan.velocity(in: pan.view)
            return abs(velocity.x) > abs(velocity.y)
        }
    }
}
