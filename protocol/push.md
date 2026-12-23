<!-- ЧИТАТЬ КОГДА: шлёшь или разбираешь пуш (APNs, PushKit, FCM) на сервере, в Android или iOS. -->
# Пуши протокола v0 (снимок Совы)

Источник — `server/lib/message-service.mjs` (сообщения), `server/lib/call-push.mjs` (звонки), обёртки `apns.mjs`, `fcm.mjs`
(коммит 8a7b1dd). Профиль пушей — `POST /v1/push/register` (openapi.yaml). Маркетинговых пушей нет (C-0007-srv).

## Общее
- **Пуш не несёт ни текста сообщения, ни имён** — только идентификаторы и ключ текста (`loc-key`), который локализует
  приложение. Имя звонящего/отправителя приложение берёт из своей метки контакта по `contact_id`.
- `contact_id` в пуше — id строки контакта **получателя** (его собственной строки о собеседнике).
- Канал выбирается по `platform` профиля: `ios` → APNs, `android` → FCM.
- Пуш сообщения идёт в оба канала (C-0011): iOS — alert APNs (ниже § APNs п. 1), Android — data FCM (§ FCM п. 3).
  После пуша приложение само забирает ленту `GET /v1/messages` (ADR-016).
- Недействительный токен: APNs 410 или `Unregistered | BadDeviceToken | DeviceTokenNotForTopic | ExpiredToken` → профиль
  помечается `invalid_at` (VoIP — `voip_token` стирается); FCM `UNREGISTERED | SENDER_ID_MISMATCH` или `INVALID_ARGUMENT`
  о токене → `invalid_at`. Новый токен в `POST /v1/push/register` снимает пометку.

## APNs (iOS)
Заголовки: `apns-topic` = `APNS_TOPIC` | `chat.inly.messenger` (VoIP — `<topic>.voip`),
`apns-push-type`, `apns-priority: 10`, `apns-id` (UUID), `apns-expiration` и `apns-collapse-id` — как ниже. Окружение —
`environment` профиля; на `400 BadDeviceToken` сервер один раз пробует другое окружение.

### 1. Новое сообщение — alert
Когда: `POST /v1/messages` контакту, если получатель не заблокировал отправителя, у него iOS-профиль с токеном,
`authorized = true`, токен не помечен недействительным, контакт не «Без звука» (`muted`). Заголовки: `alert`,
`apns-collapse-id: msg-<message_id>`, без `apns-expiration`.
```json
{
  "aps": {
    "alert": { "loc-key": "push.message.new" },
    "sound": "default",
    "category": "inly.message",
    "thread-id": "<contact_id>",
    "mutable-content": 1
  },
  "inly": { "link": "messages", "kind": "message", "message_id": "<uuid>", "contact_id": "<uuid> | null" }
}
```
`thread-id` есть только при `contact_id`. `mutable-content: 1` — расширение уведомлений iOS подставляет в заголовок имя контакта с телефона (C-0038; сервер имён не знает). `category: inly.message` — действие «Ответить» (iPhone и часы) шлёт
`POST /v1/messages`. Изменение, удаление, реакция, закреп, квитанции пуша не дают (только `sync` в `/v1/ws`).

### 2. Входящий звонок — VoIP (PushKit)
Когда: `POST /v1/calls` контакту, если на сервере `CALLKIT_ENABLED` и в профиле есть
`voip_token`. Заголовки: `apns-push-type: voip`, `apns-topic: <topic>.voip`, `apns-expiration: 0`, без collapse-id.
Приложение обязано сразу сообщить CallKit о входящем.
```json
{
  "aps": {},
  "inly": {
    "kind": "call", "call_id": "<uuid>", "contact_id": "<uuid> | null",
    "caller": "contact", "video": false
  }
}
```
«Проверки связи» и ноги-эха больше нет (C-0029): `caller` всегда `contact`, `contact_id` — строка получателя.
Полей перевода `translated`, `lang` больше нет (ADR-025, C-0007-srv). VoIP не принят APNs → обычный пуш
`push.call.incoming` (ниже).

