//
//  InlyMark.swift
//  Inly · Дизайн-система · Бренд
//
//  Что делает: рисует знак Inly — два облачка переписки внахлёст (значок приложения «Диалог», ADR-035); у второго
//  облачка вырез по контуру цветом фона.
//  Зачем: знак стоит вместо прежней совы на экранах (лист согласия на уведомления, пустой список, аватар без имени,
//  шапка листа, каталог кита) и на системном экране звонка (CallKit, растр через ImageRenderer).
//  Связи: `InlySize.mark*`, `InlyColor.accent`; геометрия — design/icon/v1.svg и android/…/ic_launcher_foreground.xml.
//

import SwiftUI
import UIKit

/// Знак Inly: два облачка переписки, вырез второго — цветом фона.
struct InlyMark: View {
    /// Цвет облачков.
    var fill: Color = InlyColor.accent
    /// Сторона знака, pt.
    var size: CGFloat = InlySize.markInline

    /// Ширина рисунка в сетке 1024 (облачка вместе с хвостиком): по ней знак вписан в квадрат.
    static let art = CGRect(x: 194.1, y: 272, width: 629.9, height: 515.4)
    /// Первое облачко: скруглённый прямоугольник с радиусом 104.
    private static let firstCloud = CGRect(x: 196, y: 272, width: 452, height: 238)
    /// Второе облачко (внахлёст, ниже и правее).
    private static let secondCloud = CGRect(x: 372, y: 438, width: 452, height: 238)
    /// Хвостик первого облачка.
    private static let firstTail: [CGPoint] = [
        CGPoint(x: 226.956, y: 439.722), CGPoint(x: 201.146, y: 610.444), CGPoint(x: 323.337, y: 488.454),
    ]
    /// Хвостик второго облачка.
    private static let secondTail: [CGPoint] = [
        CGPoint(x: 610.663, y: 658.454), CGPoint(x: 732.854, y: 780.444), CGPoint(x: 707.044, y: 609.722),
    ]
    /// Радиус углов облачка в сетке 1024.
    private static let corner: CGFloat = 104
    /// Ширина выреза вокруг второго облачка (зазор между облачками), сетка 1024.
    private static let gap: CGFloat = 88
    /// Обводка хвостика: скруглённые углы треугольника, сетка 1024.
    private static let tailStroke: CGFloat = 14

    /// Знак: первое облачко с хвостиком, вырез, второе облачко с хвостиком.
    var body: some View {
        // Масштаб сетки 1024 к нужному размеру и сдвиг рисунка в центр квадрата.
        let scale = size / Self.art.width
        let offset = CGSize(width: -Self.art.minX * scale,
                            height: (size - Self.art.height * scale) / 2 - Self.art.minY * scale)
        // Контуры знака.
        let firstCloud = Self.cloud(Self.firstCloud, scale: scale, offset: offset)
        let secondCloud = Self.cloud(Self.secondCloud, scale: scale, offset: offset)
        let firstTail = Self.tail(Self.firstTail, scale: scale, offset: offset)
        let secondTail = Self.tail(Self.secondTail, scale: scale, offset: offset)
        let tailStyle = StrokeStyle(lineWidth: Self.tailStroke * scale, lineJoin: .round)
        return ZStack {
            firstCloud.fill(fill)
            firstTail.fill(fill)
            firstTail.stroke(fill, style: tailStyle)
            // Зазор: контур второго облачка вырезается — сквозь него видно фон экрана.
            secondCloud.stroke(fill, style: StrokeStyle(lineWidth: Self.gap * scale, lineJoin: .round))
                .blendMode(.destinationOut)
            secondCloud.fill(fill)
            secondTail.fill(fill)
            secondTail.stroke(fill, style: tailStyle)
        }
        .compositingGroup()
        .frame(width: size, height: size)
        .accessibilityHidden(true)
        // Знак — рисунок, не текст: в арабском и иврите не зеркалится.
        .environment(\.layoutDirection, .leftToRight)
    }

    /// Облачко — скруглённый прямоугольник сетки 1024 в точках кадра.
    private static func cloud(_ box: CGRect, scale: CGFloat, offset: CGSize) -> Path {
        let rect = CGRect(x: box.minX * scale + offset.width, y: box.minY * scale + offset.height,
                          width: box.width * scale, height: box.height * scale)
        return Path(roundedRect: rect, cornerRadius: corner * scale)
    }

    /// Хвостик — треугольник по трём точкам сетки 1024 в точках кадра.
    private static func tail(_ points: [CGPoint], scale: CGFloat, offset: CGSize) -> Path {
        var path = Path()
        for (index, point) in points.enumerated() {
            let mapped = CGPoint(x: point.x * scale + offset.width, y: point.y * scale + offset.height)
            if index == 0 {
                path.move(to: mapped)
            } else {
                path.addLine(to: mapped)
            }
        }
        path.closeSubpath()
        return path
    }
}

extension InlyMark {
    /// Растр знака для системных мест (иконка CallKit): CallKit берёт из картинки только прозрачность.
    @MainActor
    static func image(side: CGFloat = 40) -> UIImage? {
        let renderer = ImageRenderer(content: InlyMark(fill: .white, size: side))
        renderer.scale = 3
        return renderer.uiImage
    }
}

#if DEBUG
#Preview("Знак Inly") {
    HStack(alignment: .bottom, spacing: InlySpacing.l) {
        InlyMark(size: InlySize.markInline)
        InlyMark(size: InlySize.markHeader)
        InlyMark(size: InlySize.markIllustrationSmall)
        InlyMark(fill: InlyColor.textPrimary, size: InlySize.markSession)
    }
    .padding(InlySpacing.screen)
    .background(InlyColor.screenBackground)
}
#endif
