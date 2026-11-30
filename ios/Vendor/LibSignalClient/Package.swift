// swift-tools-version:6.0
//
// LibSignalClient 0.86.5 (Signal Messenger, AGPL-3.0-only) — Swift-исходники как есть из signalapp/libsignal (тег v0.86.5),
// нативная часть — SignalFfi.xcframework из официальной сборки Signal (Scripts/fetch-libsignal.sh, в git не хранится).
// C-0049, ADR-059.

import PackageDescription

let package = Package(
    name: "LibSignalClient",
    platforms: [.iOS(.v13), .macOS(.v10_15)],
    products: [.library(name: "LibSignalClient", targets: ["LibSignalClient"])],
    targets: [
        .binaryTarget(name: "SignalFfi", path: "SignalFfi.xcframework"),
        .target(
            name: "LibSignalClient",
            dependencies: ["SignalFfi"],
            swiftSettings: [.swiftLanguageMode(.v5)],
            linkerSettings: [
                .linkedLibrary("z"),
            ]
        ),
    ]
)
