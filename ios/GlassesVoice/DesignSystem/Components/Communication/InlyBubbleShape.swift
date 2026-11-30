//
//  InlyBubbleShape.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: контур пузыря сообщения «как в WhatsApp» — скруглённое тело и хвостик у верхнего угла со своей
//  стороны (своё — справа, чужое — слева); без хвостика — то же поле под него, чтобы пузыри стояли ровно.
//  Зачем: владелец 16.10 — «сделай в сообщениях хвостики, они как раз ещё отодвинут пузыри от края».
//  Один замкнутый контур: полупрозрачная заливка своего пузыря не даёт шва между телом и хвостиком.
//  Связи: InlyMessageBubble, InlyEventBubble, InlySize.bubbleTail / bubbleTailHeight, InlyRadius.banner.
//

import SwiftUI

/// Контур пузыря с хвостиком.
struct InlyBubbleShape: Shape {
    /// Сторона хвостика в направлении письма: своё — `.trailing`, чужое — `.leading`.
    var edge: HorizontalEdge
    /// Рисовать хвостик (первый пузырь подряд с этой стороны).
    var hasTail = true
    /// Интерфейс справа налево (ar/he): `.trailing` — слева.
    var rightToLeft = false

    /// Контур в прямоугольнике с полем хвостика.
    func path(in rect: CGRect) -> Path {
        // Хвостик справа на экране: своё слева направо или чужое справа налево.
        let onRight = (edge == .trailing) != rightToLeft
        // Контур строится для хвостика справа и отражается для левого.
        let path = trailingPath(in: CGRect(origin: .zero, size: rect.size))
        // Отражение по горизонтали и перенос в `rect`.
        let flip = onRight ? CGAffineTransform.identity : CGAffineTransform(a: -1, b: 0, c: 0, d: 1, tx: rect.width, ty: 0)
        return path.applying(flip.concatenating(CGAffineTransform(a: 1, b: 0, c: 0, d: 1, tx: rect.minX, ty: rect.minY)))
    }

    /// Контур с хвостиком справа: тело без поля хвостика, острие — в правом верхнем углу `rect`.
    private func trailingPath(in rect: CGRect) -> Path {
        // Тело пузыря.
        let body = CGRect(x: rect.minX, y: rect.minY, width: max(0, rect.width - InlySize.bubbleTail), height: rect.height)
        // Радиус углов (не больше половины тела).
        let radius = min(InlyRadius.banner, body.height / 2, body.width / 2)
        // Низ хвостика на боку тела.
        let tailBottom = min(body.minY + InlySize.bubbleTailHeight, body.maxY - radius)
        var path = Path()
        path.move(to: CGPoint(x: body.minX + radius, y: body.minY))
        if hasTail {
            path.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
            path.addQuadCurve(to: CGPoint(x: body.maxX, y: tailBottom),
                              control: CGPoint(x: body.maxX + InlySize.bubbleTail * 0.4, y: body.minY + InlySize.bubbleTailHeight * 0.4))
        } else {
            path.addArc(tangent1End: CGPoint(x: body.maxX, y: body.minY), tangent2End: CGPoint(x: body.maxX, y: body.maxY), radius: radius)
        }
        path.addArc(tangent1End: CGPoint(x: body.maxX, y: body.maxY), tangent2End: CGPoint(x: body.minX, y: body.maxY), radius: radius)
        path.addArc(tangent1End: CGPoint(x: body.minX, y: body.maxY), tangent2End: CGPoint(x: body.minX, y: body.minY), radius: radius)
        path.addArc(tangent1End: CGPoint(x: body.minX, y: body.minY), tangent2End: CGPoint(x: body.maxX, y: body.minY), radius: radius)
        path.closeSubpath()
        return path
    }
}

#if DEBUG
#Preview("Контур пузыря") {
    VStack(spacing: InlySpacing.s) {
        InlyBubbleShape(edge: .trailing).fill(InlyColor.accent.opacity(InlyOpacity.bannerFill)).frame(width: 200, height: 60)
        InlyBubbleShape(edge: .trailing, hasTail: false).fill(InlyColor.accent.opacity(InlyOpacity.bannerFill)).frame(width: 200, height: 60)
        InlyBubbleShape(edge: .leading).fill(InlyColor.surfaceCard).frame(width: 200, height: 60)
    }
    .inlyPreviewCanvas()
}
#endif
