//
//  ChatGroupCallBanner.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: плашка идущего звонка группы под шапкой чата: значок звонка (или камеры у видеозвонка), «Идёт звонок · N»
//  и кнопка «Войти» — вход в звонок, в котором меня ещё нет (C-0071, ADR-078 п. 7).
//  Зачем: звонок в группе начинается без звонка телефону, поэтому о нём узнают из чата; кнопка нужна и глазам,
//  и VoiceOver (без неё вход — только из системного звона, который в группе приходит не всегда).
//  Связи: ContactChatScreen (вставка сверху, под плашкой закрепа), ContactChatViewModel+GroupCall (GroupCallBanner,
//  joinGroupCall), InlyColor, InlySpacing, InlySymbol; аналог на Android — ChatGroupCallBanner.kt.
//

import SwiftUI

/// Плашка «Идёт звонок · N · Войти».
struct ChatGroupCallBanner: View {
    /// Идущий звонок группы: id, сколько человек в комнате и видео ли это.
    let banner: GroupCallBanner
    /// Подпись кнопки входа («Войти»).
    let joinLabel: String
    /// Войти в звонок.
    let onJoin: () -> Void

    /// Значок, число участников и «Войти».
    var body: some View {
        HStack(spacing: InlySpacing.s) {
            Image(sova: banner.video ? InlySymbol.video : InlySymbol.call)
                .foregroundStyle(InlyColor.accent)
                .accessibilityHidden(true)
            Text(L10n.GroupCall.banner(banner.count))
                .inlyFont(.subheadline)
                .foregroundStyle(InlyColor.textPrimary)
                .lineLimit(1)
            Spacer(minLength: 0)
            Button(joinLabel, action: onJoin)
                .buttonStyle(.inlyPrimary(.compact))
        }
        .padding(.horizontal, InlySpacing.l)
        .padding(.vertical, InlySpacing.xs)
        // Фон экрана без прозрачности: плашка стоит над лентой, и пузыри под ней не должны просвечивать (ERR-0114).
        .frame(maxWidth: .infinity)
        .background(InlyColor.screenBackground)
    }
}

#if DEBUG
#Preview("Идёт звонок") {
    VStack(spacing: InlySpacing.s) {
        ChatGroupCallBanner(banner: GroupCallBanner(callID: "call-1", count: 2, video: false),
                            joinLabel: String("Join"), onJoin: {})
        ChatGroupCallBanner(banner: GroupCallBanner(callID: "call-2", count: 5, video: true),
                            joinLabel: String("Join"), onJoin: {})
    }
    .inlyPreviewCanvas()
}
#endif
