<!-- ЧИТАТЬ КОГДА: меняешь или реализуешь каналы (C-0073) на сервере, Android, iOS или десктопе. -->
# Каналы (C-0073, ADR-080)
Канал — группа (`groups.md`) с `kind: "channel"`: пишут владелец и админы («авторы»), подписчики читают, ставят реакции,
комментируют (если включено), жалуются, выходят. Пост шифруется **один раз** ключом канала, сервер хранит его одной
строкой и не читает. Всё, что здесь не сказано, — как у групп (фото, ссылка `/g/`, заявки, «без звука», жалобы, `group_changed`).

## Модель
- `Group` получает: `kind: "group" | "channel"` (нет поля — `group`), у канала ещё `comments: bool` (комментарии вкл.,
  по умолчанию `false`), `subscriber_count`, `channel_ep` (текущая эпоха ключа, с 1), `channel_rekey: bool` (нужна новая
  эпоха — видят только авторы). `member_count` у канала = авторы + подписчики.
- Роли: `owner`, `admin` (авторы, админов ≤ `limits.channel_admins`, 10), `subscriber`. Подписчиков ≤ `limits.channel_subscribers` (1000).
- `GET /v1/groups/{id}` канала: автору — все `members[]`; подписчику — только авторы и он сам (подписчики друг друга не
  видят, кроме `member_id` комментаторов в постах).
- `GET /v1/groups?kinds=group,channel` — каналы приходят только с `kinds` ∋ `channel`; без параметра (старые сборки) — только группы.

## Права
| Действие | owner | admin | subscriber |
|---|---|---|---|
| пост: написать, править свой, закрепить | ✅ | ✅ | — |
| удалить любой пост или комментарий | ✅ | ✅ | только свой комментарий |
| комментировать (при `comments: true`), реакция, жалоба, выйти | ✅ | ✅ | ✅ |
| добавить контактов, ссылка, заявки, название, фото, `comments`, удалить подписчика | ✅ | ✅ | — |
| назначить/снять admin, передать владение, удалить канал | ✅ | — | — |
Нет прав → `403 group_forbidden`; подписчик через `POST /v1/messages` с `group_id` канала → `403 group_forbidden`.

## Создание и вступление
- `POST /v1/groups {client_id, title, kind: "channel", member_contact_ids[]}` → `201 Group`; добавленные — `subscriber`.
  У канала `join_approval` по умолчанию `false`. `PATCH /v1/groups/{id} {comments}` — owner/admin.
- Ссылка, заявки, добавление — маршруты `groups.md`; `GET /v1/groups/join/{code}` отдаёт ещё `kind`.
- Возможность `channels` — в `caps` профиля пушей (`POST /v1/push/register`). Вступить по ссылке, создать канал или быть
  добавленным может только учётная запись, у телефона которой есть `channels`, иначе `409 channel_needs_update`
  (`contact_ids` — кого не добавили). Старые сборки каналов не видят и в них не попадают.

## Ключ канала (эпохи)
Ключ эпохи — 32 случайных байта, создаёт устройство автора. Сервер ключей не видит, знает только номер `channel_ep`.
- **Раздача** — тихое адресное сообщение группы (как `call_key`, `group-calls.md`):
  `POST /v1/messages {client_id, group_id, silent: true, only: [member_id…], envelopes}`, содержимое
  ```json
  {"v":1,"g":"<group_id>","svc":"channel_key","ks":[{"ep":3,"k":"<base64 32 байта>"}]}
  ```
  `ks` — **все** эпохи канала (новичок видит всю историю). Пачки ≤ 300 конвертов (тело ≤ 1 МБ). В `only` можно свой
  `member_id` — тогда конверты `to: self` другим своим устройствам. В канале `POST /v1/messages` — только авторам и
  только с `silent` + `only` (раздача ключа); остальное → `403 group_forbidden`.
- Получатель принимает `channel_key`, только если отправитель — автор канала (`sender_member_id` с ролью owner/admin);
  ключи хранит в защищённом хранилище, как сеансы libsignal. `channel_key` не в ленте, не в списке, не в поиске.
- **Запрос ключа.** Сервер сам ставит запрос при вступлении/добавлении подписчика и назначении админа; устройство без
  нужной эпохи (новое устройство, перенос, пропал ключ) — `POST /v1/channels/{id}/key-requests` (`204`). Авторам —
  кадр `channel_key_needed {group_id}` и тихий пуш (`push.md` § «Каналы»).
  Авторы: `GET /v1/channels/{id}/key-requests` → `{requests: [{member_id, created_at}]}`, разослали `ks` →
  `DELETE /v1/channels/{id}/key-requests {member_ids[]}` (`204`). Устройство автора проверяет запросы при запуске,
  по кадру и по пушу; первый успевший шлёт, остальные после `DELETE` не находят.
- **Новая эпоха.** Сервер ставит `channel_rekey: true` (и `group_changed` авторам), когда подписчик вышел или удалён,
  админа сняли, ссылку отозвали или заменили. Устройство автора: новый ключ → `POST /v1/channels/{id}/epoch {ep: channel_ep + 1}`
  → `200 {ep}` (сервер снимает `channel_rekey`); другой автор успел раньше → `409 channel_epoch_stale {ep}` — ждать ключ.
  После `200` — раздать `ks` (все эпохи) всем оставшимся, включая авторов и свои устройства. Ушедший старые посты
  прочитать может (они у него и так есть), новые — нет.
