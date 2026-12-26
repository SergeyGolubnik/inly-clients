/*
 * InlySize.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: фиксированные размеры кита — ширина колонки, размеры знака Inly, иконок, кнопок, полос и иллюстраций.
 * Зачем: экраны не пишут числа в `size`, `width`, `height` (правило R3); значения — из iOS, в dp.
 * Связи: InlyMark, InlyMeterBar, InlyLevelMeter, InlyCaptureImage, кнопки, онбординг; аналог iOS — InlySize.swift.
 */

package chat.inly.messenger.designsystem.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Размеры кита. */
public object InlySize {
    /** Ширина колонки на планшете и раскрытом складном телефоне: карточки не растягиваются на весь экран. */
    public val readableWidth: Dp = 720.dp

    /** Ширина хвостика пузыря сообщения: поле сбоку, которое отодвигает пузыри от края (как iOS `bubbleTail`, 6). */
    public val bubbleTail: Dp = 6.dp

    /** Высота хвостика пузыря, от верхнего угла (как iOS `bubbleTailHeight`, 12). */
    public val bubbleTailHeight: Dp = 12.dp

    /** Минимальная зона нажатия (требование доступности Android). */
    public val touchTarget: Dp = 48.dp

    /** Тонкая линия: обводка карточки. */
    public val hairline: Dp = 1.dp

    /** Знак Inly в шапке листа и в строке. */
    public val markHeader: Dp = 56.dp

    /** Знак Inly на иллюстрации и в галерее кита. */
    public val markIllustration: Dp = 84.dp

    /** Шар разговора по умолчанию. */
    public val orb: Dp = 120.dp

    /** Иконка в строке текста, на кнопке, в заголовке карточки. */
    public val icon: Dp = 20.dp

    /** Мелкая иконка: чип-источник. */
    public val iconSmall: Dp = 14.dp

    /** Иконка вкладки и панели навигации. */
    public val iconLarge: Dp = 24.dp

    /** Колонка иконки в ряду «иконка + текст» (лист согласия). */
    public val iconColumn: Dp = 22.dp

    /** Символ фазы разговора. */
    public val phaseSymbol: Dp = 34.dp

    /** Высота рамки символа фазы разговора; образец цвета в каталоге. */
    public val phaseSymbolFrame: Dp = 44.dp

    /** Ширина кнопки-иконки в рамке (обмен языков). */
    public val borderedIconWidth: Dp = 44.dp

    /** Высота кнопки-иконки в рамке (обмен языков). */
    public val borderedIconHeight: Dp = 36.dp

    /** Высота главной кнопки `HERO`: «Начать разговор», «Начать перевод». */
    public val buttonHero: Dp = 54.dp

    /** Высота главной кнопки `TALL`: «Далее» в онбординге. */
    public val buttonTall: Dp = 50.dp

    /** Высота главной кнопки `WIDE` и второстепенной кнопки во всю ширину. */
    public val buttonWide: Dp = 48.dp

    /** Высота компактной главной, второстепенной и тихой кнопок. */
    public val buttonCompact: Dp = 40.dp

    /** Минимальная ширина компактной кнопки покупки (цена или индикатор загрузки). */
    public val compactButtonMinWidth: Dp = 64.dp

    /** Высота строки формы и поля ввода. */
    public val formRow: Dp = 52.dp

    /** Максимальная высота снимка камеры в карточке. */
    public val captureMaxHeight: Dp = 220.dp

    /** Толщина обводки выбранной плашки языка. */
    public val selectionStroke: Dp = 2.dp

    /** Высота полосы баланса. */
    public val meterBarHeight: Dp = 8.dp

    /** Диаметр индикатора загрузки (`ProgressView` iOS в кнопке и карточке). */
    public val progressIndicator: Dp = 20.dp

    /** Толщина кольца индикатора загрузки. */
    public val progressIndicatorStroke: Dp = 2.dp

    /** Минимальная видимая ширина заполнения полосы баланса (если остаток не нулевой). */
    public val meterBarMinVisible: Dp = 8.dp

    /** Число столбиков индикатора уровня микрофона. */
    public const val levelBarCount: Int = 5

    /** Ширина столбика индикатора уровня. */
    public val levelBarWidth: Dp = 3.dp

    /** Высота первого (самого низкого) столбика. */
    public val levelBarBaseHeight: Dp = 4.dp

    /** Прирост высоты каждого следующего столбика. */
    public val levelBarStep: Dp = 3.dp

