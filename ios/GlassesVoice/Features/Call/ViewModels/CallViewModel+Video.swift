//
//  CallViewModel+Video.swift
//  Inly · Звонок · Модель экрана
//
//  Что делает: видео на экране звонка поверх видеосессии движка — кнопка «Видео» (есть ли и нажата ли), видео
//  собеседника на весь экран, своё превью в углу (зеркало у фронтальной), «Подключаем видео…», баннер «камера
//  запрещена» с «Открыть Настройки»; намерения: камера вкл/выкл, сменить камеру, подключить «экраны».
//  Зачем: план 2026-10-17-video-calls (Ф5): модель не копирует состояние видео — вычисляет поверх него (ADR-0009).
//  Связи: CallViewModel, CallEngine (`video`), CallVideoControlling, VideoRenderTarget, CallActiveView, CallVideoBackdrop.
//

import UIKit

/// Видео на экране звонка.
extension CallViewModel {
    /// Видео звонка (nil — видео нет).
    private var video: (any CallVideoControlling)? { calls.video }

    /// Входящий — видеозвонок (камера звонящего включена с начала).
    var isIncomingVideo: Bool { calls.incoming?.video ?? false }

    /// Кнопка «Видео» на панели: видео в звонке возможно.
    var showsVideoButton: Bool { video != nil }

    /// Моя камера включена (кнопка «Видео» нажата).
    var isCameraOn: Bool { video?.isCameraOn ?? false }

    /// Видео собеседника на весь экран: его камера включена и кадры идут.
    var showsPeerVideo: Bool { (video?.isPeerCameraOn ?? false) && (video?.hasPeerVideo ?? false) }

    /// Своё превью в углу: моя камера включена.
    var showsOwnPreview: Bool { isCameraOn }

    /// Своё превью зеркально (фронтальная камера).
    var mirrorsOwnPreview: Bool { video?.usesFrontCamera ?? true }

    /// «Подключаем видео…»: собеседник включил камеру, кадров ещё нет.
    var videoHint: String? {
        guard let video, video.isPeerCameraOn, !video.hasPeerVideo else { return nil }
        return L10n.Call.videoConnecting
    }

    /// Камера запрещена в Настройках — баннер с «Открыть Настройки».
    var showsCameraDenied: Bool { video?.isCameraDenied ?? false }

    /// «Видео»: камера вкл/выкл.
    func toggleCamera() {
        guard let video else { return }
        video.setCamera(on: !video.isCameraOn)
    }

    /// «Сменить камеру» на своём превью.
    func switchCamera() {
        video?.switchCamera()
    }

    /// «Открыть Настройки» из баннера «камера запрещена».
    func openCameraSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    /// «Экран» собеседника появился — подключить к его кадрам.
    func attachPeerVideo(_ view: UIView) {
        video?.remoteTarget.attach(view)
    }

    /// «Экран» собеседника ушёл.
    func detachPeerVideo(_ view: UIView) {
        video?.remoteTarget.detach(view)
    }

    /// Своё превью появилось — подключить к камере.
    func attachOwnVideo(_ view: UIView) {
        video?.localTarget.attach(view)
    }

    /// Своё превью ушло.
    func detachOwnVideo(_ view: UIView) {
        video?.localTarget.detach(view)
    }
}
