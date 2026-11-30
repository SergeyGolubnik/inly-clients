<!-- ЧИТАТЬ КОГДА: нужен пример запроса или ответа для теста DTO или маршрута сервера. -->
# fixtures/ — примеры протокола v0

Происхождение: скопированы 2026-11-03 из `android/services/src/test/resources/api-fixtures/` (тесты DTO Android; туда
они попали из блоков `fixture=` в `server/API.md` Совы), только мессенджер — 22 файла (после C-0007-srv — 19). Каждый проходит по схеме
`openapi.yaml` (строго: лишний ключ — ошибка). Значения вида `<device_token>`, `<app_account_token>`, `<device_fingerprint>`, `<token>` — заглушки (как в блоках `fixture=`
`server/API.md`); в `register.request.android` и `push.register.request.android` образцы значений Android заменены ими —
иначе их ловит `scripts/secret-scan.sh`.

| Файл | Схема (`components.schemas`) |
|---|---|
| `register.request.android`, `register.request.ios` | `RegisterRequest` |
| `register.response` | `RegisterResponse` |
| `delete.response` | `DeleteResponse` |
| `error.unauthorized` | `Error` |
| `invites.request` · `invites.response` · `invites.redeem.response` | `InviteCreateRequest` · `Invite` · `RedeemResponse` |
| `links.contact.response` | `LinkContactPublic` |
| `blocks.response` | `BlockList` (пример — блок контакта) |
| `messages.request` · `messages.response` · `messages.feed` | `MessageSendRequest` · `MessageSent` · `Feed` |
| `push.register.request.android` · `push.register.response` | `PushRegisterRequest` · `PushRegisterResponse` |
| `calls.request.contact` | `CallCreateRequest` |
| `calls.response.contact` · `calls.state.response` · `calls.ice_servers.response` | `CallCreated` · `Call` · `IceServers` |

Не скопированы (вне протокола Inly): `balance*`, `wallet`, `error.balance_empty`, `products`, `google_purchase*`,
`session*`, `usage*`, `search`, `log*`, `report*`, `push.opened*`, `guest.join*`, `messages.translate.response`. Удалены вместе с функциями (C-0007-srv): `calls.request.link`,
`calls.response.link`, `links.call.response` (звонков по ссылке нет); добавлен `calls.response.contact`; `register.response.known_fingerprint` удалён
(бесплатного старта нет); поля перевода и биллинга из примеров убраны.
