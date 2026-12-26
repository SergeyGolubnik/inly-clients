<!-- ЧИТАТЬ КОГДА: меняешь что-либо в protocol/ — каждая правка протокола получает запись здесь. -->
# CHANGELOG протокола Inly
Формат: `версия · дата · что`, новые сверху. Дата — из `date`.

## v0 · 2026-12-25 · C-0126 — свои стикеры
- Внутри E2EE добавлено `sk` — вложение-фото показывается стикером (ADR-115), в пакет истории входит `sticker_emoji`. Маршруты прежние, сервер не меняется. См. e2e.md, history-package.md.

## v0 · 2026-12-25 · C-0125 — автоматический возврат аккаунта
- `PUT`/`DELETE /v1/account/recovery/auto`, в `GET /v1/account/recovery` поле `auto_created_at` (ADR-114). `POST /v1/auth/recover` принимает и авто-ключ, фразу он не гасит. В копии переписки обёртка `type:"auto"`. Схема базы 19.

## v0 · 2026-12-24 · ADR-113 — вход проверяющих магазинов
- v0 · 2026-12-24 · `POST /v1/auth/recover`: фраза из `review_logins` многоразовая. Форма запроса и ответа прежняя, клиенты не меняются. Схема базы 18.

## v0 · 2026-12-23 · C-0117 — SOS близким
- Внутри E2EE добавлено `sos` (ADR-108), входит в пакет истории. В `POST /v1/messages` необязательное открытое `sos: on | off`, только личный чат в конвертах. В пуше сообщения признак `sos` / `inly_sos`. См. e2e.md, push.md.

## v0 · 2026-12-23 · C-0116 — альбомы группы
- Внутри E2EE добавлены сервис album и операция alb. Тихое сообщение группы может нести вложение (`copy`). В пакет истории входит alb. Маршруты прежние. См. groups.md и history-package.md.

## v0 · 2026-12-22 · C-0115 — календарь группы
- Внутри E2EE добавлены сервис calendar и операция cal. В пакет истории входит cal. Маршруты прежние. См. groups.md и history-package.md.

## v0 · 2026-12-22 · C-0121, C-0118 — карточки отметок и геопозиция
- Внутри E2EE добавлены `ar` (ADR-104) и `loc` (ADR-105), оба входят в пакет истории. Маршруты сообщений прежние. См. e2e.md и history-package.md.
- В `/v1/config` необязательное `map_tiles {url, attribution}` (ADR-106): адрес растровых плиток карты для Android и десктопа.

## v0 · 2026-12-22 · C-0119 — удаление аккаунта
- Уточнено действие POST /v1/delete на основном и привязанном устройствах. Повторная регистрация после удаления создаёт новый аккаунт. Формат запроса и ответа сохранён.

## v0 · 2026-12-22 · C-0113 — «Я дома / доехал»
- Уточнены отправка и повтор обычного текста только в конвертах, без новых полей и маршрутов. См. e2e.md и groups.md.

## v0 · 2026-12-21 · C-0112 — покупки в группе
- Внутри E2EE добавлены сервис shopping и операция shop. В пакет истории входит shop. Маршруты прежние. См. groups.md и history-package.md.

## v0 · 2026-12-18 · ADR-084 — правило совместимости на старте
- Для актуальных клиентов разрешены несовместимые изменения без поддержки прежних сборок. Срок и условия в README.md. Эта запись меняет правила разработки, формат запросов и ответов сохранён.

## v0 · 2026-12-18 · C-0082 — резервное отключение прежнего телефона
- Вытеснение через сигналинг при задержке RoomService. После потери членства при возврате в тот же звонок меняется номер identity. Формат билета и поддержка прежних приложений сохранены. См. group-calls.md.

## v0 · 2026-12-17 · C-0081 — отзыв доступа старого телефона к групповым звонкам
- Восстановление по фразе и commit переноса по QR закрывают старые входы без потери членства. В той же комнате числовая часть identity нового телефона меняется независимо от номера libsignal. Форматы сообщений и ответов прежние. См. recovery.md, history-transfer.md и group-calls.md.

## v0 · 2026-12-16 · C-0077 — тихие сообщения групп без «доставлено всем» (ERR-0135)
- v0 · 2026-12-16 · ERR-0135: сервер хранит `silent` (схема 16, `group_messages.silent`); квитанции на тихое не дают «доставлено всем» и нового `seq` — голос больше не возвращается в ленту участникам без конверта (у клиентов был пузырь «🔒 Не удалось расшифровать»). Поля и ответы клиентов не меняются, правка только сервера

