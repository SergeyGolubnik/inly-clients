//
//  VideoRenderTarget.swift
//  Inly · Сервисы / Видео
//
//  Что делает: источник кадров для «экрана» на экране звонка — вью (`RTCMTLVideoView` из кита) подключается и
//  отключается, кадры идут в неё с потока декодера.
//  Зачем: план 2026-10-17-video-calls (Ф5): экран и ViewModel не знают типов WebRTC (сборка без видео их не содержит),
//  а камера и собеседник — разные источники.
//  Связи: VideoRendererHub (реализация), CallVideoControlling, InlyVideoSurface (кит), CallViewModel.
//

import UIKit

/// Источник кадров для вью-«экрана».
@MainActor
protocol VideoRenderTarget: AnyObject {
    /// Подключить вью: кадры пойдут в неё (вью, не умеющая рисовать кадры, пропускается).
    func attach(_ view: UIView)
    /// Отключить вью.
    func detach(_ view: UIView)
}
