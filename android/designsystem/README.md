# Кит «Sova» — оглавление (`:designsystem`)

Всё видимое в приложении — только отсюда (железное правило R3, `.tech/conventions.md` §6). Нужного элемента нет —
сначала он появляется здесь: файл с шапкой, KDoc, `@InlyPreviews`-превью, строка в этом оглавлении и образец в
`InlyKitGallery`; потом — в экране. Аналог на iOS — `Shared/DesignSystem/InlyKit.swift`; имена компонентов те же.

Весь кит разом: отладочная сборка →
`adb shell am start -n chat.inly.messenger/chat.inly.messenger.app.debug.gallery.InlyKitGalleryActivity`
или превью `InlyKitGalleryPreview` в студии.

## Тема (`theme/`)
- `InlyTheme { … }` — тема приложения: палитра по теме системы (тёмная или светлая) и стили текста. Единственное
  место, где живёт Material 3.
- `InlyTheme.colors`, `InlyTheme.typography` — токены, зависящие от темы. Остальные токены — объекты, берутся напрямую.

## Токены (`tokens/`)
| Токен | Что хранит |
|---|---|
| `InlyColors` | цвета по ролям: `accent`, `screenBackground`, `onAccent`, `onAccentDeep`, `languageUser`, `languageOther`, `surfaceCard`, `surfaceCardStroke`, `controlFill`, `progressTrack`, `levelMeterInactive`, сова, `textPrimary`, `textSecondary`, `warning`, `error`. `dark` — палитра D из iOS; `light` — выведена из неё (черновик, ADR-A18) |
| `InlyTone` | тон компонента: `ACCENT`, `USER`, `OTHER`, `WARNING`; цвет — `InlyTheme.colors.tone(…)` |
| `InlyTypography`, `InlyTextStyle` | стили текста iOS в sp: `heroDisplay` 42, `amountDisplay` 34, `pageTitle` 28, `screenTitle`/`sheetTitle` 22, `headline`/`body` 17, `callout` 16, `subheadline` 15, `footnote` 13, `caption` 12, `caption2` 11 и их полужирные варианты, `wordmark` |
| `InlySpacing` | отступы: шкала `xxxs` 2 … `screen` 24, `pageDotsInset` 40 и семантика (`cardPadding`, `screenPadding`…) |
| `InlyRadius` | радиусы (карточка 20, баннер 14, снимок 12, плашка 10) и формы по ним: `cardShape`, `capsule`, `circle`… |
| `InlySize` | размеры: читаемая ширина 720, сова 28/44/56/84/100/120, иконки 14/20/24, высоты кнопок, полосы, иллюстрации, точка листалки 8, зона нажатия 48 |
| `InlyOpacity` | прозрачности заливок чипа, бейджа, баннера, частичного ответа, плашек языка, свечения, недоступного |
| `InlyMotion` | анимация зрачков совы, перелистывание, задержка запроса оценки |
| `InlyScale` | сжатие текста в тесной плашке и заголовке страницы (до 80 %); порог крупного шрифта системы (1,3) |
| `InlyIcon` | все иконки: Material Icons (Rounded) вместо SF Symbols, имена — роли `InlySymbol` iOS; картинки — `res/drawable/sova_ic_*.xml` |

## Бренд (`brand/`)
- `InlyMark` — знак Inly «Диалог»: два облачка внахлёст с зазором цветом фона экрана (пути — `drawable/inly_mark.xml`, копия значков приложения).
- `InlyOrb` — «шар разговора»: один кадр, анимацию задаёт вызывающий.

## Компоненты (`components/`)
Тексты приходят уже локализованными (`stringResource(…)`, `UiText.resolve()`); литералом их не пишут (R4).

**Кнопки (`buttons/`)**
- `InlyPrimaryButton` — главная кнопка-капсула; размеры `InlyButtonSize`: `HERO`, `WIDE`, `TALL`, `COMPACT`; тон, иконка.
- `InlyDestructiveButton` — главная кнопка кораллом (остановка).
- `InlySecondaryButton` — второстепенная: приглушённая заливка, подпись акцентом; по содержимому или во всю ширину.
- `InlyQuietButton` — тихая текстовая кнопка вторичного цвета.
- `InlyIconButton` — кнопка-иконка с подписью TalkBack; виды `InlyIconButtonStyle`: `PLAIN`, `BORDERED`, `MUTED`.

**Метки (`labels/`)**
- `InlyBadge` — бейдж-капсула («LIVE»). `InlyChip` — чип («популярный»). `InlySourceChip` — нажимаемый чип-источник.

**Текст (`text/`)**
- `InlyText` — текст стилем кита; единственный способ показать текст вне кита.
- `InlyHintText` (`InlyHintKind`) — подсказка или мета-строка вторичным цветом.
- `InlyStatusText` (`InlyStatusKind`) — статус разговора или настройки.
- `InlyOverlineHeader` — надзаголовок секции ПРОПИСНЫМИ + дополнение справа.
- `InlyKeyValueRow` — строка «ключ — значение».
- `InlyHeroTitle` (`InlyHeroTitleStyle`) — крупный заголовок экрана (42) или страницы онбординга (28).