## v0 · 2026-12-13 · C-0073 — каналы (Ф0, черновик)
- v0 · 2026-12-13 · Ф1: `features.channels` в `/v1/config`, шаги каналов в `protocol-contract.test.mjs`; сервер — схема 15 (`channel_posts`, `channel_reactions`, `channel_reads`, `channel_key_requests`, колонки канала у `groups`)
- v0 · 2026-12-13 · ADR-080: `channels.md` — `Group.kind`/`comments`/`subscriber_count`/`channel_ep`/`channel_rekey`, роль `subscriber`, `GET /v1/groups?kinds=`, `caps` ∋ `channels`, сервисное `svc: "channel_key"` (`ks`), маршруты `/v1/channels/{id}/posts|epoch|key-requests|read`, кадры `channel_post` и `channel_key_needed`, пуши `channel_post`/`channel_comment`/`channel_key_needed` (`push.md` § «Каналы»), кадр `channel_keys` пакета истории, коды `channels_off`, `channel_epoch_stale`, `channel_comments_off`, `channel_needs_update`, `channel_post_not_found`. Схемы openapi и ws, шаги контрактного теста — в Ф1 вместе с сервером (как C-0051). Старые сборки каналов не видят (нет `kinds`/`caps`)
- v0 · 2026-12-13 · H-0102: схемы openapi (ChannelPost, ChannelPostCreateRequest, ChannelPostEditRequest, ChannelPostsPage, ChannelEpochRequest/Response, ChannelKeyRequests, ChannelKeyRequestsDelete, ChannelReadRequest, ChannelReactionRequest, ChannelPinRequest; `kind`/`comments`/`subscriber_count`/`channel_ep`/`channel_rekey` в Group, роль `subscriber`, `kinds` у GET /v1/groups, `kind` в GroupCreateRequest и GroupJoinPreview, `caps ∋ channels`, 11 операций на 7 маршрутах `/v1/channels*`) и ws (channel_post с seq, channel_key_needed)

## v0 · 2026-12-13 · C-0072 — стикеры
- v0 · 2026-12-13 · ADR-079: поле `st: {p, i, e}` в содержимом (`e2e.md` § «Стикеры»; `text` = эмодзи для старых сборок), `sticker` в `HistoryMessage`, `GET /v1/stickers` (схемы `StickerCatalog`, `StickerPackInfo`) и `GET /v1/stickers/{pack}/{v}.zip` (набор целиком, zip без сжатия — stored). Старые сборки показывают эмодзи текстом

## v0 · 2026-12-11 · C-0071 — групповые звонки
- v0 · 2026-12-11 · ADR-078: `group-calls.md`; `POST /v1/groups/{id}/calls`, `GET /v1/groups/{id}/calls/active`, `POST /v1/group-calls/{id}/join|decline|leave` (схемы `GroupCall`, `GroupCallJoin`, `GroupCallActive`, `GroupCallCreateRequest`, `GroupCallOk`), кадры `group_call` / `group_call_ended` в `/v1/ws`, пуш `group_call` (VoIP / FCM) и `group_call_missed`, необязательные `only` в `POST /v1/messages` (только с `silent`) и `caps` в `POST /v1/push/register`, сервисное `svc: "call_key"` (`call`, `id`, `k`, `i`; id звонка в `call`, не в `c` — `c` занят голосом), коды `group_call_not_found`, `group_call_ended`, `group_call_full`, `group_call_forbidden`, `group_calls_off`, флаг `features.group_calls` в `/v1/config`, alert `push.group_call.incoming` без VoIP. Старые сборки: звон не получают (нет `caps`), `call_key` пропускают как неизвестный `svc`, кадры — как неизвестный `type`

## v0 · 2026-12-09 · C-0070 — опросы в группах
- v0 · 2026-12-09 · ADR-077: поле `poll` и сервисные `svc: "vote"` / `"poll_close"` в содержимом группы (`groups.md` § «Опросы»), необязательное `silent` в `POST /v1/messages` (sync без пуша; с `deliver_at` — 400), `poll` с `votes`/`closed` в `HistoryMessage`. Старые сборки видят опрос текстом «📊 вопрос», голоса пропускают как неизвестный `svc`

