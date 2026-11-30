//
//  SettingsViewModel+Notifications.swift
//  Inly · Настройки · Модель экрана
//
//  Что делает: раздел «Уведомления» поверх `PushService` — выключатель «Советы и новости», пояснение по разрешению
//  iOS, ссылка на настройки уведомлений Inly в iOS, системный запрос «Включить уведомления».
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018); отказ от советов и новостей — в приложении (Guideline 4.5.4).
//  Связи: SettingsViewModel (`push`), PushService, SettingsNotificationsSection, L10n.Settings.
//

import UIKit

/// Раздел «Уведомления».
extension SettingsViewModel {
    /// «Советы и новости»: включение без разрешения iOS спрашивает его.
    var isPushTipsEnabled: Bool {
        get { push?.marketing ?? false }
        set { push?.setTips(newValue) }
    }

    /// Пояснение раздела: iOS запретила — об этом, иначе — как приходят советы.
    var notificationsFooter: String {
        push?.permission == .denied ? L10n.Settings.notificationsFooterDenied : L10n.Settings.notificationsFooter
    }

    /// Ссылка на настройки уведомлений Inly в iOS — только когда iOS запретила показ.
    var notificationSettingsURL: URL? {
        guard push?.permission == .denied else { return nil }
        return URL(string: UIApplication.openNotificationSettingsURLString)
    }

    /// iOS ещё не спрашивала про уведомления — строка «Включить уведомления».
    var showsEnableNotifications: Bool { push?.permission == .notDetermined }

    /// «Включить уведомления»: системный запрос.
    func enableNotifications() {
        guard let push else { return }
        Task { await push.requestPermission() }
    }
}
