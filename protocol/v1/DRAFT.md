<!-- ЧИТАТЬ КОГДА: реализуешь C-0009…C-0012, C-0018 или меняешь protocol/ под v1. -->
# Протокол Inly v1 — черновик (C-0005)
Статус: **черновик**. Он переносится в `openapi.yaml` / `ws/*.json` / `push.md` / `errors.json` по частям: каждая часть
попадает туда в первом коммите своей карточки (`-srv`), с записью в CHANGELOG. До этого правда — v0.
Правила совместимости v0 (README) действуют и тут. v1 — новая мажорная версия: старые сборки Совы не поддерживаем,
поэтому поля с `deprecated` из v0 **удаляются**, а не принимаются молча.

## 0. Общее
- Префикс остаётся `/v1` (у v0 клиентов нет в магазинах: ломать некого). Версию протокола клиент шлёт заголовком
  `Inly-Client: <platform>/<app_version>/<proto>` (`android/1.0.0/1`); сервер отвечает `426 client_outdated`,
  если `proto` ниже `min_proto` из `/v1/config`.
- Время — unix-секунды; id — UUID lower-case; ошибки — `{code, error}` как в v0, `error` — для журнала, не для UI.
- Подписи и ключи — base64url без `=`. Публичный ключ — SPKI DER (P-256). Подпись — ECDSA P-256 SHA-256, DER.

## 1. Вход по ключу устройства (ADR-013) · C-0009
Ключ создаётся на устройстве (Secure Enclave / Android Keystore, неэкспортируемый). Пароля, UUID-как-пароля и
`POST /v1/register` больше нет.

| Запрос | Тело | Ответ |
|---|---|---|
| `POST /v1/auth/challenge` | `{public_key?}` или `{device_id?}` | `{challenge, expires_at}` — 32 байта, живёт 120 с, одноразовый |
| `POST /v1/auth/register` | `{public_key, challenge, signature, platform: ios\|android, name, account_key?, invite_code?}` | `201 {device_id, account_id, token, token_expires_at, contact?: Contact}` |
| `POST /v1/auth/token` | `{device_id, challenge, signature}` | `{token, token_expires_at}` |
| `POST /v1/auth/logout` | — | `{ok}` — токен отозван |

- Подписывается строка `inly-auth-v1\n<challenge>\n<device_id или public_key>` (защита от подмены контекста).
- `token` — непрозрачная строка, **срок 24 ч**; по `401 token_expired` клиент молча делает challenge → token.
  `401 device_revoked` — устройство удалено, только повторная регистрация.
- `account_id` отделён от `device_id` с первого дня: Этап 2 (резервная фраза, второе устройство) добавит
  `POST /v1/auth/devices` без смены схемы. `account_key` — необязательный публичный ключ аккаунта (Этап 2, сейчас не шлётся).
- **Регистрация открыта всем (ADR-028)** — приглашение не нужно. Необязательный `invite_code`: человек пришёл по
  ссылке/QR — код погашается в той же транзакции, ответ содержит контакт пригласившего, пара добавляется сразу.
  Неверный или истёкший код регистрацию не ломает: аккаунт создаётся, в ответе `invite_error`.
- Новые коды: `invite_invalid`, `invite_expired`, `invite_used`, `challenge_invalid`,
  `signature_invalid`, `token_expired`, `device_revoked`, `client_outdated`.
- Лимиты (защита открытой регистрации от спама): challenge — 10/мин на IP, регистрация — 5/ч на IP (`429 rate_limited {retry_after_s}`).

## 2. Конфиг и адреса (ADR-017) · C-0010 — сделано: схемы `SignedConfig`/`ConfigPayload` в openapi.yaml, ADR-031
`GET /v1/config` (без токена) → заменяет `GET /v1/products`:
```json
{ "payload": "<base64url JSON>", "signature": "<ECDSA сервера>", "key_id": "cfg-2026-1" }
```
payload: `{version, issued_at, expires_at, min_proto, servers:[{url, region, priority}], turn:[{url}],
features:{messages, calls, video}, limits:{message_max_chars, attachment_max_bytes, call_max_minutes}}`.
- Открытый ключ конфига зашит в приложение (2 ключа: текущий + запасной). Неподписанный или просроченный — игнор.
- Клиент кэширует последний валидный конфиг, пробует `servers` по `priority`, при сбое — следующий; обновляет раз в 6 ч и при старте.
- Флаги `CALLS_ENABLED` / `MESSAGES_ENABLED` — теперь в `features`; `503 calls_off` и т. п. остаются как защита.