### 3. Звонок — alert
Когда: входящий без VoIP (нет `voip_token`, CallKit выключен или VoIP не принят), пропущенный (`ring_timeout`).
Только при `authorized = true`. Заголовки: `alert`, `apns-collapse-id: call-<call_id>`;
`apns-expiration` = сейчас + 60 с — только у `push.call.incoming`.
```json
{
  "aps": { "alert": { "loc-key": "push.call.incoming" }, "sound": "default" },
  "inly": { "link": "communication", "kind": "call", "call_id": "<uuid>" }
}
```
| `loc-key` | Когда |
|---|---|
| `push.call.incoming` | входящий без VoIP («Вам звонят — откройте приложение») |
| `push.call.missed` | вызываемому после `ring_timeout` (CALL_RING_TIMEOUT_S = 45 с) |

`loc-args` в коде предусмотрен, но сейчас не передаётся ни одним пушем.

## FCM (Android)
HTTP v1, только `data` (уведомление строит приложение), все значения — строки:
```json
{ "message": { "fid": "<FID>", "data": { … }, "android": { "priority": "HIGH", "ttl": "60s", "collapse_key": "call-<call_id>" } } }
```
`fid` — если токен — Firebase Installation ID (`^[cdef][A-Za-z0-9_-]{21}$`), иначе поле `token` (старый токен
`…:APA91b…`). `ttl` — только когда у пуша есть срок; без него FCM хранит пуш по умолчанию.

### 1. Входящий звонок — data HIGH, ttl 60 с
Когда: как VoIP на iOS. Шлётся без проверки CallKit; допуск к звонку (`callee_unreachable`) требует FCM на сервере,
токен, `authorized = true` и неотмеченный токен.
```json
{
  "inly_kind": "call", "inly_call_id": "<uuid>", "inly_contact_id": "<uuid> | ''",
  "inly_caller": "contact", "inly_video": "0 | 1", "inly_link": "communication"
}
```
Пустые значения — пустая строка, булевы — `"0"`/`"1"`. Полей перевода `inly_translated`, `inly_lang` больше нет (ADR-025).

### 2. Звонок — data HIGH (тот же `collapse_key`)
```json
{ "inly_kind": "call_missed", "inly_call_id": "<uuid>", "inly_link": "communication" }
```
| `inly_kind` | Когда | `ttl` |
|---|---|---|
| `call_missed` | после `ring_timeout` | нет |

### 3. Новое сообщение — data HIGH, без ttl
Когда: те же условия, что у APNs п. 1 (не блок, токен, `authorized = true`, не помечен, не «Без звука»).
`collapse_key: msg-<message_id>`. Уведомление строит приложение: текст по ключу `push.message.new` из своих ресурсов,
заголовок — метка контакта по `inly_contact_id`; тап открывает чат.
```json
{ "inly_kind": "message", "inly_message_id": "<uuid>", "inly_contact_id": "<uuid> | ''", "inly_link": "messages" }
```

### SOS и отбой (C-0117, ADR-108)
Сообщение с открытым `sos` — тот же пуш п. 1 (APNs) и п. 3 (FCM) с признаком `inly.sos: "on" | "off"` / `inly_sos: "on" | "off"`. Уходит и при
«Без звука» у контакта, при блокировке — нет. Для `on` в APNs ещё `interruption-level: "time-sensitive"`, `relevance-score: 1`,
`sound: "sos.caf"`. `loc-key` остаётся `push.message.new`, текст меняет расширение уведомлений по `sos`. Android показывает `on` в канале на
громкости будильника, `off` снимает его и показывает обычное уведомление. Не больше 3 громких `on` на пару за 10 минут, дальше обычный пуш без признака.

