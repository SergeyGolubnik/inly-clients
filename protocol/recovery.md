<!-- ЧИТАТЬ КОГДА: резервная фраза, восстановление учётной записи, C-0050 (ADR-069). -->
# Резервная фраза (C-0050, ADR-069)

Фраза возвращает **учётную запись** (id, контакты, профиль, приглашения) на новый телефон. История переписки не
возвращается — она живёт только на устройствах (ADR-014). Только телефон (`primary`); привязанный компьютер — `403 phone_only`.

## Фраза и ключи
1. Фраза — **BIP39, 12 слов английского словаря** (`protocol/bip39-english.txt`, 2048 слов): 128 бит энтропии `E` + 4 бита
   контрольной суммы (первые биты SHA-256(E)). Ввод: слова в нижнем регистре, разделитель — любые пробелы; неизвестное
   слово или неверная сумма — ошибка на клиенте, на сервер ничего не уходит. Первые 4 буквы слова однозначны — подсказку
   ввода можно строить по ним. Seed BIP39 (PBKDF2) **не используется**: 128 бит случайности растягивать не нужно.
2. Из `E` — HKDF-SHA256 (RFC 5869), `salt = "inly-recovery-v1"` (ASCII):
   - `recovery_id   = HKDF(E, salt, info="id",   16 байт)` — по нему сервер находит учётную запись;
   - `recovery_auth = HKDF(E, salt, info="auth", 32 байта)` — секрет, на сервер уходит только при восстановлении;
   - `verifier      = SHA-256(recovery_auth)` — хранит сервер.
3. Всё в JSON — base64url без `=`. Фразу и `E` клиент **не хранит**: показал → проверил 3 слова → стёр.

## Тестовые векторы (обязательны в тестах Android и iOS)
| Фраза | E (hex) | recovery_id | recovery_auth | verifier |
|---|---|---|---|---|
| `abandon`×11 `about` | `00`×16 | `BavT2acBTGFyiJJP4CJMGg` | `bRicw7dL3FB4ZqlWE7V5wOKwKftsJ-DqxQqDopC8A4I` | `u_cTouRmEt_6zIRm8FZI4dFlq1Dl47jGlIi9T1mwF0I` |
| `legal winner thank year wave sausage worth useful legal winner thank yellow` | `7f`×16 | `xEZyr10sMf-v4AvQ21C1ug` | `fBbC-VQOv9-kUOQtoHw1puna1oOUm_M93-8_68TnDp0` | `xzpfzs9Bd0uOQIrxdnNJ_mJCY4aoZ6wCTZC44V69Qvc` |
| `zoo`×11 `wrong` | `ff`×16 | `4axYYOqeZ6JtsQX7hziGmg` | `it0C-eRUMPeVkB9vc8D0iRpq3_3R52W9utJuW5HI5eA` | `Blqw6J6EVO1CZDzjVz8RZEG_hc3yxR8wzIbCeY8sDFg` |
Ошибка суммы: `abandon`×12 → «неверная фраза».

## Включить, проверить, выключить (телефон, с токеном)
- `PUT /v1/account/recovery {recovery_id, verifier}` → `204`. Новая фраза заменяет прежнюю (старая перестаёт работать).
  Занятый чужой учётной записью `recovery_id` (практически невозможно) → `409 recovery_taken`: создать новую фразу.
- `GET /v1/account/recovery` → `{enabled, created_at|null}` — для экрана настроек.
- `DELETE /v1/account/recovery` → `204` (идемпотентно).

## Восстановление (новый телефон, без токена)
1. Клиент создаёт **новый** ключ устройства P-256 (прежний занят своей учётной записью). Учётную запись, которую телефон
   уже знает, **не удалять**: на iPhone Keychain переживает переустановку, и это может быть восстанавливаемая (ERR-0087);
   пустая просто остаётся со старым ключом и чистится по сроку.
2. `POST /v1/auth/challenge` → `challenge`.
3. `POST /v1/auth/recover {recovery_id, recovery_auth, public_key, challenge, signature, platform}`, где `signature` —
   ECDSA P-256 SHA-256 (DER, base64url) над `inly-recover-v1\n<challenge>\n<public_key>\n<recovery_id>`.
4. Ответ `200 {device_id, account_id, token, token_expires_at}` — как у регистрации; `device_id` прежний (личность телефона).
5. Сразу: `PUT /v1/keys` + prekey (E2E), `POST /v1/push/register`; предложить записать **новую** фразу — прежняя погашена.

Сервер при успехе, в одной транзакции: ключ устройства := новый, `platform` := новая; `revoked_before := now` — токены,
выданные раньше, получают `401 device_revoked`, подпись прежним ключом в `/v1/auth/token` — тоже `device_revoked`;
сокеты прежнего телефона закрываются `4001`; пуш-токены, открытые ключи E2E и prekey устройства стёрты (собеседники
молча строят новый сеанс по новой связке, ADR-060; конверты на старые ключи лечит retry, ADR-068); привязанные
компьютеры отвязаны (как при отвязке: забывают ключ и возвращаются к QR); запись фразы удалена.

Ошибки: `401 recovery_invalid` — нет такого `recovery_id` или `recovery_auth` не подходит (одинаково, сравнение за
постоянное время); `challenge_invalid`, `signature_invalid`; `409 key_in_use` — ключ уже зарегистрирован; `429 rate_limited`
— тот же лимит, что у регистрации, с IP, плюс не больше 10 неудачных попыток на `recovery_id` в час.

## Совместимость
Старые сборки маршрутов не зовут. Старая сборка на прежнем телефоне получает `device_revoked` и, как всегда, молча
регистрирует новую пустую учётную запись — допустимо (ADR-069).
