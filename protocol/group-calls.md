<!-- ЧИТАТЬ КОГДА: групповые звонки (C-0071, ADR-078) — сервер, Android, iOS, десктоп, ТЗ Гермесу по ним. -->
# Групповые звонки (C-0071, ADR-078)
Звонок в группе до 6 участников через свой LiveKit (SFU) с шифрованием кадров из конца в конец. Наш сервер ведёт
звонок (кто начал, кто внутри, когда кончился), выдаёт токен комнаты и звонит участникам; медиа идут через LiveKit,
который видит только зашифрованные кадры. Звонок 1:1 (`/v1/calls`) не меняется.

## Модель
- Звонок `GroupCall {id, group_id, kind: audio|video, started_by: member_id, started_at, ended_at|null, participants: [member_id], max_participants}`.
  Один активный на группу (`ended_at = null`). `participants` — кто сейчас в комнате (по вебхуку LiveKit и `join`/`leave`).
- Комната LiveKit = `id` звонка. Участник комнаты (identity) — **`<member_id>:<device_no>`**, имя — `member_id`;
  `device_id` наружу не уходит. `max_participants` = 6 (`GROUP_CALL_MAX`), пустая комната закрывается через 30 с.
- Входить может только устройство с микрофоном и ключами E2E — телефон (Android, iOS). Десктоп (`linked`) получает
  `403 group_call_forbidden` и показывает «идёт звонок — ответьте с телефона» (webrtc-java без FrameCryptor, ADR-078).
- Конец звонка: последний вышел (вебхук `room_finished` или `leave` последнего) → `ended_at`, кадр `group_call_ended`.
  Предел длины — тот же, что у 1:1 (`CALL_MAX_MINUTES`), потом сервер закрывает комнату.

## Маршруты (`Authorization` как везде; ошибки `{code, error}`)
- `POST /v1/groups/{id}/calls {client_id, kind}` → `201 GroupCallJoin` (новый звонок) или `200 GroupCallJoin` (в группе
  уже идёт звонок — это вход в него; `kind` идущего не меняется). Идемпотентно по `client_id` (повтор — `200`, тот же звонок).
  Новый звонок → пуш звона участникам (§ «Звон») и кадр `group_call` всем устройствам участников.
- `POST /v1/group-calls/{id}/join` → `200 GroupCallJoin` — вход по пушу или баннеру; гасит звон на моих других устройствах
  (`call_answered_elsewhere` с этим `call_id`).
- `POST /v1/group-calls/{id}/decline` → `200 {ok: true}` — не пойду: гасит звон на всех моих устройствах; звонок идёт дальше.
- `POST /v1/group-calls/{id}/leave` → `200 {ok: true}` — вышел (сразу, не дожидаясь вебхука); повтор — тоже `200`.
- `GET /v1/groups/{id}/calls/active` → `200 {call: GroupCall | null}` — при открытии чата группы и после переподключения сокета.
- `GroupCallJoin {call, lk_url, token, identity, ice_servers, ttl_s}`: `lk_url` — `wss://inly.chat/lk`; `token` — JWT
  LiveKit на 1 ч (комната = `call.id`, право публиковать и подписываться); `ice_servers` — наш coturn с кредами TURN, как
  `IceServers.ice_servers` у 1:1; клиент кладёт их в `rtcConfig` LiveKit (`turns:turn.inly.chat:443` — где UDP закрыт).
- Ошибки: `group_not_found` 404 · `group_forbidden` 403 (я не участник) · `group_call_forbidden` 403 (десктоп) ·
  `group_call_not_found` 404 (нет звонка или не моя группа) · `group_call_ended` 410 · `group_call_full` 409 (уже 6) ·
  `group_calls_off` 503 (флаг `GROUP_CALLS_ENABLED`) · `groups_off` 503.

## Кадры `/v1/ws`
- `group_call {group_id, call}` — звонок начался или изменился состав (`call.participants`); всем устройствам всех участников
  группы, включая десктоп. Клиент обновляет баннер «Идёт звонок» и, если сам в звонке, рассылает ключ новичкам (§ E2EE).
- `group_call_ended {group_id, call_id}` — звонок кончился: убрать баннер, погасить звон, выйти из комнаты, записать строку
  журнала в ленту группы (локально, как журнал 1:1, ADR-051).
- `call_answered_elsewhere {call_id}` — тот же кадр, что у 1:1: звон погасить (вход или отказ на другом моём устройстве).