    /** Общая высота индикатора уровня. */
    public val levelMeterHeight: Dp = 16.dp

    /** Доля уровня, при которой загорается последний столбик (порог столбика = (i + 1) / 5 × 0.8). */
    public const val levelMeterGain: Float = 0.8f

    /** Ширина цветной полоски у текущей (крупной) строки перевода. */
    public val stripeHero: Dp = 4.dp

    /** Ширина цветной полоски у прежних строк перевода. */
    public val stripe: Dp = 3.dp

    /** Сторона сцены иллюстрации: рисуется в поле 300 × 300 и масштабируется. */
    public val illustrationCanvas: Dp = 300.dp

    /** Минимальная сторона сцены на коротких экранах. */
    public val illustrationMin: Dp = 180.dp

    /** Предел стороны сцены при крупном шрифте. */
    public val illustrationLargeFontCap: Dp = 200.dp

    /** Доля высоты страницы под сцену. */
    public const val illustrationHeightFactor: Float = 0.42f

    /** Круглый значок с символом на сцене. */
    public val illustrationBadge: Dp = 64.dp

    /** Точка страницы в листалке. */
    public val pageDot: Dp = 8.dp

    /** Аватар в строке контакта. */
    public val avatarRow: Dp = 44.dp

    /** Круглая кнопка панели звонка (как iOS `callControlSize`): 64 dp, зона нажатия больше минимума. */
    public val callButton: Dp = 64.dp

    /** Аватар на экране звонка. */
    public val callAvatar: Dp = 120.dp

    /** Аватар на «Моём QR» и в профиле. */
    public val avatarLarge: Dp = 88.dp

    /** Сторона QR-кода. */
    public val qrCode: Dp = 240.dp

    /** Тихая зона вокруг QR-кода внутри белой подложки: без неё камера не находит края кода. */
    public val qrQuietZone: Dp = 16.dp

    /** Высота окна камеры при сканировании QR. */
    public val qrScanner: Dp = 320.dp

    /** Минимальная высота строки контакта. */
    public val contactRow: Dp = 56.dp

    /** Ширина фото и видео в пузыре. */
    public val mediaWidth: Dp = 240.dp

    /** Самое узкое соотношение сторон фото в пузыре (ширина / высота): вертикальные кадры не вытягивают ленту. */
    public const val mediaMinAspect: Float = 0.6f

    /** Самое широкое соотношение сторон фото в пузыре. */
    public const val mediaMaxAspect: Float = 1.8f

    /** Круглая кнопка в пузыре и композере: «играть», «скачать», «отправить». */
    public val roundButton: Dp = 40.dp

    /** Своя камера в углу звонка: ширина (видеозвонок, блок G). */
    public val videoTileWidth: Dp = 108.dp

    /** Своя камера в углу звонка: высота. */
    public val videoTileHeight: Dp = 144.dp

    /** Ширина полосы проигрывания голосового. */
    public val voiceTrackWidth: Dp = 160.dp

    /** Высота полосы проигрывания голосового. */
    public val voiceTrackHeight: Dp = 4.dp

    /** Полоска цитаты ответа в пузыре. */
    public val quoteBar: Dp = 3.dp

    /** Поле ввода сообщения: наименьшая и наибольшая высота. */
    public val composerMinHeight: Dp = 44.dp

    /** Наибольшая высота поля ввода сообщения: дальше поле прокручивается. */
    public val composerMaxHeight: Dp = 140.dp

    /** Значок непрочитанных в строке чата. */
    public val unreadBadge: Dp = 22.dp

    /** Миниатюра закреплённого сообщения. */
    public val pinnedBarHeight: Dp = 48.dp

    /** Кнопка цифры на экране кода-пароля (C-0047). */
    public val pinKey: Dp = 72.dp

    /** Точка введённой цифры кода-пароля. */
    public val pinDot: Dp = 14.dp

    /** Стикер в ленте (C-0072): картинка без пузыря. */
    public val sticker: Dp = 160.dp

    /** Обложка набора в ряду вкладок листа стикеров (C-0072). */
    public val stickerTab: Dp = 32.dp

    /** Самая узкая ячейка сетки стикеров: четыре колонки на телефоне, больше — на планшете. */
    public val stickerCell: Dp = 76.dp

    /** Наименьшая высота сетки: лист не прыгает при смене вкладки. */
    public val stickerGridMin: Dp = 320.dp
}
