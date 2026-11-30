# Inly — client source code

Source code of the Inly messenger clients: Android, desktop (Compose Multiplatform, in `android/desktop`) and iOS,
plus the client–server contract in `protocol/`.

Inly uses end-to-end encryption based on [libsignal](https://github.com/signalapp/libsignal) (AGPL-3.0).
That is why the client code is published here under the same license — anyone can check how messages are encrypted.

This repository is a mirror of the released builds. Each commit corresponds to a published app version
(the commit message names the versions). Issues and pull requests are not monitored here.

## Layout

| Path | What |
|---|---|
| `android/` | Android app and desktop app (Kotlin, Jetpack Compose); E2E — `services/.../e2e` |
| `ios/` | iOS app (Swift, SwiftUI); E2E — `GlassesVoice/Services/E2E`, libsignal Swift wrapper — `Vendor/LibSignalClient` |
| `protocol/` | HTTP API (`openapi.yaml`), WebSocket events, error codes, E2E format (`e2e.md`) |

## Building

Builds need your own signing keys and Firebase config (`google-services.json`, `GoogleService-Info.plist`) —
they are not part of this repository. The production server is not included.

## License

GNU Affero General Public License v3.0 — see `LICENSE`.

---

# Inly — исходный код клиентов

Исходники мессенджера Inly для Android, компьютера и iOS и контракт клиент–сервер. Шифрование сообщений —
libsignal (AGPL-3.0), поэтому код клиентов открыт под той же лицензией: любой может проверить, как шифруется переписка.
Репозиторий — зеркало выпущенных сборок; каждый коммит соответствует опубликованной версии.
