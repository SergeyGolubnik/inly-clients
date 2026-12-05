<!-- ЧИТАТЬ КОГДА: сверяешь формат пакета истории или копии `.inlybak` между Android и iOS (C-0065, F23 С1). -->
# Векторы истории и копии (C-0065, F23 С1)

Одни и те же данные, записанные своим писателем на каждой платформе: `package-*.b64` — открытый текст пакета истории
(`protocol/history-package.md`), `backup-*.inlybak.b64` — файл копии (`protocol/history-transfer.md` § Б) с этим пакетом
внутри. Все файлы — base64 одной строкой: диффы читаются глазами и не зависят от бинарных настроек git.

## Как перегенерировать

Сначала Android пишет свои два файла, затем iOS — свои, затем обе платформы без переменной читают **оба** набора и сверяют
(пакет → чаты, `file_ref`, `labels`; копия → открывается `K_phrase`, MBK = `0x22…`, открытый текст — тот же пакет; чужая
фраза `E` = `0x12` → «не та фраза»). Генерация пишет свой файл и сразу выходит, не читая чужие (их может ещё не быть).

```
# 1. Android: пишет package-android.b64 и backup-android.inlybak.b64
cd android && INLY_WRITE_VECTORS=1 JAVA_HOME=~/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home \
  ./gradlew :services:testDebugUnitTest --rerun -Psova.abi=arm64-v8a \
  --tests '*HistoryTransferTest*' --tests '*BackupFileTest*' --tests '*HttpTransferServiceTest*'
# 2. iOS: пишет package-ios.b64 и backup-ios.inlybak.b64
cd ios && TEST_RUNNER_INLY_WRITE_VECTORS=1 xcodebuild -project GlassesVoice.xcodeproj -scheme GlassesVoice \
  -destination 'platform=iOS Simulator,id=A8A365EE-6EBF-429D-B9FD-40A8CE1E7943' -derivedDataPath build/DerivedData \
  GLASSES_DAT_ENABLED=NO -only-testing:GlassesVoiceTests/ChatBackupTests/testCrossPlatformVectors test
# 3. обе платформы без переменной — зелёные
```

`--rerun` у Gradle обязателен: переменная окружения не входит во входы задачи `testDebugUnitTest`, без флага тест
останется `UP-TO-DATE` и файлы не перезапишутся. Копия шифруется случайными `iv` и DK, поэтому файл копии от прогона к
прогону разный — сверяется открытый текст, а не байты.

## Данные (одинаковые на обеих платформах)

| Что | Значение |
|---|---|
| `E` (энтропия фразы) | 16 байт `0x11`; `K_phrase = HKDF-SHA256(E, "inly-recovery-v1", "backup", 32)` — по протоколу, в файлах не хранится |
| Чужая энтропия | 16 байт `0x12` |
| `MBK` | 32 байта `0x22`; обёртка одна — `phrase`, `wrapMbk(K_phrase, MBK)` |
| `device_id`, `created_at` копии | `vec-device`, `1764800000` |
| `created_at` пакета | `1764800000` |
| `m1` | своё, текст «привет», `created_at` 100 |
| `m2` | чужое, текст «ответ», `reply_to` `m1`, своя реакция «👍», `edited_at` 150, `created_at` 110 |
| `m3` | своё, вложение `image/jpeg`, `size` 4, файла нет, `created_at` 120 |
| `m4` | чат группы `g:g1`: чужое «всем», `sender_member_id` `u2`, `sender_name` «Боря», `member_reactions` `{u1: ❤️, u2: 👍}`, `created_at` 130 (C-0051) |
| `file_ref` | `{c1, m3, object "abc", key "k", size 4}` |
| `labels` | `{"c1": "Мама"}` |

## Файлы

| Файл | Кто пишет | Что внутри |
|---|---|---|
| `package-android.b64` | Android, `HistoryTransferTest.crossPlatformVectors` | открытый текст пакета: `history`, `labels`, `chat`, `file_ref` |
| `package-ios.b64` | iOS, `ChatBackupTests.testCrossPlatformVectors` | то же, своим писателем (`HistoryUploader.write`) |
| `backup-android.inlybak.b64` | Android, `BackupFileTest.crossPlatformBackupVectors` | `.inlybak` с этим пакетом внутри |
| `backup-ios.inlybak.b64` | iOS, `ChatBackupTests.testCrossPlatformVectors` | то же, своим писателем (`BackupFile.write`) |
