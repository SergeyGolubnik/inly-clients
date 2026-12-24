//
//  SettingsCommunicationSection.swift
//  Inly · Настройки · Подвью
//
//  Что делает: «Общение» в Настройках — три раздела по смыслу (владелец 19.10), подсказка — под своей строкой:
//  «Профиль» — «Фото профиля» (план 2026-10-15-user-avatar), «Как вас называть?» (имя в приглашениях и ссылках-звонках);
//  «Звонки» — «Начинать звонок на динамике» (иначе у уха, фаза 5);
//  «Сообщения» — «Конфиденциальность в чатах», «Данные и хранилище» (2.0-B, Ф9c; только при включённых сообщениях);
//  «Связанные устройства» — рядом с хранилищем и при выключенных сообщениях (C-0040: устройство учётной записи);
//  «Контакты» — «Заблокированные» и подсказка «Контакты привязаны к этому iPhone».
//  Зачем: имя правится не только при первом приглашении; разблокировать — здесь (план «Общение» §5 сценарии 1, 4, 8).
//  Перевода и кошелька нет (ADR-025) — настроек громкости под переводом и «Переводить» больше нет.
//  Связи: SettingsScreen, BlockedContactsScreen, LinkedDevicesScreen, ContactsStore (имя через привязку), L10n.
//

import SwiftUI

/// Разделы «Общения» в Настройках.
struct SettingsCommunicationSection<Destination: View, PrivacyDestination: View, StorageDestination: View,
                                    DevicesDestination: View, PhotoRow: View>: View {
    /// Имя для приглашений.
    @Binding var displayName: String
    /// Начинать звонок без гарнитуры на громкой связи.
    @Binding var startsOnSpeaker: Bool
    /// Сообщения включены на сервере — показывать их настройки.
    let showsMessages: Bool
    /// Страница «Заблокированные».
    @ViewBuilder let blockedDestination: () -> Destination
    /// Страница «Конфиденциальность в чатах» (Ф9c).
    @ViewBuilder let privacyDestination: () -> PrivacyDestination
    /// Страница «Данные и хранилище» (Ф9b).
    @ViewBuilder let storageDestination: () -> StorageDestination
    /// Страница «Связанные устройства» (C-0040).
    @ViewBuilder let devicesDestination: () -> DevicesDestination
    /// Строка «Фото профиля» (план 2026-10-15-user-avatar) — первой в разделе.
    @ViewBuilder let photoRow: () -> PhotoRow

    /// Разделы по смыслу — профиль, звонки, сообщения, контакты; каждая подсказка — под своей строкой.
    var body: some View {
        Section {
            photoRow()
            VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                TextField(L10n.Invite.nameTitle, text: $displayName, prompt: Text(L10n.Invite.namePrompt))
                    .textInputAutocapitalization(.words)
                    .autocorrectionDisabled(true)
                    // «Готово» вместо «↵»: видно, чем закрыть клавиатуру (ERR-0385).
                    .submitLabel(.done)
                InlyHintText(text: L10n.Invite.nameFootnote)
            }
        } header: {
            Text(L10n.Settings.profileHeader)
        }
        Section {
            hintedToggle(L10n.Communication.settingsStartOnSpeaker, symbol: InlySymbol.speaker, isOn: $startsOnSpeaker,
                         hint: L10n.Communication.settingsStartOnSpeakerFooter)
        } header: {
            Text(L10n.Settings.callsHeader)
        }
        if showsMessages {
            Section {
                NavigationLink(destination: privacyDestination) {
                    Label(L10n.Communication.settingsPrivacy, sova: InlySymbol.privacy)
                }
                NavigationLink(destination: storageDestination) {
                    Label(L10n.Settings.storageTitle, sova: InlySymbol.download)
                }
            } header: {
                Text(L10n.Settings.messagesHeader)
            }
        }
        Section {
            NavigationLink(destination: devicesDestination) {
                Label(L10n.LinkedDevices.title, sova: InlySymbol.phone)
            }
        }
        Section {
            NavigationLink(destination: blockedDestination) {
                Label(L10n.Contact.blockedTitle, sova: InlySymbol.block)
            }
        } header: {
            Text(L10n.Communication.sectionContacts)
        } footer: {
            Text(L10n.Invite.tiedToPhone)
        }
    }

    /// Переключатель с подсказкой прямо под ним.
    private func hintedToggle(_ title: String, symbol: String, isOn: Binding<Bool>, hint: String) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.xxs) {
            Toggle(isOn: isOn) {
                Label(title, sova: symbol)
            }
            .tint(InlyColor.accent)
            InlyHintText(text: hint)
        }
    }
}

#if DEBUG
#Preview("Общение в Настройках") {
    // Имя превью.
    @Previewable @State var name = String("Anna")
    // Громкая связь превью.
    @Previewable @State var speaker = false
    NavigationStack {
        Form {
            SettingsCommunicationSection(displayName: $name, startsOnSpeaker: $speaker, showsMessages: true) {
                Text(L10n.Contact.blockedTitle)
            } privacyDestination: {
                Text(L10n.Communication.settingsPrivacy)
            } storageDestination: {
                Text(L10n.Settings.storageTitle)
            } devicesDestination: {
                Text(L10n.LinkedDevices.title)
            } photoRow: {
                Text(L10n.Communication.settingsPhoto)
            }
        }
    }
    .preferredColorScheme(.dark)
}
#endif
