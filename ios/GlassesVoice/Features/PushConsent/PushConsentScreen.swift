//
//  PushConsentScreen.swift
//  Inly · Уведомления: лист согласия
//
//  Что делает: лист «Уведомления» — сова, заголовок, что будет приходить, текст согласия на советы и новости и кнопки
//  «Разрешить» / «Не сейчас»; после «Разрешить» iOS показывает свой запрос.
//  Зачем: владелец 26.09 — «пуш и на него согласие» (ADR-0018). Лист появляется после онбординга и ещё раз через три дня
//  после «Не сейчас» (`PushService`); свайпом не закрывается — ответ нужен явный.
//  Связи: PushConsentViewModel, PushConsentHeader, PushConsentActions, PushConsentPoint(+Display), AppModalsModifier.
//

import SwiftUI

/// Лист согласия на уведомления.
struct PushConsentScreen: View {
    /// Содержимое и команды листа.
    @State private var viewModel: PushConsentViewModel

    /// Лист над сервисом пушей.
    init(push: PushService) {
        _viewModel = State(initialValue: PushConsentViewModel(push: push))
    }

    /// Каркас листа: шапка, пункты, согласие и кнопки.
    var body: some View {
        InlySheetScaffold(title: viewModel.navigationTitle, spacing: InlySpacing.xl) {
            PushConsentHeader(title: viewModel.title)
            ForEach(viewModel.points) { point in
                InlyIconTextRow(symbol: point.symbol, text: point.text)
            }
            PushConsentActions(footer: viewModel.footer, allowTitle: viewModel.allowTitle, laterTitle: viewModel.laterTitle,
                               onAllow: { viewModel.allow() }, onLater: { viewModel.later() })
        }
        .interactiveDismissDisabled()
    }
}

#if DEBUG
#Preview("Уведомления") {
    PushConsentScreen(push: AppContainer.preview().push)
}

#Preview("Уведомления: крупный шрифт") {
    PushConsentScreen(push: AppContainer.preview().push)
        .dynamicTypeSize(.accessibility2)
}
#endif