## Звон (пуши, `push.md` § «Групповой звонок»)
- Новый звонок → всем участникам группы, кроме начавшего, у кого группа не «без звука» и в профиле пушей есть
  возможность `group_call` (`caps` в `POST /v1/push/register`; старые сборки звон не получают — им не понять VoIP-пуш).
  iOS — VoIP (PushKit) → CallKit «<группа>», Android — data HIGH → ConnectionService. Групповой «без звука» — без звона,
  только баннер в чате. Звон гаснет через 45 с (`GROUP_CALL_RING_S`), по `join`/`decline` с моего устройства
  (`call_answered_elsewhere`) или с концом звонка (`group_call_ended`, на iOS — завершить вызов CallKit).

## E2EE кадров (ключ по участнику, ADR-078)
Ключ кадров — 32 случайных байта у каждого устройства в звонке, свой; индекс `i` — 0…15 (кольцо ключей LiveKit).
Рассылка — сервисное сообщение группы по сеансам libsignal (ADR-071), тихое и адресное:
```json
{"v":1,"g":"<group_id>","svc":"call_key","call":"<call_id>","id":"<member_id>:<device_no>","k":"<base64 32 байта>","i":0}
```
Поле `call`, а не `c`: `c` у голоса — список номеров (C-0070), одно поле с двумя типами клиенты не разберут.
`POST /v1/messages {client_id, group_id, silent: true, only: [member_id, …], envelopes}` — конверты только устройствам
участников из `only` (без `to: self`). Получатель принимает ключ, только если `id` начинается с `sender_member_id`
конверта и `call` — звонок, в котором он сейчас; иначе пропускает.
1. Вошёл (подключился к комнате) → взять ключ `i = 0`, включить шифрование им, разослать `call_key` всем `participants`,
   кроме себя.
2. Кадр `group_call` с новым участником → каждый, кто уже в звонке, шлёт новичку свой текущий ключ (`only: [новичок]`).
3. Участник вышел → каждый оставшийся берёт новый ключ `i + 1 (mod 16)`, рассылает оставшимся и через 1 с переключает
   на него шифрование (получатели успевают положить ключ в кольцо; старый индекс ещё расшифровывается).
4. Кадры без ключа (`MISSING_KEY`) — участник «подключается…», пока ключ не придёт; сервер ключей не видит.
- `call_key` не в ленте, не в списке чатов, не в непрочитанных, не в поиске, не в переносе истории и копии; хранить
  только в памяти на время звонка. Неизвестный `svc` старые сборки пропускают (как `vote`).
- Режим ключа на Android задаётся конструктором `BaseKeyProvider(enableSharedKey = false)`, ключ — после `LiveKit.create`
  (ERR-0118); участник ключа (`participantId`) — его identity `<member_id>:<device_no>`.
- Материал ключа для SDK (`setKey(key: String, …)` на обеих платформах) — строка `k` как есть (base64), SDK сам выводит
  из неё ключ кадров; иначе Android и iOS получат разные ключи из одних байтов.
- Переключение индекса уже идущих дорожек: в Android SDK 2.32 публичного способа нет — `FrameCryptor.setKeyIndex` через
  `E2EEManager.frameCryptors` (keep-правило R8); в iOS SDK 2.21 — публичный `BaseKeyProvider.setCurrentKeyIndex(_:)`
  (меняет индекс у моих идущих дорожек).
- iOS под CallKit: автонастройка аудиосессии LiveKit выключена, движок звука включается только между `didActivate` и
  `didDeactivate` (`AudioManager.setEngineAvailability`); без CallKit (симулятор, флаг выключен) — LiveKit сам.

## Вебхук LiveKit (не для клиентов)
`POST /v1/livekit/webhook` — LiveKit шлёт события комнаты на `127.0.0.1` нашего сервера; заголовок `Authorization` —
JWT, подписанный ключом LiveKit, с `sha256` тела (проверяется, иначе 401). Используются `participant_joined`,
`participant_left` (→ `participants`, кадр `group_call`) и `room_finished` (→ конец звонка). Через nginx снаружи не открыт.

## Лента и интерфейс
- Баннер «Идёт звонок · N · Войти» в шапке чата группы и признак в списке чатов, пока звонок активен (`GET …/calls/active`
  при открытии, дальше — кадры).
- Строка журнала в ленте группы — локально у каждого: «Звонок · N мин» (был в звонке) или «Пропущенный звонок» (звонили,
  не вошёл); сервер в ленту ничего не пишет.

## Коды ошибок
`group_call_not_found` 404 · `group_call_ended` 410 · `group_call_full` 409 · `group_call_forbidden` 403 · `group_calls_off` 503.