### Группы (C-0051, C-0052)
Сообщение группы: APNs — как п. 1, `thread-id: g:<group_id>`, `inly: {link, kind: "group_message", message_id, group_id, mention?}`;
FCM — `{inly_kind: "group_message", inly_message_id, inly_group_id, inly_link: "messages", inly_mention?}`. Участнику из
`mentions` (ADR-072) — признак `mention: 1` / `inly_mention: "1"` (текст — ключ `push.mention.new` из ресурсов приложения),
и пуш уходит даже при `muted`; остальным с `muted` пуша нет.
iOS: в APNs для упоминания `loc-key` остаётся `push.message.new` (старые сборки), текст меняет расширение уведомлений по `mention`.

### Групповой звонок (C-0071, ADR-078; `group-calls.md` § «Звон»)
Только устройствам с `caps` ∋ `group_call` в профиле пушей, не «без звука», кроме начавшего.
APNs VoIP (заголовки как п. 2) — приложение обязано сразу сообщить CallKit:
```json
{ "aps": {}, "inly": { "kind": "group_call", "call_id": "<uuid>", "group_id": "<uuid>", "video": false, "started_by": "<member_id>" } }
```
FCM — data HIGH, ttl 45 с, `collapse_key: gcall-<call_id>`:
```json
{ "inly_kind": "group_call", "inly_call_id": "<uuid>", "inly_group_id": "<uuid>", "inly_video": "0 | 1", "inly_started_by": "<member_id>", "inly_link": "communication" }
```
Без VoIP (нет `voip_token` или CallKit выключен) — alert `loc-key: push.group_call.incoming`, `inly: {link: "communication", kind: "group_call", call_id, group_id}`, `collapse-id: gcall-<call_id>`.
Пропущенный (звон истёк, не вошёл): FCM `{inly_kind: "group_call_missed", inly_call_id, inly_group_id}`; APNs — alert
`loc-key: push.group_call.missed`, `inly: {kind: "group_call_missed", call_id, group_id}`, `thread-id: g:<group_id>`.
Конец звонка во время звона на iOS — по кадру `group_call_ended` или при следующем входе в приложение (CallKit `reportCall(endedAt:)`).

Вид `call` у alert-пуша тоже есть в таблице кода, но Android-входящий всегда уходит data-пушем из п. 1.

### Каналы (C-0073, ADR-080; `channels.md` § «Пуши»)
Новый пост — участникам канала, кроме написавшего и `muted`: APNs alert `loc-key: push.channel.post`, `thread-id: g:<group_id>`,
`inly: {link: "messages", kind: "channel_post", group_id, post_id}`, `collapse-id: chp-<post_id>`; FCM data HIGH
`{inly_kind: "channel_post", inly_group_id, inly_post_id, inly_link: "messages"}`, `collapse_key: chp-<post_id>`.
Комментарий — автору поста и комментаторам этой ветки (кроме написавшего и `muted`): то же с `kind: channel_comment`,
`loc-key: push.channel.comment`, ещё `parent_id` / `inly_parent_id`.
Запрос ключа — тихий, только устройствам авторов: APNs background (`content-available: 1`, `apns-priority: 5`,
`inly: {kind: "channel_key_needed", group_id}`), FCM data NORMAL `{inly_kind: "channel_key_needed", inly_group_id}`,
`collapse_key: chk-<group_id>`. Старые сборки неизвестный `kind` пропускают (и каналов у них нет — `caps`).

## Удалено (C-0007-srv)
Маркетинговых пушей нет: цепочки по дням установки и рассылок владельца, FCM `sova_title`, `sova_body`, `sova_send`,
`sova_campaign`, APNs `sova: { send, link, campaign }`, `POST /v1/push/opened`, `/v1/admin/push/*` удалены. Поля профиля
`marketing`, `consent_version`, `language`, `languages`, `region`, `timezone` сервер принимает и не хранит.

## План v1 (частично: подпротоколы inly-* — C-0044; поле channel не нужно — сервер знает платформу устройства)
`channel: apns | fcm | rustore` в профиле; пуш только будит, приложение
само забирает новое (ADR-016) — поля перевода убираются.