## v0 · 2026-12-08 · C-0069 — отложенные сообщения
- v0 · 2026-12-08 · ADR-076: необязательное `deliver_at` в `POST /v1/messages` (личные и группы), `deliver_at` в `MessageSent` и в `Message` ленты (только свои, до доставки), `POST /v1/messages/{id}/schedule {deliver_at|null}` (перенос / отправить сейчас), коды `bad_deliver_at`, `already_delivered`; `e2e.md`/`groups.md` § «Отложенные сообщения». Получателю до доставки ничего не видно; доставка — новый `seq`, `created_at` = время доставки (срок `dt` идёт с доставки). Сборки без C-0069 на других устройствах отправителя покажут отложенное как отправленное

## v0 · 2026-12-07 · C-0068 — исчезающие сообщения
- v0 · 2026-12-07 · ADR-075: поля `dt` и сервисное `svc: "dt"` в содержимом (`e2e.md` § «Исчезающие сообщения»; `expires_at = created_at + dt`), `Group.disappear_s` и `disappear_by`, `disappear_s` в `PATCH /v1/groups/{id}` (owner/admin, кадр `group_changed`; `groups.md` § «Исчезающие сообщения»), `expires_at`, `service`/`disappear_s` в `HistoryMessage` и `disappear_s` у кадра `chat` пакета истории

## v0 · 2026-12-06 · C-0054 — видеокружки
- v0 · 2026-12-06 · ADR-074: поле `vn` в содержимом (`e2e.md` § «Видеокружок»; вложение — обычное `kind: video`, квадрат 400×400, 1–60 с), `video_note` у `attachment` в `HistoryMessage`; сервер и openapi не меняются

## v0 · 2026-12-06 · C-0053 — превью ссылок
- v0 · 2026-12-06 · ADR-073: поле `lp` в содержимом (`e2e.md` § «Превью ссылок»; строит отправитель, картинка — вложение самого сообщения, `img: true`), `link_preview` в `HistoryMessage`; сервер и openapi не меняются

## v0 · 2026-12-05 · C-0052 — упоминания в группах
- v0 · 2026-12-05 · ADR-072: поле `m` в содержимом группы (`groups.md` § «Упоминания»), необязательное `mentions` в `POST /v1/messages` (пуш сквозь «без звука», `mention`/`inly_mention` в пуше группы — `push.md` § Группы), `mentions` в `HistoryMessage`

## v0 · 2026-12-04 · C-0051 — группы (черновик Ф0)
- v0 · 2026-12-05 · C-0051 Ф1: схемы openapi и ws для групп (H-0074) — 23 операции `/v1/groups*` и `/v1/keys/groups/{id}/members/{member_id}` (Группа, участник, заявка, жалоба, квитанция, GroupEnvelope), GroupEnvelope в `POST /v1/messages` и правке, `group_id`/`sender_member_id`/`reactions.members` в `Message`, `group_id`/`member_id` в `/v1/messages/retries`, `group_id` во вложениях, `features.groups`; кадр `group_changed`, `group_id`+`member_id` в кадрах `typing`; шаги контрактного теста групп
- v0 · 2026-12-04 · ADR-071: `protocol/groups.md` — модель, права ролей, маршруты `/v1/groups*`, сообщения группы (`group_id`, конверты `to: member`), жалобы, кадр `group_changed`, кадр `groups` пакета истории; коды `groups_off`, `group_not_found`, `group_forbidden`, `group_full`, `owner_must_transfer`, `group_invite_invalid`. Схемы openapi и ws — вместе с сервером (Ф1)

## v0 · 2026-12-04 · C-0065 — копия в скрытой папке облака
- v0 · 2026-12-05 · ERR-0101: кадр `profile` (своё имя) в пакете переноса и копии; старые читатели его пропускают
- v0 · 2026-12-04 · ERR-0091/0092: кадр `labels` (имена контактов) в пакете переноса и копии; «Стереть данные на этом телефоне» после переноса стирает приложение целиком
- v0 · 2026-12-04 · ADR-070 § «Пересмотр»: место `.inlybak` — iCloud-контейнер `iCloud.chat.inly.messenger` (iOS) и Google Drive `appDataFolder` (Android), копия включена по умолчанию; iPhone ↔ Android без старого телефона — только перенос по QR