- Пост с `ep` ≠ `channel_ep` → `409 channel_epoch_stale {ep}`; пока у устройства нет ключа текущей эпохи, писать нельзя.

## Посты и комментарии
Пост — `ChannelPost {id, client_id, num, seq, author_member_id, parent_id|null, ep, body|null, attachment_ids[],
created_at, edited_at|null, deleted_at|null, pinned, comment_count, views, reactions: {counts: {эмодзи: n}, mine|null}}`.
`num` — порядковый номер в канале (порядок показа, растёт), `seq` — номер последнего изменения (лента синхронизации,
растёт при создании, правке, удалении, закрепе, реакции, новом комментарии). Комментарий — пост с `parent_id`.
- **Шифр `body`:** base64(`nonce 12 ‖ шифротекст ‖ тег 16`), AES-256-GCM ключом эпохи `ep`, AAD — UTF-8
  `inly-ch1|<group_id>|<ep>|<client_id>`. Открытый текст — содержимое как у группы (`e2e.md`, `groups.md`): `text`,
  `attachment`, `st`, `lp`, `n` (имя автора, как он подписался), `r` (ответ: `num` поста/комментария). `dt`, `poll`,
  `deliver_at` у каналов не бывают.
  Образец для сверки платформ: ключ — байты `00..1f`, nonce — 12 нулей, `group_id` `11111111-1111-1111-1111-111111111111`,
  `ep` 1, `client_id` `c1`, открытый текст `hi` → `AAAAAAAAAAAAAAAAZtWqD+t6nH6zPx3jI81OoAvb` (Android `ChannelServiceTest`).
- `POST /v1/channels/{id}/posts {client_id, ep, body, parent_id?, attachment_ids?}` → `201 ChannelPost` (повтор
  `client_id` → `200` то же). Без `parent_id` — только авторы; с `parent_id` — комментарий: любой участник при
  `comments: true` (иначе `403 channel_comments_off`), `parent_id` — пост без родителя (ветка одного уровня).
- `GET /v1/channels/{id}/posts?after=<seq>&limit=<≤200>` → `{posts: [ChannelPost], has_more}` по возрастанию `seq` —
  и новые, и изменённые. Новый подписчик начинает с `after=0` (вся история). Удалённый — `body: null`, `deleted_at`.
- `PATCH /v1/channels/{id}/posts/{post_id} {ep, body}` — только автор поста/комментария (`edited_at`).
- `DELETE /v1/channels/{id}/posts/{post_id}` — автор, owner/admin; тело и вложения стираются, строка остаётся (`deleted_at`).
- `POST /v1/channels/{id}/posts/{post_id}/reaction {emoji|null}` — одна на участника; сервер видит эмодзи и счётчики.
- `POST /v1/channels/{id}/posts/{post_id}/pin {pinned}` — owner/admin, только пост (не комментарий).
- `POST /v1/channels/{id}/read {num}` → `204` — прочитал до `num` (растёт только вверх); `views` поста — число
  участников, у которых прочитано ≥ его `num`. Непрочитанные считает клиент: `num` последнего поста − прочитанное.
  `read` не двигает `seq` поста: чтобы `views` обновились, клиент при открытии канала дозапрашивает хвост
  `after = max(0, свой seq − 200)` одной страницей (C-0074).
- **Вложение:** `POST /v1/messages/attachments {group_id, encrypted: true, …}` — как у группы (автор или комментатор);
  ключ файла — в содержимом поста. Скачивает любой участник канала.
- **Хранение (ADR-080):** шифротекст постов живёт, пока жив канал или пока пост не удалён (отступление от ADR-014 только
  для каналов). Вложения — в квоте канала `limits.channel_storage_bytes` (2 ГБ): сверх неё сервер стирает файлы самых
  старых постов, пост остаётся («файл больше недоступен»). Удалили канал — всё стирается.

## Кадры `/v1/ws`
- `channel_post {group_id, seq}` — всем участникам канала при любом изменении постов: клиент тянет `after=<свой seq>`.
- `channel_key_needed {group_id}` — авторам: есть запросы ключа.
- Состав, роли, `comments`, `channel_rekey` — `group_changed` (как у групп).

## Пуши (`push.md` § «Каналы»)
Новый пост — подписчикам и авторам (кроме написавшего) без «без звука», `kind: channel_post`; комментарий — автору поста
и тем, кто в этой ветке комментировал, `kind: channel_comment`; запрос ключа — тихий авторам, `kind: channel_key_needed`.
Содержимого в пуше нет; текст строит приложение (`push.channel.post`, `push.channel.comment`).

## Перенос и копия
Посты лежат на сервере — новое устройство берёт их лентой `after=0`. В пакет (`history-package.md`, только перенос и
`.inlybak`) — кадр `channel_keys` с ключами эпох; без него новое устройство просит ключ у авторов (`key-requests`).

## Коды ошибок
`channels_off` 503 · `channel_epoch_stale` 409 (`ep`) · `channel_comments_off` 403 · `channel_needs_update` 409 (`contact_ids`)
· `channel_post_not_found` 404 · а также групповые `group_not_found`, `group_forbidden`, `group_full`.
