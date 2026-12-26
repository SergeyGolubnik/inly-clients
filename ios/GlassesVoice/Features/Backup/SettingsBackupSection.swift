//
//  SettingsBackupSection.swift
//  Inly · Копия переписки · Настройки
//
//  Что делает: раздел «Копия переписки» сразу под «Резервной фразой» — флажок, состояние («Копия создаётся…»,
//  «Последняя копия: <дата и время>» или «Копии ещё нет»), причина отказа словами, «Создать копию сейчас»,
//  «Фото и файлы» и «Видео» (только при включённых фото и файлах), подпись под разделом.
//  Зачем: C-0065, ADR-070 — копия в iCloud включается и проверяется человеком в Настройках, рядом с фразой.
//  Связи: ChatBackup (состояние и команды), SettingsScreen, L10n.Backup. Аналог на Android — BackupSettingsSection.kt.
//

import SwiftUI

/// Раздел «Копия переписки».
struct SettingsBackupSection: View {
    /// Копия переписки телефона: состояние и команды.
    @Bindable var backup: ChatBackup

    /// Флажок, состояние, «Создать копию сейчас» и вложения.
    var body: some View {
        Section {
            Toggle(isOn: enabledBinding) {
                Label(L10n.Backup.toggle, sova: InlySymbol.chats)
            }
            .tint(InlyColor.accent)
            if backup.enabled {
                statusRow
                Button(L10n.Backup.now) {
                    Task { await backup.backupNow() }
                }
                .disabled(backup.running)
                Toggle(isOn: mediaBinding) {
                    Text(L10n.Backup.media)
                }
                .tint(InlyColor.accent)
                if backup.options.media {
                    Toggle(isOn: videoBinding) {
                        Text(L10n.Backup.video)
                    }
                    .tint(InlyColor.accent)
                }
            }
        } header: {
            Text(L10n.Backup.header).foregroundStyle(InlyColor.textSecondary)
        } footer: {
            Text(L10n.Backup.footer).foregroundStyle(InlyColor.textSecondary)
        }
    }

    /// Флажок «Копия переписки»: выключение не стирает копию в iCloud.
    private var enabledBinding: Binding<Bool> {
        Binding(get: { backup.enabled }, set: { backup.setEnabled($0) })
    }

    /// «Фото и файлы»: вложения в копии.
    private var mediaBinding: Binding<Bool> {
        Binding(get: { backup.options.media }, set: { on in
            var options = backup.options
            options.media = on
            backup.setOptions(options)
        })
    }

    /// «Видео»: видео среди вложений (видно только при включённых «Фото и файлы»).
    private var videoBinding: Binding<Bool> {
        Binding(get: { backup.options.video }, set: { on in
            var options = backup.options
            options.video = on
            backup.setOptions(options)
        })
    }

    /// Строка состояния: идёт копия, дата последней или «Копии ещё нет»; причина отказа — под ней.
    private var statusRow: some View {
        VStack(alignment: .leading, spacing: InlySpacing.xxs) {
            if backup.running {
                HStack(spacing: InlySpacing.s) {
                    ProgressView()
                    Text(L10n.Backup.running)
                        .inlyFont(.subheadline)
                }
            } else if let lastAt = backup.lastAt {
                Label(L10n.Backup.last(dateText(lastAt)), sova: InlySymbol.retention)
                    .inlyFont(.subheadline)
            } else {
                Text(L10n.Backup.never)
                    .inlyFont(.subheadline)
                    .foregroundStyle(InlyColor.secondaryStyle)
            }
            if let problem = backup.problem, let text = problemText(problem) {
                InlyStatusText(text: text, kind: .warning)
            }
        }
    }

    /// Дата копии на языке телефона: день и время.
    private func dateText(_ date: Date) -> String {
        date.formatted(date: .abbreviated, time: .shortened)
    }

    /// Причина отказа словами; nil — отказа нет или он не показывается.
    private func problemText(_ problem: BackupOutcome) -> String? {
        switch problem {
        case .noAccess: return L10n.Backup.noAccess
        case .noPhrase: return L10n.Backup.noPhrase
        case .failed: return L10n.Backup.failed
        case .saved, .noAccount: return nil
        }
    }
}

#if DEBUG
#Preview("Настройки: копия переписки") {
    Form {
        SettingsBackupSection(backup: AppContainer.preview().chatBackup)
    }
    .inlyFormBackdrop()
    .preferredColorScheme(.dark)
}
#endif