## v0 · 2026-12-03 · C-0065 — переписка на новом телефоне
- v0 · 2026-12-03 · ADR-070: `protocol/history-transfer.md`; `POST /v1/account/transfer`, `DELETE …/{id}`, `POST …/{id}/commit`, `GET /v1/auth/transfer/{nonce}`, `POST /v1/auth/transfer/claim`; `kind: transfer` в `/v1/devices/history`; коды `transfer_invalid`, `transfer_pending`, `transfer_expired`; QR `inly://transfer?v=1&k&n&e` (e — одноразовый ключ шифрования пакета); формат копии `.inlybak` в папке, выбранной пользователем (клиенты, сервер не участвует)

## v0 · 2026-12-03 · C-0050 — резервная фраза
- v0 · 2026-12-03 · ADR-069: `protocol/recovery.md`; `GET|PUT|DELETE /v1/account/recovery`, `POST /v1/auth/recover`; коды `recovery_invalid`, `key_in_use`, `recovery_taken`, `phone_only`; токены, выданные до восстановления, — `401 device_revoked`

## v0 · 2026-12-02 · C-0064 — самовосстановление E2E
- v0 · 2026-12-02 · ADR-068: `POST /v1/messages/{id}/retry` (получатель не расшифровал), `GET /v1/messages/retries`, `POST /v1/messages/{id}/reseal` (новый конверт одному устройству, сообщение получает новый seq); схемы MessageRetries, MessageRetryQueued, MessageResealRequest, MessageResealed; e2e.md § «Самовосстановление»

## v0 · 2026-11-30 · C-0061 — привязка только компьютера
- v0 · 2026-11-30 · ADR-064: `POST /v1/devices/link-codes` с не-десктопа — `403 desktop_only`; `link` к не-десктопу — `link_code_invalid`

## v0 · 2026-11-29 · C-0049 — коды безопасности убраны
- v0 · 2026-11-29 · ADR-060: § «Код безопасности» удалён из e2e.md (60 цифр, QR `inly-safety:1:`); API не меняется

## v0 · 2026-11-29 · C-0049 Ф6
- v0 · 2026-11-29 · C-0049 Ф6: порог перехода — флаг `E2E_ONLY`, `features.e2e_only`, ошибка `409 e2e_required` (открытое при ключах у собеседника); без ключей — `peer_outdated`

## v0 · 2026-11-29 · C-0049 Ф5
- v0 · 2026-11-29 · C-0049 Ф5: код безопасности — `protocol/e2e.md` § «Код безопасности» (60 цифр, SHA-512 × 5200, QR `inly-safety:1:`); API не меняется

## v0 · 2026-11-29 · C-0049 Ф3
- v0 · 2026-11-29 · C-0049 Ф3: формат шифрованного вложения уточнён — `attachment {id, key, mime, name, size, chunk}` в содержимом конверта, части по 512 КБ, без `sha256` (целостность — тег GCM каждой части и размер)

## v0 · 2026-11-28 · C-0049 Ф2
- v0 · 2026-11-28 · C-0049 Ф2: сервер реализует e2e.md за флагом `E2E_ENABLED` (по умолчанию выключен); `encrypted` в `AttachmentCreateRequest` и `Attachment`; `envelope` в ленте — только при `features.e2e`

## v0 · 2026-11-28 · C-0049 Ф1
- v0 · 2026-11-28 · C-0049 (ADR-059): сквозное шифрование — `protocol/e2e.md`; ключи `PUT /v1/keys`, `POST /v1/keys/prekeys`, `GET /v1/keys/count`, `GET /v1/keys/contacts/{id}`, `GET /v1/keys/self`; `envelopes` в `POST /v1/messages` и `PATCH /v1/messages/{id}` (text у правки теперь необязателен при envelopes), `envelope` в элементе ленты, `device_no` в `LinkedDevice`, `features.e2e`; коды `e2e_off`, `bad_signature`, `keys_not_found`, `too_many_key_requests`, `devices_mismatch` (`missing`/`extra`); кадры `keys_changed`, `prekeys_low`. Сервер пока не реализует — Ф2

## v0 · 2026-11-28 · C-0044
- v0 · 2026-11-28 · C-0044: подпротоколы сокетов `inly-device-v1` и `inly-call-v1`; прежние `sova-*` сервер принимает от старых сборок и отвечает тем же именем
- v0 · 2026-11-28 · C-0044: страница `/c/<код>` — кнопки Google Play (`referrer=invite=<КОД>`, Android берёт код из Install Referrer) и App Store; API не меняется

