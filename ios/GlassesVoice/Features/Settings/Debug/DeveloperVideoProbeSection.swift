//
//  DeveloperVideoProbeSection.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: раздел «Video loopback (WebRTC)» — кнопки пробы с камерой и с синтетическими кадрами, итог строкой.
//  Зачем: спайк Ф12 плана «Общение» (17.10): видео WebRTC и изоляция звука проверяются на iPhone пультом.
//  Связи: VideoProbeViewModel, DeveloperSettingsSections.
//

#if DEBUG && VIDEO_CALLS
import SwiftUI

/// Раздел пробы видео.
struct DeveloperVideoProbeSection: View {
    /// Модель пробы (живёт, пока открыт раздел).
    @State private var viewModel = VideoProbeViewModel()

    /// Кнопки и итог.
    var body: some View {
        Section {
            Button("Loopback with the camera, 5 s") { viewModel.run(camera: true) }
                .disabled(viewModel.isRunning)
            Button("Loopback with synthetic frames, 5 s") { viewModel.run(camera: false) }
                .disabled(viewModel.isRunning)
            Text(viewModel.resultText)
                .inlyFont(.footnote)
                .foregroundStyle(InlyColor.textSecondary)
                .accessibilityIdentifier("debug.videoProbe.result")
        } header: {
            Text("Video loopback (WebRTC)")
        }
    }
}

#Preview("Проба видео") {
    Form {
        DeveloperVideoProbeSection()
    }
    .preferredColorScheme(.dark)
}
#endif
