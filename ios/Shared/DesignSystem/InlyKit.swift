//
//  InlyKit.swift
//  Inly · Кит «Sova» · Оглавление
//
//  Что делает: оглавление дизайн-системы (кита) «Sova» — все токены и компоненты с одной строкой назначения.
//  Зачем: железное правило ADR-0009 — всё видимое только из кита; нового элемента нет — сначала в кит с `#Preview`.
//  Весь кит разом: GlassesVoice/DesignSystem/Gallery/InlyKitGallery.swift → превью «Кит Sova» в Xcode.
//  Связи: Shared/DesignSystem (iPhone + часы), GlassesVoice/DesignSystem (только iPhone),
//         Shared/Resources/DesignSystem.xcassets (цвета, оба таргета), GlassesVoiceTests/DesignSystemTests.swift.
//
//  ТОКЕНЫ (Shared/DesignSystem/Tokens)
//  - InlyColor        — цвета по ролям: фирменные из ассетов (accent, screenBackground, onAccent, languageUser/Other,
//                       surfaceCard…) и системные (textPrimary/Secondary, primaryStyle/secondaryStyle, warning, error).
//  - InlyTextStyle    — стили текста (text styles с весом/дизайном; heroDisplay 42, amountDisplay 34, pageTitle 28,
//                       phaseSymbol 34 — фиксированные, растут с Dynamic Type).
//  - InlyFontModifier — `.inlyFont(_:)`: шрифт стиля + @ScaledMetric для фиксированных кеглей + трекинг.
//  - InlySpacing      — отступы: шкала xxxs 2 … screen 24, pageDotsInset 40 + семантика (cardPadding, screenPadding…).
//  - InlyRadius       — радиусы: карточка 20, баннер 14, снимок 12, плашка языка 10, иллюстрации.
//  - InlySize         — размеры: readableWidth 720, знак 28/44/56/84, колонка иконки 22, полосы, иллюстрации.
//  - InlyOpacity      — прозрачности заливок чипа, бейджа, баннера, частичного ответа, плашек языка, свечения.
//  - InlyMotion       — перелистывание, задержки запроса оценки и синхронизации часов.
//  - InlySymbol       — имена всех SF Symbols + `Image(sova:)`, `Label(_:sova:)`.
//  - InlyScale        — коэффициенты сжатия текста (`minimumScaleFactor`).
//
//  БРЕНД (Shared/DesignSystem/Brand)
//  - InlyMark         — знак Inly (два облачка переписки) в цвете `fill` и любом размере; растр — `InlyMark.image(side:)`.
//
//  КОМПОНЕНТЫ iPhone + часы (Shared/DesignSystem/Components)
//  - InlyTone                  — тон компонента: accent, user, other, warning.
//  - `.inlyCard()`             — карточка (отступ 18, заливка 5.5 %, обводка 7 %, радиус 20); `.compact` — часы.
//  - `.inlyReadableWidth()`    — колонка до 720 pt по центру (iPad).
//  - `.inlyPrimary` / `.inlyPrimary(_:)` — главная кнопка (borderedProminent, акцент); размеры InlyButtonSize:
//                                hero, wide, tall, compact, watch.
//  - `.inlyDestructive`        — главная кнопка кораллом (остановка).
//  - `.inlySecondary`          — второстепенная `.bordered`, по содержимому или во всю ширину.
//  - `.inlyQuiet`              — тихая текстовая кнопка вторичного цвета.
//  - InlyChip                  — метка-капсула caption2 semibold (чип «популярный»).
//  - InlyBadge                 — бейдж-капсула caption2 bold («LIVE»).
//  - InlyHintText              — подсказка (caption) или мета-строка (caption2) вторичным цветом.
//  - InlyOverlineHeader        — надзаголовок секции ПРОПИСНЫМИ + дополнение справа.
//  - InlyKeyValueRow           — строка «ключ — значение».
//  - InlyStatusText            — статус разговора (iPhone/часы) или настройки (ok/warning).
//
//  КОМПОНЕНТЫ только iPhone (GlassesVoice/DesignSystem/Components)
//  - InlyScreenScaffold        — каркас вкладки: прокрутка, отступ 24, читаемая ширина, мягкий край, фон.
//  - InlySheetScaffold         — каркас листа: NavigationStack, inline-заголовок, кнопка закрытия, тёмная тема.
//  - InlyIconButton            — кнопка-иконка с подписью VoiceOver: plain, bordered 36 × 32, muted.
//  - InlySegmentedPicker       — сегментированный выбор по любому CaseIterable.
//  - InlySecureField           — поле секрета без автоисправления.
//  - InlyFormLinkRow           — строка формы «иконка + подпись»: ссылка или действие.
//  - InlyCardHeader            — заголовок карточки: метка headline + дополнение справа.
//  - InlyErrorCard             — карточка ошибки: столбец с действиями или строка с крестиком.
//  - InlyInlineBanner          — баннер-кнопка (низкий баланс).
//  - InlyMeterBar              — полоса остатка баланса.
//  - InlyLevelMeter            — 5 столбиков уровня микрофона.
//  - InlyIconTextRow           — пункт «иконка в колонке 22 + текст callout».
//  - InlyLegalLinks / InlyLegalLink — ряд юридических ссылок (+ дополнение справа).
//  - InlyHeroTitle             — крупный заголовок экрана (42) или страницы онбординга (28) с подзаголовком.
//  - InlyCaptureImage          — снимок камеры (до 220 pt, радиус 12).
//  - InlyOnboardingScene       — сцены онбординга «Контура» (фигуры и значки кита, свечение; поле 300 × 300);
//                                источник векторных PDF в ассетах (генератор — GlassesVoiceTests/OnboardingArtworkExportTests).
//  - InlyOnboardingArtwork     — рисунок страницы онбординга из ассетов (векторный PDF) квадратом заданной стороны.
//  - InlyURLField              — поле адреса (URL): клавиатура адресов, без автозаглавных и автоисправления.
//  - InlyDestructiveFormRow    — строка формы «иконка + подпись» для необратимого действия (роль .destructive).
//  «Общение» (2.0, GlassesVoice/DesignSystem/Components/Communication):
//  - InlyAvatar                — аватар-инициалы на заливке тона (без инициалов — сова); `InlyAvatar.initials(of:)`.
//  - InlyContactRow            — строка контакта: аватар, имя, подпись, чип языка, шеврон; вся строка — кнопка.
//  - InlyEmptyState            — пустое состояние: сова, заголовок, подзаголовок, столбец кнопок.
//  - InlyTextField             — поле ввода с подписью и пояснением; `isCode` — код «XXXX-XXXX».
//  - InlyQRCode                — QR-код ссылки на светлом поле (QRCodeImage), VoiceOver-подпись.
//  - InlyShareSheet            — системный лист «Поделиться» (UIActivityViewController) с итогом канала.
//  - InlyCallControlButton     — круглая кнопка звонка 64 pt с подписью: normal / on / end.
//  - InlyCallControlBar        — панель кнопок звонка в ряд.
//  - InlyAudioRouteButton      — кнопка «Звук» звонка (как InlyCallControlButton) с меню: телефон / динамик / гарнитуры.
//  - InlyCallMiniBar           — плашка свёрнутого звонка сверху любого экрана: «Вернуться к звонку · 3:05».
//  - InlyVideoSurface          — «экран» видео звонка (кадры WebRTC или декодера реле): заполнить / вписать, зеркало.
//  - InlyVideoTile             — своя камера в углу звонка (PiP) с кнопкой «Сменить камеру».
//  - InlyContactMessageSender  — «Отправить из контактов»: выбор контакта iPhone и «Сообщения» с готовым текстом.
//  - InlyCallStatusBanner      — строка статуса звонка («связь восстанавливается», удержание) с действием.
//
//  КАТАЛОГ И ПРЕВЬЮ (DEBUG)
//  - InlyKitGallery            — все токены и компоненты на одной вью.
//  - `.inlyPreviewCanvas()`    — холст превью: отступ, фон экрана, тёмная тема.
//
//  АССЕТЫ (Shared/Resources/DesignSystem.xcassets, оба таргета; иконки приложений — Assets.xcassets таргетов)
//  - Colors/                   — 13 цветовых наборов кита (sRGB, точные значения); в коде только через InlyColor.
//  - Brand/InlyMark            — знак Inly (SVG, две темы) для экрана запуска и CallKit.
//  - Onboarding/Onboarding*    — четыре сцены онбординга (векторные PDF).
//

import Foundation

/// Пространство имён кита Inly.
enum InlyKit {
    /// Имя кита — для заголовков превью и журнала изменений дизайн-системы.
    static let name = "Inly"
}