## v0 · 2026-11-22 · C-0043
- v0 · 2026-11-22 · C-0043: снимок фото из телефонной книги привязанному устройству — `kind: history|photos` в `POST /v1/devices/history` и в `HistoryTransfer`, `GET /v1/devices/history?kind=`; кадры `photos_request` (в обе стороны), `photos_ready`; формат — `protocol/history-package.md` § «Снимок фото»

## v0 · 2026-11-22 · C-0042
- v0 · 2026-11-22 · C-0042 (ADR-056): своё сообщение в ленте (`direction: out`) несёт `text` устройству учётной записи, которое его не писало, до его квитанции `POST /v1/messages/ack`; вложение своего сообщения живёт, пока его не подтвердили (`DELETE /v1/messages/attachments/{id}`) и получатель, и другие мои устройства
- v0 · 2026-11-22 · C-0042: перенос истории телефон → привязанное устройство — `POST|GET /v1/devices/history`, `DELETE /v1/devices/history/{id}`, `PUT|GET /v1/devices/history/{id}/parts/{n}` (шифротекст, 24 ч), код `history_too_large`; кадры `history_request` (в обе стороны), `history_ready`
- v0 · 2026-11-22 · C-0042: метки с десктопа — кадр `labels_set` (AES-GCM ключом меток, сервер хранит до доставки телефону), необязательный `key_box` в `labels_sync`
- v0 · 2026-11-22 · C-0042: кадр `contacts_changed` — всем устройствам учётной записи после изменения контактов и пригласившему после redeem; пакет истории — `protocol/history-package.md`

## v0 · 2026-11-20 · C-0027
- v0 · 2026-11-20 · C-0027 Ф6: необязательное `ConfigPayload.desktop {version, mac_url, win_url}` (DESKTOP_VERSION) — проверка версии десктопа; страница `GET /download` и файлы `GET /download/<имя>`
- v0 · 2026-11-20 · C-0027 Ф4: кадр канала устройства `call` (`ServerCall {call_id, contact_id, video}`) — входящий звонок онлайн-устройству вместе с пушем; устройство с открытым каналом считается достижимым (десктоп без пушей)
- v0 · 2026-11-20 · C-0027 Ф5 (ADR-054): звонок по ссылке из браузера возвращён — `to: {link: true, code?}`, `label`, `preview_name` снова читаются; `CallCreated.code/url`; 410 `invite_expired` на чужой/истёкший код; `wait_timeout` в `EndReason`; `LinkCall` в `LinkInfo`; новый `POST /v1/guest/join` (`GuestJoinRequest`, `GuestJoin`); код `consent_required`; `guest_origin` (close 4003) снова действует. Не возвращаются: чат гостя, «Позвать снова», ответ по ссылке приложением, блок гостя

## v0 · 2026-11-20 · C-0034
- v0 · 2026-11-20 · C-0034: журнал звонков только на устройстве (ADR-051) — `GET /v1/calls/recent` (operationId `recentCalls`) удалён, 404; схемы `CallRecentList`, `CallRecentItem` удалены; маршрут убран из `errors.json`

## v0 · 2026-11-19 · C-0018-srv
- v0 · 2026-11-19 · C-0011-Ф5: ключ данных пушей `sova` → `inly`, FCM `sova_*` → `inly_*`, категория APNs `sova.message` → `inly.message`; старые клиенты пуши не разберут
- v0 · 2026-11-19 · C-0018-srv: личная ссылка-визитка — `POST /v1/invites {reusable: true}` (повтор → 200 та же ссылка), поле `reusable` в `Invite`, `ActiveInvite`, `LinkContactOwner`, `LinkContactPublic`; погашение личной ссылки код не гасит, `from_label` отдаётся каждый раз; отзыв — прежний `DELETE /v1/invites/{code}`

## v0 · 2026-11-17 · C-0029-srv
- v0 · 2026-11-17 · «Проверка связи» удалена (C-0029): POST /v1/calls/test-ring и to.test → 400/404, нога-эхо убрана
- v0 · 2026-11-17 · C-0029-srv: `POST /v1/calls/test-ring` (operationId `testRing`) удалён — 404; `to: { test: true }` → 400 `bad_request`, `to` — только `{ contact_id }`; схемы `TestRingRequest`, `TestRingResponse` удалены; `POST /v1/calls/test-ring` убран из `errors.json`; `server/lib/echo-leg.mjs` удалён, бинарные кадры звонка (0x01, 0x03) сервер не пересылает никогда; пуш звонка — `caller: contact` всегда (`caller: sova` и `contact_id: null` больше нет)

