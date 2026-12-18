<!-- ЧИТАТЬ КОГДА: меняешь ключ подписи /v1/config или зашитые ключи в приложениях. -->
# Ключи подписи `GET /v1/config` (C-0010)

| key_id | Открытый ключ | Где закрытый | Статус |
|---|---|---|---|
| `cfg-2026-1` | `cfg-2026-1.pub` (PEM SPKI) | только сервер: `/opt/inly/config-signing-key.pem` (inly:inly, 600) | текущий |
| — | — | — | место под запасной |

- Закрытый ключ в git, в чат, в логи и на Mac не попадает. Сгенерирован на сервере:
  `openssl ecparam -name prime256v1 -genkey -noout | openssl pkcs8 -topk8 -nocrypt -out config-signing-key.pem`.
- Расширение открытого — `.pub`, не `.pem` (на `*.pem` стоит запрет чтения для ИИ).
- В приложениях открытый ключ зашит как base64 DER SubjectPublicKeyInfo: Android `ConfigKeys.kt`
  (`services/.../config/`), iOS `ConfigKeys.swift` (`Shared/Services/Config/`). Получить:
  `openssl pkey -pubin -in cfg-2026-1.pub -outform DER | base64`.
- Смена ключа: сгенерировать `cfg-YYYY-N` на сервере → открытый сюда и в оба приложения в слот запасного → релиз →
  проверить новый открытый ключ во всех поддерживаемых клиентах (ADR-084) → с подтверждением владельца на сервере
  `CONFIG_KEY_ID=cfg-YYYY-N` и `CONFIG_SIGNING_KEY=<путь>`, перезапуск.
