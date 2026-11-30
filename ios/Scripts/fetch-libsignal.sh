#!/bin/bash
# Нативная часть libsignal для iOS (C-0049, ADR-059): официальная сборка Signal v0.86.5 → Vendor/LibSignalClient/SignalFfi.xcframework (arm64; Intel-симулятор не поддерживается).
# Запуск: bash ios/Scripts/fetch-libsignal.sh (один раз после клонирования и при смене версии). Архив ~100 МБ, в git не хранится.
set -euo pipefail
VERSION="0.86.5"
SHA256="a3df979aa39b307ac4ef0f3fd59536daab5d6b3f8257c7aefe5f0470625f2582"
HERE="$(cd "$(dirname "$0")/.." && pwd)"
VENDOR="$HERE/Vendor/LibSignalClient"
OUT="$VENDOR/SignalFfi.xcframework"
[ -f "$OUT/.version" ] && [ "$(cat "$OUT/.version")" = "$VERSION" ] && { echo "SignalFfi $VERSION уже на месте"; exit 0; }
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
curl -fsSL -o "$WORK/prebuild.tar.gz" "https://build-artifacts.signal.org/libraries/libsignal-client-ios-build-v$VERSION.tar.gz"
echo "$SHA256  $WORK/prebuild.tar.gz" | shasum -a 256 -c -
tar -xzf "$WORK/prebuild.tar.gz" -C "$WORK"
# Архив — статические библиотеки с LLVM bitcode: xcodebuild -create-xcframework их не распознаёт, поэтому XCFramework
# собирается вручную (та же раскладка и Info.plist, что делает xcodebuild).
rm -rf "$OUT"
for id in ios-arm64 ios-arm64-simulator; do mkdir -p "$OUT/$id/Headers"; cp "$VENDOR/ffi-headers/"* "$OUT/$id/Headers/"; done
cp "$WORK/target/aarch64-apple-ios/release/libsignal_ffi.a" "$OUT/ios-arm64/"
cp "$WORK/target/aarch64-apple-ios-sim/release/libsignal_ffi.a" "$OUT/ios-arm64-simulator/"
cat > "$OUT/Info.plist" <<'PLIST'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
	<key>AvailableLibraries</key>
	<array>
		<dict>
			<key>HeadersPath</key><string>Headers</string>
			<key>LibraryIdentifier</key><string>ios-arm64</string>
			<key>LibraryPath</key><string>libsignal_ffi.a</string>
			<key>SupportedArchitectures</key><array><string>arm64</string></array>
			<key>SupportedPlatform</key><string>ios</string>
		</dict>
		<dict>
			<key>HeadersPath</key><string>Headers</string>
			<key>LibraryIdentifier</key><string>ios-arm64-simulator</string>
			<key>LibraryPath</key><string>libsignal_ffi.a</string>
			<key>SupportedArchitectures</key><array><string>arm64</string></array>
			<key>SupportedPlatform</key><string>ios</string>
			<key>SupportedPlatformVariant</key><string>simulator</string>
		</dict>
	</array>
	<key>CFBundlePackageType</key><string>XFWK</string>
	<key>XCFrameworkFormatVersion</key><string>1.0</string>
</dict>
</plist>
PLIST
echo "$VERSION" > "$OUT/.version"
echo "SignalFfi $VERSION → $OUT"