## v1 · 2026-11-14 · черновик `v1/DRAFT.md` (C-0005, ADR-027): вход по ключу, подписанный /v1/config, пуши без содержимого, звонки только WebRTC, `inly-*` подпротоколы; переносится в схемы по карточкам
- v1 · 2026-11-14 · C-0010-srv: `GET /v1/config` (без токена) → `SignedConfig {payload, signature, key_id}`, payload — `ConfigPayload {version, issued_at, expires_at, min_proto, servers[{url, region, priority}], turn[{url}], features{messages, calls, video, callkit, attachments}, limits{message_max_chars, attachment_max_bytes, call_max_minutes}}`, подпись ECDSA P-256/SHA-256 (DER, base64url) байтов payload; код `config_unavailable` (503); открытые ключи — `config-keys/`; `GET /v1/products` и схема `Products` удалены; фикстуры `config.response`, `config.payload`
- v1 · 2026-11-14 · C-0009-srv: `POST /v1/register` (UUID) удалён; `/v1/auth/challenge`, `/v1/auth/register`, `/v1/auth/token` — вход по ключу P-256; токен `<id>.<exp>.<mac>` на 24 ч; коды `challenge_invalid`, `signature_invalid`, `device_revoked`, `token_expired`; фикстуры `register.*` → `auth.register.*`
- v1 · 2026-11-14 · регистрация открыта всем (ADR-028): `invite_code` в `/v1/auth/register` необязателен, код `invite_required` убран, визитка подхватывается после установки

## v0 · 2026-11-03 · снимок протокола Совы (server/ коммит 8a7b1dd)
- Только мессенджер, «как скопировано»: правда — код `server/lib/*.mjs`, расхождения `server/API.md` с кодом —
  `x-api-md-diff` в `openapi.yaml`.
- `openapi.yaml`: 43 REST-операции (здоровье, регистрация по UUID, удаление данных, фото профиля, приглашения и
  ссылки, контакты и блоки, сообщения и вложения, профиль пушей, звонки 1:1) + описания `/v1/ws` и
  `/v1/calls/{id}/ws`.