**Содержимое (`content/`)**
- `InlyIconImage` — иконка кита нужного размера и цвета.
- `InlyCard` — карточка (отступ 18, подложка, обводка, радиус 20). `InlyCardHeader` — заголовок карточки.
- `InlyErrorCard` — карточка ошибки: столбец с действиями или строка с крестиком.
- `InlyInlineBanner` — баннер-кнопка (низкий баланс).
- `InlyConfirmDialog` — окно подтверждения: объяснение перед системным запросом разрешения, «Удалить мои данные», «Забыть всё» (Фаза 6а).
- `InlyIconTextRow` — пункт «иконка в колонке 22 + текст».
- `InlyResultRow` (`InlyResultRowButton`) — строка результата инструмента.
- `InlyLevelMeter` — 5 столбиков уровня микрофона. `InlyMeterBar` — полоса остатка баланса. `InlyProgressIndicator` — кольцо загрузки (`ProgressView` iOS): каталог и покупка пакета.
- `InlyCaptureImage` — снимок камеры (до 220 dp, радиус 12).
- **Чат (блок H):** `InlyMessageBubble` — пузырь сообщения (цитата, «Переслано», вложение, галочки `InlyMessageStatus`, реакция, подпись об ошибке, подсветка, долгое касание); `InlyAttachmentView` и `InlyAttachmentModel`/`Kind`/`State`/`Labels` — фото и видео (плитка по соотношению сторон), документ, голосовое (кнопка, полоса хода, скорость); `InlyComposer` — «скрепка» с меню, поле, «Отправить», микрофон-удержание (`InlyVoiceHoldButton`, `InlyVoiceControl`: влево — отмена, вверх — замок), полоска «Ответ»/«Изменение»; `InlyDaySeparator`, `InlyEventBubble` (звонок в ленте), `InlyPinnedMessageBar`, `InlySearchField`, `InlyUnreadBadge`, `InlyMessageMenu` (реакции + действия), `InlyPhotoViewer`/`InlyVideoViewer` (на весь экран). Чат с SovaAI (блок I): разметка ответа `InlyMarkdown` (жирный, список, нажимаемые ссылки; параметр `markdown` у пузыря), `InlyChatStopBar` («Остановить» над полем), `InlyChatConfirmBar` («Позвонить» / «Отмена»). Каталог — раздел «Chat».
- `InlyAvatar` — круглый аватар: фото профиля (JPEG) или инициалы, без имени — значок человека. `InlyContactRow` — строка человека (аватар, имя, вторая строка, стрелка; высота ≥ 56 dp, цель касания ≥ 48 dp). `InlyQrCode` — QR-код на белой подложке (ZXing). `InlyQrScanner` — окно камеры, которое читает QR (CameraX + ZXing, без Google Play services). `InlyInputDialog` — окно с полем ввода («Как записать?»).
- `InlyLegalLinks` (`InlyLegalLink`) — ряд юридических ссылок.
- `InlyOnboardingScene` (`InlyOnboardingSceneKind`) — сцены онбординга в поле 300 × 300; `InlyOnboardingArtwork` — сцена квадратом нужной стороны.

**Управление (`controls/`)**
- `InlySegmentedPicker` — сегментированный выбор. `InlySwitchRow` — строка с переключателем. `InlyDropdownMenu` (`InlyMenuItem`) — выпадающее меню с галочкой у выбранного (аналог SwiftUI `Menu`).
- `InlySecureField` — поле секрета. `InlyUrlField` — поле адреса. `InlyTextField` — поле короткого текста (город).
- `InlyPickerRow` — строка формы с выбором из меню (навигатор, мессенджер; аналог `Picker` iOS).
- `InlyFormLinkRow` — строка формы: действие или ссылка. `InlyDestructiveFormRow` — строка необратимого действия.

**Раскладка (`layout/`)**
- `InlyScreenScaffold` — каркас вкладки: фон, прокрутка, отступ 24, читаемая ширина, отступы от системных панелей.
- `InlySheetScaffold` — каркас листа: заголовок, кнопка закрытия, прокрутка.
- `InlyBottomBar` (`InlyBottomBarItem`) — нижняя панель вкладок.
- `InlyPager` — листалка страниц с точками внизу; страница получает свою высоту (онбординг).
- `Modifier.inlyReadableWidth()` — колонка до 720 dp по центру.

## Строки и превью
- `text/UiTextResolver.kt` — `UiText.resolve()`: строка из `UiText` на текущем языке.
- `preview/InlyPreviews` — мульти-превью: светлая и тёмная тема, ru и en, крупный шрифт. `preview/InlyPreviewSurface` — холст превью.
- `src/debug/…/gallery/InlyKitGallery` — каталог: все токены и компоненты на одном экране (только отладка).

## Чем Android отличается от iOS
- Светлая палитра есть только здесь; на iOS приложение всегда тёмное.
- Вариантов для часов нет: `InlyButtonSize.watch`, компактной карточки, `surfaceCardCompact`.
- Стили кнопок iOS (`.buttonStyle(.sova…)`) и модификатор `.inlyCard()` — здесь компоненты `Sova…Button` и `InlyCard`.
- Иллюстрации онбординга рисуются кодом и следуют теме; на iOS — векторные PDF из тех же сцен.
- Добавлены `InlyText`, `InlyIconImage`, `InlySwitchRow`, `InlyBottomBar`, `InlyPager`: на iOS это системные `Text`, `Image`, `Toggle`, `TabView`.
- Скруглённой гарнитуры у крупных заголовков нет (в системе Android её нет).
