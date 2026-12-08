<!-- ЧИТАТЬ КОГДА: группы (C-0051, ADR-071), упоминания (C-0052), сервер/клиенты групп. Точные схемы — openapi.yaml `/v1/groups*` (Ф1). -->
# Группы (C-0051, ADR-071)

Небольшая группа до **50 участников**, роли `owner` / `admin` / `member`. Только E2E: содержимое шифруется попарно
по сеансам libsignal (`e2e.md`), сервер видит метаданные (кто, когда, кому), но не текст и не вложения.
Флаг сервера — `features.groups` (`GROUPS_ENABLED`, по умолчанию выкл.); выключен → `503 groups_off`.

## Модель
- `Group {id, title, photo_version, my_role, my_member_id, join_approval, disappear_s, disappear_by, muted, member_count, created_at, updated_at}` —
  название (≤ 64 символа) и фото открыты, как профиль; `muted` — мой «без звука» (без пушей); `disappear_s` — таймер
  исчезающих сообщений (§ «Исчезающие сообщения»), `disappear_by` — `member_id`, кто его последним менял (`null` — никто).
- `GroupMember {member_id, role, contact_id|null, me, avatar_version, joined_at, devices:[device_no]}` — `contact_id`,
  если участник — мой контакт; `devices` — номера устройств с ключами (адреса конвертов). Учётная запись не раскрывается.
- **Имён на сервере нет** (как у контактов): контакт — имя из моей книги; не контакт — имя, которое он сам пишет в
  содержимое своих сообщений (`"n"`, ниже), до первого его сообщения — «Участник».
- Свой `member_id` — в `Group.my_member_id`. Один участник = одна учётная запись (все её устройства).
- Вступивший видит сообщения, отправленные после вступления (граница — `seq` ленты в момент вступления).

## Права
| Действие | owner | admin | member |
|---|---|---|---|
| писать, реагировать, отвечать, жаловаться, выйти | ✅ | ✅ | ✅ |
| добавить участника, ссылка группы, одобрить заявку | ✅ | ✅ | — |
| удалить участника (не owner и не admin для admin) | ✅ | ✅ (только member) | — |
| название, фото, `join_approval`, `disappear_s`, закреп | ✅ | ✅ | — |
| удалить чужое сообщение у всех, разобрать жалобу | ✅ | ✅ | — |
| назначить/снять admin, передать владение, удалить группу | ✅ | — | — |
Нет прав → `403 group_forbidden`; не участник → `404 group_not_found`. Владелец выходит только после передачи владения
(`409 owner_must_transfer`); группа без участников стирается.

## Маршруты (`Authorization` как везде; привязанное устройство — как телефон, ADR-055)
- `POST /v1/groups {client_id, title, member_contact_ids[]}` → `201 Group` (идемпотентно по `client_id`); > 50 → `409 group_full`.
- `GET /v1/groups` — мои группы; `GET /v1/groups/{id}` — группа + `members[]`.
- `PATCH /v1/groups/{id} {title?, join_approval?, disappear_s?, muted?}` (`muted` — себе, любой участник; `disappear_s` —
  `0|86400|604800|2592000`, иначе `400 bad_request`);
  `PUT {image: base64 JPEG}|DELETE|GET /v1/groups/{id}/photo` (как фото профиля); `GET /v1/groups/{id}/members/{member_id}/avatar` — фото участника.
- `POST /v1/groups/{id}/members {contact_ids[]}` — добавить своих контактов; `DELETE /v1/groups/{id}/members/{member_id}` —
  удалить (свой `member_id` = выйти); `PATCH /v1/groups/{id}/members/{member_id} {role}` — `admin`/`member`/`owner` (передача).