- `ws/device.json` (8 кадров), `ws/call.json` (39 кадров, 4 типа бинарных кадров), коды закрытия.
- `errors.json`: 51 код, из них 14 deprecated.
- `push.md`: APNs alert/VoIP и FCM data (`sova`, `sova_*`); Android-пуш сообщения сервер не шлёт.
- `fixtures/`: 22 примера из `android/services/src/test/resources/api-fixtures/`.
- Перевод, биллинг, гость по ссылке, гео-гейт, модерация OpenAI, маркетинг — `deprecated`, уходят в v1 (README).
- v0 · 2026-11-03 · проверки: `scripts/check-protocol.py` (+ `--server`), карта `fixtures/_schemas.json`, сценарий `server/test/protocol-contract.test.mjs` (ADR-023)
- v0 · 2026-11-03 · модерация удалена (ADR-024): `422 message_rejected` (отправка, правка), `422 attachment_rejected` (части вложения) и `message_failed{message_rejected}` в чате гостя больше не возвращаются; коды оставлены в errors.json как удалённые
- v0 · 2026-11-03 · ИИ удалён из сервера (ADR-025, C-0007-srv): перевода в сообщениях и звонках нет — из ответов убраны `translated_text`, `src_lang`, `dst_lang` (Message, MessageSent), `peer_language`, `peer_language_manual` (Contact), `lang`, `inviter_lang` (LinkContactPublic), `translated`, `lang` (LinkCall), `translated`, `free`, `charged_cents` (CallCreated, Call, CallRecentItem, TestRingResponse, кадры `state`/`hello`), `model` (Health); поля запросов перевода (`lang`, `translated_text`, `caller_lang` — больше не обязателен, `translated`, `callee_lang`, `language`, `peer_language`, `ui_language`) принимаются и не читаются; кадры `mode`, `subtitle`, `reserve_warning`, `max_duration_warning`, `error` удалены (клиентские `mode`/`subtitle` сервер пропускает), 0x04 не пересылается; из пушей звонка убраны `translated`, `lang`, `sova_translated`, `sova_lang`; коды `language_unavailable`, `balance_empty`, `balance_low`, `too_many_sessions`, `too_many_open_sessions`, `free_daily_cap`, `translate_off`, `upstream` больше не возвращаются; концы `balance_empty`, `free_limit` убраны из EndReason; `POST /v1/report`, `/v1/translate`, `/v1/messages/{id}/translate` → 404
- v0 · 2026-11-03 · звонков по ссылке и гостя в браузере нет (C-0007-srv): `to.link` и `to.echo` → 400 bad_request, `label`/`preview_name` принимаются и не читаются; из ответов убраны `code`, `url` (CallCreated), `via` (CallRecentItem); схема `LinkCall` удалена — `GET /v1/links/{code}` только для приглашений в контакты; `POST /v1/calls/{id}/answer` — только вызываемый (403), без 400/409/429; блок собеседника звонка — только `kind: contact`; конец `wait_timeout` убран; кадры чата гостя `message`, `message_sent`, `message_failed` удалены, код закрытия 4003 и `leg_active` убраны (4008 — только `replaced`); пуши `push.call.linkOpened`, `push.call.peerBack` (`call_link_opened`, `call_peer_back`) больше не шлются; коды `guest_origin`, `chat_unavailable`, `peer_offline`, `leg_active` больше не возвращаются; фикстуры `calls.request.link`, `calls.response.link`, `links.call.response` удалены, добавлена `calls.response.contact`, `blocks.response` — блок контакта; `/c/{code}` — статичная страница «откройте на телефоне с Inly»
- v0 · 2026-11-03 · без гео-гейта, Cloudflare, маркетинговых пушей и токена владельца (ADR-017, ADR-018, C-0007-srv): `451 geo_blocked` и `storefront` (принимается и не читается) убраны из регистрации, `countries` — из Health; `POST /v1/push/register` отвечает `{ok, authorized}` (без `marketing`), поля согласия и аудитории принимаются и не хранятся; `POST /v1/push/opened` и `/v1/admin/push/*` удалены; ICE — только свой coturn (`STUN_URLS`, `TURN_URLS`), путь видео `turn-cloudflare` убран; `APP_TOKEN` больше не токен; фикстура `push.register.response` обновлена
- v0 · 2026-11-03 · кошелька и покупок нет (C-0007-srv): `RegisterResponse` — только `device_token` (без `balance`, `free_granted`), `device_fingerprint` принимается и не читается (Android без него — не 400); из `MessageSent` убраны `charged_cents`, `balance`, из `Error` — `balance`, схема `Wallet` удалена, из Health — `apple`, `google`; код `free_call_limit` больше не возвращается, предел звонка — `CALL_MAX_MINUTES` (240); добавлен `GET /v1/products` → `Products {features, message_max_chars, attachment_max_bytes}` (флаги функций до `/v1/config` v1); фикстура `register.response.known_fingerprint` удалена
- v0 · 2026-11-03 · `server/API.md` удалён (C-0007-srv): примеры — только `fixtures/`, тесты сервера читают их; README — что удалено из сервера

## 2026-11-17 · C-0012-srv
- Звонки: голос в WebRTC. Сервер не пересылает бинарные кадры звонка контакту (PCM 0x01, видео 0x03); sdp/ice/keyframe — в любом активном звонке; `GET …/ice_servers` — без VIDEO_CALLS_ENABLED; `relay_fallback` всегда false; transport всегда `webrtc`.

## 2026-11-20 · C-0040 (ADR-055)
- Привязанные устройства: `POST /v1/devices/link-codes` (десктоп, код QR `inly-link:<code>`, 120 с), `POST /v1/devices/link` (телефон), `GET /v1/devices`, `DELETE /v1/devices/{id}`; схемы LinkCode, LinkRequest, LinkedDevice, DeviceList.
- Канал устройства: кадры `device_linked`, `device_unlinked`, `call_answered_elsewhere`, `labels_sync` (в обе стороны, LabelsBox ECIES P-256); закрытие `4011 relink`, `1000 unlinked`.
- Коды `already_linked`, `link_code_invalid`, `too_many_devices`, `link_required` (403 непривязанному десктопу), `answered_elsewhere` (409 на answer).
- Привязанное устройство видит учётную запись телефона: те же `contact_id`, лента сообщений с момента привязки; квитанции — на каждое устройство, тело стирается после всех.
- Кадр `labels_request` (привязанное → сервер → телефон): десктоп просит метки на каждом подключении — метки не теряются, пока он переподключается после привязки.
