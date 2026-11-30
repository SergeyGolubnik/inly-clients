//
//  InlyKitGallery.swift
//  Inly · Кит «Sova» · Каталог (DEBUG)
//
//  Что делает: одна вью-каталог всего кита — цвета, шрифты, отступы, радиусы, символы, знак Inly,
//  кнопки и все компоненты с демо-данными.
//  Зачем: владелец открывает превью в Xcode и видит весь кит разом; тест DesignSystemTests рендерит каталог.
//  Связи: все токены и компоненты кита (Shared/DesignSystem, GlassesVoice/DesignSystem); только DEBUG.
//

#if DEBUG
import SwiftUI

/// Каталог кита «Sova».
struct InlyKitGallery: View {
    /// Оборачивать в ScrollView (в тесте рендерится без прокрутки: ImageRenderer не рисует UIKit-прокрутку).
    var scrollable = true

    /// Демо-состояние выбора для сегментированного пикера.
    @State private var sensitivity = GallerySensitivity.medium
    /// Демо-значение поля секрета.
    @State private var secret = ""
    /// Текст поля адреса в каталоге.
    @State private var address = ""

    /// Все цвета кита с именами токенов.
    private static let colors: [(name: String, color: Color)] = [
        ("accent", InlyColor.accent),
        ("screenBackground", InlyColor.screenBackground),
        ("onAccent", InlyColor.onAccent),
        ("onAccentDeep", InlyColor.onAccentDeep),
        ("languageUser", InlyColor.languageUser),
        ("languageOther", InlyColor.languageOther),
        ("surfaceCard", InlyColor.surfaceCard),
        ("surfaceCardStroke", InlyColor.surfaceCardStroke),
        ("surfaceCardCompact", InlyColor.surfaceCardCompact),
        ("progressTrack", InlyColor.progressTrack),
        ("levelMeterInactive", InlyColor.levelMeterInactive),
        ("wordmark", InlyColor.wordmark),
        ("selectionStroke", InlyColor.selectionStroke),
        ("illustrationDevice", InlyColor.illustrationDevice),
        ("textPrimary", InlyColor.textPrimary),
        ("textSecondary", InlyColor.textSecondary),
        ("warning", InlyColor.warning),
        ("error", InlyColor.error),
    ]

    /// Шкала отступов с именами.
    private static let spacings: [(name: String, value: CGFloat)] = [
        ("xxxs", InlySpacing.xxxs), ("xxs", InlySpacing.xxs), ("xs", InlySpacing.xs), ("s", InlySpacing.s),
        ("sm", InlySpacing.sm), ("m", InlySpacing.m), ("ml", InlySpacing.ml), ("l", InlySpacing.l),
        ("xl", InlySpacing.xl), ("xxl", InlySpacing.xxl), ("xxxl", InlySpacing.xxxl), ("screen", InlySpacing.screen),
    ]

    /// Радиусы с именами.
    private static let radii: [(name: String, value: CGFloat)] = [
        ("languageChip", InlyRadius.languageChip), ("capture", InlyRadius.capture),
        ("banner", InlyRadius.banner), ("card", InlyRadius.card),
    ]

    /// Символы интерфейса (без иллюстраций).
    private static let symbols: [String] = [
        InlySymbol.tabConversation, InlySymbol.start, InlySymbol.stop, InlySymbol.talk,
        InlySymbol.look, InlySymbol.settings, InlySymbol.refresh, InlySymbol.swapLanguages, InlySymbol.close,
        InlySymbol.removeItem, InlySymbol.phaseIdle, InlySymbol.phaseConnecting, InlySymbol.phaseListening,
        InlySymbol.phaseThinking, InlySymbol.phaseSpeaking, InlySymbol.headset, InlySymbol.glasses,
        InlySymbol.errorCircle, InlySymbol.errorTriangle, InlySymbol.lowBalance, InlySymbol.retention,
        InlySymbol.otherPerson, InlySymbol.phone, InlySymbol.analytics, InlySymbol.guide, InlySymbol.rate,
        InlySymbol.privacy, InlySymbol.topUp, InlySymbol.delete,
    ]

    /// Каталог с прокруткой или без.
    var body: some View {
        if scrollable {
            ScrollView { catalog }
                .background(InlyColor.screenBackground)
                .preferredColorScheme(.dark)
        } else {
            catalog
                .background(InlyColor.screenBackground)
                .preferredColorScheme(.dark)
        }
    }

