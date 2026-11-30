//
//  InlySheetScaffold.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Раскладка
//
//  Что делает: каркас модального листа — NavigationStack, ScrollView, столбец с отступом 24 и читаемой шириной,
//  фон экрана, заголовок inline, (по желанию) кнопка закрытия в тулбаре и нижняя панель над клавиатурой; тёмная тема.
//  Зачем: лист согласия и paywall собраны одинаково; подпись и идентификатор кнопки закрытия задаёт вызывающий;
//  панель ввода листа — внутри стека, иначе клавиатура её закрывает (ERR-0252, 16.10).
//  Связи: `InlySpacing`, `.inlyReadableWidth()`, `InlyColor`; согласие, paywall (фаза 4).
//

import SwiftUI

/// Каркас модального листа.
struct InlySheetScaffold<Content: View, BottomBar: View>: View {
    /// Заголовок в навигационной панели (уже локализован).
    let title: String
    /// Промежуток между блоками (18 у согласия, 20 у paywall).
    let spacing: CGFloat
    /// Подпись кнопки закрытия; `nil` — кнопки нет (лист согласия).
    let closeTitle: String?
    /// Идентификатор доступности кнопки закрытия (для UI-тестов).
    let closeIdentifier: String?
    /// Действие кнопки закрытия.
    let onClose: () -> Void
    /// Содержимое столбца.
    let content: Content
    /// Нижняя панель (подпись и «Отправить»): держится над клавиатурой (ERR-0252).
    let bottomBar: BottomBar

    /// Лист с заголовком `title` и нижней панелью `bottomBar`; кнопка закрытия появляется, если задана `closeTitle`.
    init(title: String,
         spacing: CGFloat = InlySpacing.xxl,
         closeTitle: String? = nil,
         closeIdentifier: String? = nil,
         onClose: @escaping () -> Void = {},
         @ViewBuilder content: () -> Content,
         @ViewBuilder bottomBar: () -> BottomBar) {
        self.title = title
        self.spacing = spacing
        self.closeTitle = closeTitle
        self.closeIdentifier = closeIdentifier
        self.onClose = onClose
        self.content = content()
        self.bottomBar = bottomBar()
    }

    /// Навигационный стек с прокручиваемым столбцом.
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: spacing) {
                    content
                }
                .padding(.vertical, InlySpacing.screenPadding)
                .inlyReadableWidth()
            }
            // Поля 5 pt по всему приложению (владелец 15.10) — своей прокрутке.
            .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
            .background(InlyColor.screenBackground)
            // Внутри стека, на прокрутке: снаружи `NavigationStack` листа клавиатура панель не поднимает (ERR-0252).
            .safeAreaInset(edge: .bottom) { bottomBar }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if let closeTitle {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(closeTitle, action: onClose)
                            .accessibilityIdentifier(closeIdentifier ?? closeTitle)
                    }
                }
            }
        }
    }
}

extension InlySheetScaffold where BottomBar == EmptyView {
    /// Лист без нижней панели (согласие, paywall и прочие).
    init(title: String,
         spacing: CGFloat = InlySpacing.xxl,
         closeTitle: String? = nil,
         closeIdentifier: String? = nil,
         onClose: @escaping () -> Void = {},
         @ViewBuilder content: () -> Content) {
        self.init(title: title, spacing: spacing, closeTitle: closeTitle, closeIdentifier: closeIdentifier, onClose: onClose,
                  content: content, bottomBar: { EmptyView() })
    }
}

#if DEBUG
#Preview("Лист с кнопкой закрытия") {
    InlySheetScaffold(title: String("Balance"), closeTitle: String("Close"), closeIdentifier: "previewClose") {
        Text(verbatim: "Balance card").frame(maxWidth: .infinity, alignment: .leading).inlyCard()
        InlyLegalLinks(links: InlyLegalLink.previewLinks)
    }
}

#Preview("Лист без кнопки") {
    InlySheetScaffold(title: String("Before we start"), spacing: InlySpacing.xl) {
        InlyMark(size: InlySize.markHeader)
        Text(verbatim: "Consent").inlyFont(.sheetTitle)
        InlyIconTextRow(symbol: InlySymbol.start, text: String("Speech is processed in the cloud."))
    }
}
#endif
