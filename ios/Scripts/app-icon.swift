#!/usr/bin/env swift
// App icon source (Docs/Design.md, direction D): the owl silhouette from direction B with eye "windows" and pupils,
// inside a round chat bubble outline with a tail at the bottom left, like WhatsApp (owner 16.10: the background is the color
// of the "Start conversation" button, brand accent #63EBC4; the bubble close to the edges, thin outline, the tail outlined too).
// Renders the three iOS 18+ appearances at 1024×1024 into the asset catalog:
//   swift Scripts/app-icon.swift GlassesVoice/Resources/Assets.xcassets/AppIcon.appiconset
// then copy AppIcon-1024.png to GlassesVoiceWatch/Resources/Assets.xcassets/AppIcon.appiconset (the watch has one look).
// Any: mint background, white bubble outline and owl, mint eye windows, ink pupils. Dark: ink background, mint bubble outline and
// owl, mint pupils. Tinted: grayscale mask with a transparent background and transparent windows (iOS tints it).

import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let size = 1024
let outDir = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "."

struct Appearance {
    let file: String
    let background: CGColor?   // nil = transparent
    let silhouette: CGColor    // the bubble ring and the owl
    let window: CGColor?       // nil = cut out (transparent): eye windows, beak and the inside of the bubble
    let pupil: CGColor
}

func rgb(_ hex: UInt32) -> CGColor {
    CGColor(srgbRed: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255,
            blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
}

let appearances = [
    Appearance(file: "AppIcon-1024.png", background: rgb(0x63EBC4), silhouette: rgb(0xFFFFFF), window: rgb(0x63EBC4), pupil: rgb(0x0A1316)),
    Appearance(file: "AppIcon-1024-dark.png", background: rgb(0x0A1316), silhouette: rgb(0x63EBC4), window: rgb(0x0A1316), pupil: rgb(0x63EBC4)),
    Appearance(file: "AppIcon-1024-tinted.png", background: nil, silhouette: rgb(0xFFFFFF), window: nil, pupil: rgb(0xFFFFFF)),
]

// Silhouette in SVG coordinates (y down): tufts, then a half circle for the body.
func silhouettePath() -> CGPath {
    let path = CGMutablePath()
    path.move(to: CGPoint(x: 160, y: 560))
    path.addLine(to: CGPoint(x: 160, y: 150))
    path.addLine(to: CGPoint(x: 400, y: 320))
    path.addLine(to: CGPoint(x: 624, y: 320))
    path.addLine(to: CGPoint(x: 864, y: 150))
    path.addLine(to: CGPoint(x: 864, y: 560))
    let steps = 256
    for i in 1...steps {
        let angle = Double(i) / Double(steps) * Double.pi   // 0 → π through the bottom (y grows downward)
        path.addLine(to: CGPoint(x: 512 + 352 * cos(angle), y: 560 + 352 * sin(angle)))
    }
    path.closeSubpath()
    return path
}

func circle(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) -> CGRect { CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r) }

func beakPath() -> CGPath {
    let path = CGMutablePath()
    path.move(to: CGPoint(x: 482, y: 700))
    path.addLine(to: CGPoint(x: 542, y: 700))
    path.addLine(to: CGPoint(x: 512, y: 760))
    path.closeSubpath()
    return path
}

// Chat bubble like WhatsApp: one outline of the circle and the tail together (owner 16.10: "closer to the edges, thinner lines,
// the tail as an outline too"), the inside is the background; the owl is scaled into the ring.
let bubbleCenter = CGPoint(x: 536, y: 478)
let bubbleRadius: CGFloat = 410            // outer edge of the ring
let ringWidth: CGFloat = 44
let tailFrom: CGFloat = 112                // the tail leaves the circle here (degrees, y down: 90° is the bottom)…
let tailTo: CGFloat = 160                  // …and comes back here
let tailTip = CGPoint(x: 146, y: 884)      // middle of the stroke at the tip
let owlScale: CGFloat = 0.63
let owlCenter = CGPoint(x: 512, y: 531)   // middle of the silhouette in its own coordinates

