//
//  InlyVideoSurface.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: «экран» видео звонка — Metal-вью WebRTC (`RTCMTLVideoView`), в которую источник (видео собеседника или
//  своя камера) отдаёт кадры; заполнить кадром (края обрезаются) или вписать, зеркало для своей фронтальной камеры,
//  затемнение сверху и снизу (под шапкой и кнопками звонка); фон — чёрный в обеих темах. Вью подключается к источнику при появлении и отключается при уходе с экрана.
//  В сборке без видео (`VIDEO_CALLS_ENABLED=NO`) — пустая вью.
//  Зачем: план 2026-10-17-video-calls (Ф5): видео собеседника на весь экран и своё превью в углу — один компонент;
//  экран не знает типов WebRTC, только «подключить/отключить».
//  Связи: InlyVideoTile, CallVideoBackdrop, CallViewModel (VideoRenderTarget); `InlyColor.mediaBackground`.
//

import SwiftUI
#if VIDEO_CALLS
import WebRTC
#endif

/// «Экран» видео звонка.
struct InlyVideoSurface: View {
    /// Заполнять кадром (края обрезаются) или вписывать целиком.
    var fills = true
    /// Зеркалить (своя фронтальная камера — как в зеркале).
    var mirrored = false
    /// Затемнить верх и низ: поверх видео читаются имя, таймер, субтитры и кнопки.
    var scrim = false
    /// Вью создана — подключить к источнику кадров.
    let onAttach: (UIView) -> Void
    /// Вью уходит с экрана — отключить.
    let onDetach: (UIView) -> Void

    /// Вью кадров на чёрном фоне.
    var body: some View {
        VideoView(fills: fills, onAttach: onAttach, onDetach: onDetach)
            .scaleEffect(x: mirrored ? -1 : 1, y: 1)
            .overlay {
                if scrim {
                    LinearGradient(colors: [InlyColor.mediaScrim, InlyColor.mediaScrim.opacity(0), InlyColor.mediaScrim.opacity(0), InlyColor.mediaScrim],
                                   startPoint: .top, endPoint: .bottom)
                }
            }
            .background(InlyColor.mediaBackground)
            .accessibilityHidden(true)
    }
}

/// Вью кадров для SwiftUI.
private struct VideoView: UIViewRepresentable {
    /// Заполнять кадром.
    let fills: Bool
    /// Подключить вью к источнику.
    let onAttach: (UIView) -> Void
    /// Отключить вью.
    let onDetach: (UIView) -> Void

    /// Хранит отключение до разборки вью.
    final class Coordinator {
        /// Отключить вью.
        let onDetach: (UIView) -> Void

        /// Координатор с отключением.
        init(onDetach: @escaping (UIView) -> Void) {
            self.onDetach = onDetach
        }
    }

    /// Координатор.
    func makeCoordinator() -> Coordinator {
        Coordinator(onDetach: onDetach)
    }

    /// Metal-вью WebRTC (или пустая без видео в сборке), подключённая к источнику.
    func makeUIView(context: Context) -> UIView {
        #if VIDEO_CALLS
        // Вью кадров WebRTC.
        let view = RTCMTLVideoView(frame: .zero)
        view.videoContentMode = fills ? .scaleAspectFill : .scaleAspectFit
        #else
        // Пустая вью: видео в сборке нет.
        let view = UIView(frame: .zero)
        #endif
        view.clipsToBounds = true
        onAttach(view)
        return view
    }

    /// Заполнение могло смениться.
    func updateUIView(_ view: UIView, context: Context) {
        #if VIDEO_CALLS
        (view as? RTCMTLVideoView)?.videoContentMode = fills ? .scaleAspectFill : .scaleAspectFit
        #endif
    }

    /// Вью уходит — отключить от источника.
    static func dismantleUIView(_ view: UIView, coordinator: Coordinator) {
        coordinator.onDetach(view)
    }
}

#if DEBUG
#Preview("Видео: пустой экран") {
    InlyVideoSurface(onAttach: { _ in }, onDetach: { _ in })
        .frame(height: InlySize.illustrationCanvas)
        .inlyPreviewCanvas()
}
#endif