- `DELETE /v1/groups/{id}` — удалить группу (owner).
- Ссылка: `POST /v1/groups/{id}/invite` → `{code, url: "https://inly.chat/g/<code>"}` (одна активная; повтор — новая, старая
  гаснет; активная — в `Group.invite_url` для owner/admin), `DELETE /v1/groups/{id}/invite`; `GET /v1/groups/join/{code}` → `{title, photo_url, member_count}`;
  `GET` → `{group_id, title, photo_version, member_count, join_approval, member}`;
  `POST /v1/groups/join/{code}` → `200 {group}` или `202 {pending:true, group_id}` при `join_approval`; неверный/отозванный → `404 group_invite_invalid`.
  Заявки: `GET /v1/groups/{id}/requests` → `[{id, contact_id|null, avatar_version, created_at}]`, `POST /v1/groups/{id}/requests/{rid} {approve:bool}`.
- Ключи участников: `GET /v1/keys/groups/{id}/members/{member_id}` → связки всех устройств (как `/v1/keys/contacts/{id}`,
  тот же предел запросов).

## Сообщения
`POST /v1/messages {client_id, group_id, envelopes[]}` — без `contact_id`. Конверты — на каждое устройство каждого
участника, кроме своего этого устройства: `{to:"member", member_id, device_no, type, body}` и `{to:"self", device_no, …}`.
- Набор не совпал → `409 devices_mismatch` с `missing`/`extra` (элементы с `member_id`), как в личных чатах.
- Сервер создаёт строку `messages` на каждого участника (общий `group_msg_id` = `id` в ответе), стирает тело по квитанциям
  (ADR-056). Блок контакта в группе не действует.
- Элемент ленты получает `group_id`, `sender_member_id`; `contact_id` = null. Остальные поля — как у личного; `id` одно на всех.
- Правка (`PATCH`), удаление у всех (`DELETE`), реакция, закреп, `retry`/`reseal` (`e2e.md` § Самовосстановление) — те же
  маршруты `/v1/messages/{id}…`. Удалить чужое — admin/owner; закреп — admin/owner. В `GET /v1/messages/retries` у
  элемента группы — `group_id`, `to: member|self`, `member_id`; `reseal` — конверты того же вида.
- Реакции: `POST /v1/messages/{id}/reaction {emoji|null}` — одна на участника; в ленте `reactions: {mine, peer: null, members: {member_id: emoji}}`.
- Вложение: `POST /v1/messages/attachments {group_id, kind, size, encrypted: true, …}` — только шифрованное; скачивает любой
  участник, видящий сообщение; файл живёт до срока сообщений (`DELETE` участника его не стирает).
- Тело запроса ≤ 1 МБ (nginx): ≈ 300 конвертов `whisper`; первый `prekey` с Kyber ~2,3 КБ — клиент шлёт `prekey` пачками, если не влезает.
- Прочитано: `delivered_at`/`read_at` у отправителя — когда **все** участники (с включёнными отчётами) доставили/прочитали;
  `GET /v1/groups/{id}/messages/{msg}/receipts` → `[{member_id, delivered_at, read_at}]`.
- «Печатает…» — кадр `typing` с `group_id` и `member_id`.

## Упоминания (C-0052, ADR-072)
- Содержимое (внутри конверта) — поле `"m":[{"id":"<member_id>","o":<смещение>,"l":<длина>}]`: смещение и длина — в
  единицах UTF-16 строки `text`, отрезок начинается с `@` и содержит имя, как его видит отправитель. Неверный отрезок
  (за границей текста, не с `@`) получатель пропускает. Правка шлёт `m` заново; нет `m` — упоминаний нет.
- `POST /v1/messages` группы — необязательное открытое `mentions: [member_id]` (≤ 50, без повторов): явные упоминания
  и автор сообщения из `reply_to`. Не участники этой группы и сам отправитель — пропускаются; не массив или не UUID → `400 bad_request`.
  Сервер список не хранит: участнику с `muted` из списка всё равно уходит пуш, с признаком упоминания (`push.md` § Группы).
  Правка (`PATCH`) пуша не даёт.