func pointOnBubble(_ degrees: CGFloat) -> CGPoint {
    let angle = degrees * .pi / 180
    let radius = bubbleRadius - ringWidth / 2   // middle of the stroke
    return CGPoint(x: bubbleCenter.x + radius * cos(angle), y: bubbleCenter.y + radius * sin(angle))
}

// The outline starts at the top of the circle, goes round to the tail, out to the tip and back, and on to the top again:
// both tail corners and the tip are inner joins of one stroke (a join at the start of a closed path is not drawn reliably).
func bubblePath() -> CGPath {
    let path = CGMutablePath()
    let steps = 256
    path.move(to: pointOnBubble(270))
    for i in 1...steps { path.addLine(to: pointOnBubble(270 + (tailFrom + 360 - 270) * CGFloat(i) / CGFloat(steps))) }
    path.addLine(to: tailTip)
    path.addLine(to: pointOnBubble(tailTo))
    for i in 1...steps { path.addLine(to: pointOnBubble(tailTo + (270 - tailTo) * CGFloat(i) / CGFloat(steps))) }
    path.closeSubpath()
    return path
}

func render(_ appearance: Appearance) throws {
    let space = CGColorSpace(name: CGColorSpace.sRGB)!
    let alpha: CGImageAlphaInfo = appearance.background == nil ? .premultipliedLast : .noneSkipLast
    guard let context = CGContext(data: nil, width: size, height: size, bitsPerComponent: 8, bytesPerRow: 0,
                                  space: space, bitmapInfo: alpha.rawValue) else { throw NSError(domain: "icon", code: 1) }
    // SVG coordinates: flip so y grows downward.
    context.translateBy(x: 0, y: CGFloat(size))
    context.scaleBy(x: 1, y: -1)
    context.setAllowsAntialiasing(true)
    context.setShouldAntialias(true)

    if let background = appearance.background {
        context.setFillColor(background)
        context.fill(CGRect(x: 0, y: 0, width: size, height: size))
    } else {
        context.clear(CGRect(x: 0, y: 0, width: size, height: size))
    }
    // Bubble outline with the tail; its inside stays the background (or transparent for the tinted mask).
    // The stroke turned into one filled shape: a plain stroke leaves hairline seams at the joins.
    let outline = bubblePath().copy(strokingWithWidth: ringWidth, lineCap: .round, lineJoin: .round, miterLimit: 10).normalized()
    context.setFillColor(appearance.silhouette)
    context.addPath(outline)
    context.fillPath()

    // The owl inside the bubble, in its own coordinates.
    context.saveGState()
    context.translateBy(x: bubbleCenter.x, y: bubbleCenter.y)
    context.scaleBy(x: owlScale, y: owlScale)
    context.translateBy(x: -owlCenter.x, y: -owlCenter.y)
    context.setFillColor(appearance.silhouette)
    context.addPath(silhouettePath())
    context.fillPath()

    // Eye windows and the beak: background color, or cut out for the tinted mask.
    let cutouts = [circle(372, 600, 110), circle(652, 600, 110)]
    if let window = appearance.window {
        context.setFillColor(window)
        for rect in cutouts { context.fillEllipse(in: rect) }
        context.addPath(beakPath())
        context.fillPath()
    } else {
        context.setBlendMode(.clear)
        for rect in cutouts { context.fillEllipse(in: rect) }
        context.addPath(beakPath())
        context.fillPath()
        context.setBlendMode(.normal)
    }
    context.setFillColor(appearance.pupil)
    context.fillEllipse(in: circle(394, 578, 46))
    context.fillEllipse(in: circle(674, 578, 46))
    context.restoreGState()

    guard let image = context.makeImage() else { throw NSError(domain: "icon", code: 2) }
    let url = URL(fileURLWithPath: outDir).appendingPathComponent(appearance.file)
    guard let destination = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil) else {
        throw NSError(domain: "icon", code: 3)
    }
    CGImageDestinationAddImage(destination, image, nil)
    guard CGImageDestinationFinalize(destination) else { throw NSError(domain: "icon", code: 4) }
    print("wrote \(url.path)")
}

for appearance in appearances { try render(appearance) }
