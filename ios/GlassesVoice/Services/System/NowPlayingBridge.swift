//
//  NowPlayingBridge.swift
//  Inly · Система: «Сейчас играет»
//
//  Что делает: пока идёт разговор, показывает его как элемент «Сейчас играет» (экран блокировки, машина) и
//  принимает кнопки машины и гарнитуры: «играть» — начать разговор, «пауза/стоп» — закончить любую сессию (и
//  перевод), «играть/пауза» — переключить (ERR-0113).
//  Зачем: звук в машине и CarPlay без отдельного разрешения (владелец, 19.09); экранное приложение CarPlay требует
//  разрешения Apple (отдельный запрос, см. Docs/Architecture.md). Заголовок — бренд `Brand.appName` («Inly»,
//  24.09; раньше — локализованное «Sova»).
//  Связи: AppContainer (создаёт), AppCommandRouter (обработчик, NowPlayingHandling), ConversationScreen (update),
//  MediaPlayer, Brand.
//

import Foundation
import MediaPlayer

/// Мост к «Сейчас играет» и удалённым командам медиа.
@MainActor
final class NowPlayingBridge {
    /// Обработчик «Старт/Стоп» (согласие, баланс, потом движок); слабая ссылка — мост не держит контейнер.
    weak var handler: (any NowPlayingHandling)?
    /// Удалённые команды уже зарегистрированы (один раз на процесс — экземпляр создаёт только AppContainer).
    private var registered = false

    /// Регистрирует удалённые команды один раз; что делает кнопка, решает `handler`.
    func configure() {
        guard !registered else { return }
        registered = true
        // Центр удалённых команд системы.
        let center = MPRemoteCommandCenter.shared()
        // Кнопки и их смысл (ERR-0113): «пауза» и «стоп» останавливают любую сессию, «играть» — только старт.
        let actions: [(MPRemoteCommand, (any NowPlayingHandling) -> Void)] = [
            (center.playCommand, { $0.nowPlayingPlay() }),
            (center.pauseCommand, { $0.nowPlayingStop() }),
            (center.stopCommand, { $0.nowPlayingStop() }),
            (center.togglePlayPauseCommand, { $0.nowPlayingToggle() }),
            // Руль, где есть только «вперёд/назад» (25.09): во время разговора — «Закончить».
            (center.nextTrackCommand, { $0.nowPlayingSkip() }),
            (center.previousTrackCommand, { $0.nowPlayingSkip() }),
        ]
        for (command, action) in actions {
            command.isEnabled = true
            command.addTarget { [weak self] _ in
                guard let self, let handler = self.handler else { return .commandFailed }
                action(handler)
                return .success
            }
        }
    }

    /// Показывает разговор живым элементом, пока он идёт, и убирает, когда закончился.
    func update(active: Bool, status: String) {
        // Центр «Сейчас играет» системы.
        let center = MPNowPlayingInfoCenter.default()
        if active {
            center.nowPlayingInfo = [
                MPMediaItemPropertyTitle: Brand.appName,
                MPMediaItemPropertyArtist: status,
                MPNowPlayingInfoPropertyIsLiveStream: true,
                MPNowPlayingInfoPropertyPlaybackRate: 1.0,
            ]
            center.playbackState = .playing
        } else {
            center.nowPlayingInfo = nil
            center.playbackState = .stopped
        }
    }
}