- Клиент: «@» в поле ввода → участники группы (кроме себя) с фильтром по имени; выбор вставляет `@Имя ` и запоминает
  отрезок. Подсветка в пузыре; упоминание меня — ярче. «Меня упомянули» = входящее, где `m` содержит мой `my_member_id`,
  или ответ на моё сообщение: в списке чатов у группы с таким непрочитанным — значок «@».

## Адрес libsignal (ADR-071 п.3)
Участник — мой контакт → `ProtocolAddress(<contact_id>, device_no)` (сеанс личного чата); иначе
`ProtocolAddress("g:<group_id>:<member_id>", device_no)` — имя локальное (у каждого устройства своё), по нему клиент
берёт связки `/v1/keys/groups/{group_id}/members/{member_id}`. Разошлись контакты (один удалил) — сеанс чинит retry/reseal.
Получатель выбирает адрес так же по `sender_member_id` (контакт ↔ контакт симметричны). Содержимое — как `e2e.md`, плюс
`"g":"<group_id>"` (сверка: конверт из чужой группы отбрасывается) и `"n":"<моё имя>"` (имя для тех, у кого я не в контактах), `"m"` — упоминания (ниже § «Упоминания»).

## Жалобы (ADR-024, ADR-071 п.6)
`POST /v1/groups/{id}/reports {message_id, reason: spam|abuse|other, envelopes[]}` — конверты с копией содержимого
жалующийся шифрует для каждого устройства owner и admin (`to:"member"`). Сервер хранит метаданные и конверты до разбора,
≤ 30 дней; анализа нет. `GET /v1/groups/{id}/reports` (admin/owner); `POST /v1/groups/{id}/reports/{rid} {action: delete|remove|dismiss}`.

## Исчезающие сообщения (C-0068, ADR-075)
- Таймер группы — `Group.disappear_s` (секунды, `0` — выкл.): открыт, как название; новый участник узнаёт его из `GET`.
  Меняют owner и admin (`PATCH`), member → `403 group_forbidden`. Смена на то же значение — `200` без кадра.
- Смена → `disappear_by` = `member_id` автора, кадр `group_changed`. Клиент после `GET` сравнивает `disappear_s` со своим:
  изменилось — строка в ленте «<Имя> включил(а) исчезающие сообщения: 7 дней» / «…выключил(а)…» (имя — по `disappear_by`,
  `member_id` = мой — «Вы»). Без `disappear_by` (`null`) — «Исчезающие сообщения: 7 дней».
- Каждое новое сообщение группы несёт `dt` = текущий `disappear_s` (`e2e.md` § «Исчезающие сообщения»); получатель
  стирает по `dt` сообщения. Сервис `svc: "dt"` в группе не шлётся.

## Отложенные сообщения (C-0069, ADR-076)
- Как в личном чате (`e2e.md` § «Отложенные сообщения»): `deliver_at` в `POST /v1/messages` с `group_id`, маршрут
  `POST /v1/messages/{id}/schedule` — тот же. Конверты и `first_seq` — на момент постановки: вступивший до доставки
  сообщение не получит, вышедший — не увидит (прежние правила). Пуш и `sync` участникам — в момент доставки.

## Кадры `/v1/ws`
- `group_changed {group_id}` — состав, роли, название, фото, таймер исчезающих, ссылка, заявки, жалобы: клиент перечитывает `GET /v1/groups/{id}`.
  Удалили меня или группу — `GET` вернёт `404`: клиент помечает группу «Вы больше не участник», историю не стирает.
- Новые сообщения — обычный `sync`. Пуш — как у личного (без содержимого), `kind: group_message`.

## Перенос и копия
Пакет истории (`history-package.md`) и `.inlybak`: кадр `groups` — `[{id, title, my_member_id, members:[{member_id,
contact_id, name}]}]`, сообщения группы — с `group_id` и `sender_member_id`. Без кадра `groups` (старый пакет) — группы
придут с сервера, история — только новая.

## Коды ошибок
`groups_off` 503 · `group_not_found` 404 · `group_forbidden` 403 · `group_full` 409 · `owner_must_transfer` 409 · `group_invite_invalid` 404.