    /// Все разделы каталога столбцом.
    private var catalog: some View {
        VStack(alignment: .leading, spacing: InlySpacing.screen) {
            Text(verbatim: "Sova kit").inlyFont(.heroDisplay)
            section("Colors") { colorGrid }
            section("Typography") { typography }
            section("Spacing · Radius") { metrics }
            section("Symbols") { symbolGrid }
            section("Mark") { marks }
            section("Buttons") { buttons }
            section("Labels & text") { labels }
            section("Cards & content") { content }
            section("Controls") { controls }
            section("Talk (2.0)") { communication }
            section("Scaffolds") { scaffolds }
        }
        .padding(InlySpacing.screenPadding)
        .inlyReadableWidth()
    }

    /// Раздел: надзаголовок и содержимое.
    private func section<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            InlyOverlineHeader(title)
            content()
        }
    }

    /// Образцы цветов на фоне экрана с именами токенов.
    private var colorGrid: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 96), spacing: InlySpacing.m)], alignment: .leading, spacing: InlySpacing.m) {
            ForEach(Self.colors, id: \.name) { item in
                VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                    RoundedRectangle(cornerRadius: InlyRadius.languageChip)
                        .fill(item.color)
                        .frame(height: InlySize.phaseSymbolFrame)
                        .overlay(RoundedRectangle(cornerRadius: InlyRadius.languageChip).stroke(InlyColor.surfaceCardStroke))
                    InlyHintText(text: item.name, kind: .meta)
                }
            }
        }
    }

    /// Каждый стиль текста своим именем.
    private var typography: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            ForEach(InlyTextStyle.allCases, id: \.self) { style in
                if style == .phaseSymbol {
                    Image(sova: InlySymbol.phaseListening).inlyFont(style).foregroundStyle(InlyColor.accent)
                } else {
                    Text(verbatim: "\(style)").inlyFont(style)
                }
            }
        }
    }

    /// Отступы полосками и радиусы образцами.
    private var metrics: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            ForEach(Self.spacings, id: \.name) { item in
                HStack(spacing: InlySpacing.s) {
                    Rectangle().fill(InlyColor.accent).frame(width: item.value, height: InlySpacing.s)
                    InlyHintText(text: "\(item.name) \(Int(item.value))", kind: .meta)
                }
            }
            HStack(spacing: InlySpacing.m) {
                ForEach(Self.radii, id: \.name) { item in
                    VStack(spacing: InlySpacing.xxs) {
                        RoundedRectangle(cornerRadius: item.value)
                            .stroke(InlyColor.accent)
                            .frame(width: InlySize.illustrationBadge, height: InlySize.illustrationBadge)
                        InlyHintText(text: item.name, kind: .meta)
                    }
                }
            }
        }
    }

    /// Сетка символов интерфейса.
    private var symbolGrid: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: InlySize.phaseSymbolFrame), spacing: InlySpacing.m)], spacing: InlySpacing.m) {
            ForEach(Self.symbols, id: \.self) { symbol in
                Image(sova: symbol).inlyFont(.headline).foregroundStyle(InlyColor.accent)
            }
        }
    }

    /// Знак Inly в размерах и цветах.
    private var marks: some View {
        HStack(alignment: .bottom, spacing: InlySpacing.m) {
            InlyMark(size: InlySize.markInline)
            InlyMark(size: InlySize.markSession)
            InlyMark(size: InlySize.markHeader)
            InlyMark(size: InlySize.markIllustrationSmall)
            InlyMark(fill: InlyColor.textPrimary, size: InlySize.markHeader)
        }
    }

    /// Все стили кнопок.
    private var buttons: some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            Button {} label: { Label(String("Start conversation"), sova: InlySymbol.start) }
                .buttonStyle(.inlyPrimary)
            Button {} label: { Label(String("Stop"), sova: InlySymbol.stop) }
                .buttonStyle(.inlyDestructive)
            Button {} label: { Text(verbatim: "I agree") }.buttonStyle(.inlyPrimary(.wide))
            Button {} label: { Text(verbatim: "Next") }.buttonStyle(.inlyPrimary(.tall))
            HStack(spacing: InlySpacing.m) {
                Button {} label: { Text(verbatim: "$4.99") }.buttonStyle(.inlyPrimary(.compact))
                Button(String("Reconnect")) {}.buttonStyle(.inlySecondary)
                Button(String("Hide")) {}.buttonStyle(.inlyQuiet)
            }
            Button {} label: { Label(String("Look"), sova: InlySymbol.look) }
                .buttonStyle(.inlySecondary(fullWidth: true))
            Button(String("Not now")) {}.buttonStyle(.inlyQuiet(fullWidth: true))
        }
    }

    /// Метки и текстовые компоненты.
    private var labels: some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            HStack(spacing: InlySpacing.s) {
                InlyBadge(title: String("LIVE"))
                InlyChip(title: String("Popular"))
                InlyChip(title: String("New"), tone: .accent)
            }
            InlyHeroTitle(String("Conversation"), subtitle: String("Talk through any headset.")) {
                InlyStatusText(text: String("Server · ready"), kind: .ok)
            }
            InlyStatusText(text: String("Not configured"), kind: .warning)
            InlyStatusText(text: String("Listening…"))
            InlyHintText(text: String("A hint under a card."))
            InlyHintText(text: String("Session until 14:30"), kind: .meta)
            InlyIconTextRow(symbol: InlySymbol.retention, text: String("Nothing is stored after the session."))
        }
    }

    /// Карточки и содержательные компоненты.
    private var content: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            VStack(alignment: .leading, spacing: InlySpacing.ml) {
                InlyCardHeader(String("Headset"), symbol: InlySymbol.headset) {
                    InlyIconButton(symbol: InlySymbol.refresh, accessibilityLabel: String("Refresh")) {}
                }
                InlyKeyValueRow(key: String("Connection"), value: String("AirPods Pro"))
                InlyKeyValueRow(key: String("Output"), value: String("Headphones"))
            }
            .inlyCard()
            VStack(alignment: .leading, spacing: InlySpacing.m) {
                InlyOverlineHeader(String("Dialogue")) {
                    Button(String("Clear")) {}.buttonStyle(.inlyQuiet).inlyFont(.caption)
                }
                InlyMeterBar(fraction: 0.6)
                InlyMeterBar(fraction: 0.05, isWarning: true)
                HStack(spacing: InlySpacing.sm) {
                    InlyLevelMeter(level: 0.55)
                    Text(verbatim: "Listening").inlyFont(.subheadlineEmphasized)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .inlyCard()
            InlyInlineBanner(symbol: InlySymbol.lowBalance, message: String("Balance $0.50"), actionTitle: String("Top up")) {}
            InlyErrorCard(message: String("Microphone access is off.")) {
                Button(String("Open Settings")) {}
                Button(String("Hide")) {}.buttonStyle(.inlyQuiet)
            }
            InlyErrorCard(message: String("The connection was lost."), dismissLabel: String("Dismiss")) {}
            Text(verbatim: "Compact card (watch)").inlyFont(.caption2).inlyCard(.compact)
            InlyLegalLinks(links: InlyLegalLink.previewLinks)
        }
    }

    /// Элементы управления.
    private var controls: some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            InlySegmentedPicker(title: String("Sensitivity"), selection: $sensitivity) { "\($0)".capitalized }
            HStack(spacing: InlySpacing.xl) {
                InlyIconButton(symbol: InlySymbol.settings, accessibilityLabel: String("Settings")) {}
                InlyIconButton(symbol: InlySymbol.swapLanguages, accessibilityLabel: String("Swap"), style: .bordered) {}
                InlyIconButton(symbol: InlySymbol.removeItem, accessibilityLabel: String("Delete"), style: .muted) {}
            }
            InlySecureField(placeholder: String("sk-…"), text: $secret)
            InlyFormLinkRow(String("How to use the app"), symbol: InlySymbol.guide) {}
            InlyURLField(placeholder: String("https://api.example.com"), text: $address)
            InlyDestructiveFormRow(title: String("Delete my data on the server"), symbol: InlySymbol.removeItem) {}
        }
    }

    /// «Общение» (2.0): аватар, строка контакта, кнопки и баннер звонка, QR, пустое состояние, поле.
    private var communication: some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            HStack(spacing: InlySpacing.l) {
                InlyAvatar(initials: String("AP"))
                InlyAvatar(initials: "", tone: .other)
            }
            InlyContactRow(title: String("Anna Petrova"), subtitle: String("Online recently"), initials: String("AP")) {}
            InlyCallStatusBanner(symbol: InlySymbol.call, message: String("On the call"), tone: .other)
            InlyVideoCaption(speaker: String("Anna"), speakerColor: InlyColor.languageOther, text: String("Hi! All good, thanks."))
            InlyCallControlBar {
                InlyCallControlButton(symbol: InlySymbol.micSlash, title: String("Mute")) {}
                InlyCallControlButton(symbol: InlySymbol.phoneDown, title: String("End"), style: .end) {}
            }
            InlyQRCode(text: String("https://inly.chat/c/7K2M9QXA"), accessibilityLabel: String("QR"), side: InlySize.avatarLarge)
            InlyTextField(title: String("Your name"), text: $address, prompt: String("Inly user"))
            InlyEmptyState(title: String("Your chats will appear here"), subtitle: String("Add your people with a link or QR code")) {
                Button(String("Call by link")) {}.buttonStyle(.inlyPrimary(.wide))
            }
        }
    }

    /// Каркасы экранов и листов (подробнее — в их собственных превью).
    private var scaffolds: some View {
        InlyHintText(text: String("InlyScreenScaffold, InlySheetScaffold — see their own previews."))
    }
}

#Preview("Кит Sova") {
    InlyKitGallery()
}
#endif