## 3. Пуши (ADR-016) · C-0011
`POST /v1/push/register {channel: apns|apns_voip|fcm|rustore, token, env?: sandbox|production}` — одна запись на
пару (device, channel), `DELETE /v1/push/register {channel}`. Ответ `{ok}`.
- Пуш **без содержимого**: данные — ключ `inly`: `{"inly":{"t":"msg"|"call"|"call_end"|"sync", "call_id"?, "ts"}}`.
  Для `msg` клиент сам идёт в ленту; текст уведомления строится на устройстве (iOS — Notification Service Extension).
- APNs alert для сообщений — `mutable-content: 1`, заглушка «Новое сообщение»; VoIP — только `call`.
- Android получает пуш сообщения (в v0 — только звонки). Ключи `sova`, `sova_*` удаляются.

## 4. Звонки (ADR-015) · C-0012
REST без изменений по форме: `POST /v1/calls {client_id, contact_id, kind: audio|video}`, answer, decline, hangup,
cancel, recent, `GET /v1/calls/{id}/ice_servers` (TURN-учётка на 10 мин, только свой coturn, `turns:…:443`).
Удаляются: `free_limit_warning`, `keyframe`, `video_path`, `peer_degraded` (качество — по статистике WebRTC на клиенте);
бинарные кадры 0x01–0x04 и «Проверка связи» удалены ещё в v0 (C-0012, C-0029).
Сокет `/v1/calls/{id}/ws`, подпротокол **`inly-call-v1`**, только JSON:
- сервер → клиент: `hello`, `state`, `peer_joined`, `peer_restored`, `peer_hold`, `peer_resume`, `peer_mute`,
  `video`, `sdp_offer`, `sdp_answer`, `ice`, `pong`;
- клиент → сервер: `answer`, `decline`, `hangup`, `hold`, `resume`, `mute`, `video`, `sdp_offer`, `sdp_answer`,
  `ice`, `ping`. Один PeerConnection на звонок, голос — Opus, видео добавляется renegotiation (`sdp_offer`).
- Звонящий — offerer; при `peer_restored` новый offer с `iceRestart`.

## 5. Канал устройства
`/v1/ws`, подпротокол **`inly-device-v1`**, токен — вторым подпротоколом (как в v0). Кадры v0 без изменений
(`hello`, `sync`, `typing`, `presence`, `profile`, `pong`); `hello` добавляет `config_version` — клиент
перезапрашивает конфиг, если номер новее. Код закрытия `4001` → токен истёк (идти в `/v1/auth/token`).

## 6. Приглашения и личная ссылка · H-0006, C-0018
- Одноразовые приглашения v0 остаются (`POST/GET/DELETE /v1/invites`, `GET /v1/invites` — новый список активных).
  `GET /v1/links/{code}` → `GET /v1/invites/{code}` (публичная карточка: имя, аватар, срок).
- Личная ссылка-визитка `https://inly.chat/c/<code>`: `GET/POST/DELETE /v1/profile/link` (выдать, перевыпустить, отозвать).
  Открыл уже зарегистрированный → `POST /v1/invites/{code}/redeem` → контакт у обоих. Нет приложения — страница
  `/c/<code>` ведёт в магазин, после установки код подхватывается (deferred link: буфер обмена на iOS по кнопке,
  Install Referrer на Android) и уходит в `register` как `invite_code`. Поделиться — ссылкой, QR, системным «Поделиться».
- Для системных контактов в Contact добавляется `share_url` (`https://inly.chat/u/<contact_public_id>`) — его
  клиент пишет в карточку контакта телефона; сервер его не связывает с телефонной книгой.
- Связка с телефонной книгой (имя и фото из контакта, если у собеседника нет своего аватара) — только на устройстве,
  в протокол не входит (план C-0018).

## 7. Удаляется в v1
`POST /v1/register`, `GET /v1/products`, «Проверка связи» (уже удалена в v0, C-0029), все `deprecated`-поля v0 (перевод, биллинг,
гео, `storefront`, `device_fingerprint`, `label`, `preview_name`, `caller_lang` …), deprecated-коды errors.json,
бинарные кадры звонка, подпротоколы `sova-*`.

## Решения в черновике (Claude, ADR-027)
Токен 24 ч вместо бессрочного; `account_id` отдельно от `device_id`; подписанный конфиг ключом, зашитым в приложение;
регистрация открыта всем, ссылка/QR — способ добавить в контакты (ADR-028, решение владельца 2026-11-14).
