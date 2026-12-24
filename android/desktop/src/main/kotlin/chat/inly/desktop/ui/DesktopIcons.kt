/*
 * DesktopIcons.kt
 * Inly · Десктоп · Иконки кита
 *
 * Что делает: рисует иконки кита (vector XML из android/designsystem/res/drawable, в ресурсах — kit/<имя>.xml) на
 * десктопе: читает XML один раз, подменяет Android-ссылки на цвет белым и красит иконку цветом темы.
 * Зачем: InlyIcon кита держит Android R и в десктоп не входит; значки те же, без своих копий (C-0063).
 * Связи: build.gradle.kts (processResources → kit/), экраны десктопа.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.loadXmlImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import org.xml.sax.InputSource
import java.io.StringReader

/** Иконка кита на десктопе: имя файла в designsystem/res/drawable без «.xml». */
enum class DesktopIcon(val file: String) {
    ADD("sova_ic_add"),

    /** Избранное. */
    STAR("sova_ic_star_outline"),

    /** Все чаты. */
    CHAT("sova_ic_chat"),

    /** Меню группы. */
    MORE("sova_ic_more_vert"),

    /** Список покупок. */
    SHOPPING("sova_ic_shopping_cart"),

    /** Календарь группы. */
    CALENDAR("sova_ic_event"),

    /** Альбомы группы. */
    ALBUM("sova_ic_photo_library"),

    /** Напоминание о событии. */
    REMINDER("sova_ic_notifications_active"),
    ADD_CONTACT("sova_ic_person_add"),
    QR_CODE("sova_ic_qr_code_2"),
    LINK("sova_ic_link"),
    SETTINGS("sova_ic_settings"),
    SEARCH("sova_ic_search"),
    CLOSE("sova_ic_close"),
    CALL("sova_ic_call"),
    CALL_END("sova_ic_call_end"),
    VIDEO("sova_ic_videocam"),
    PLAY("sova_ic_play_arrow"),
    MIC("sova_ic_mic"),
    MIC_OFF("sova_ic_mic_off"),
    RENAME("sova_ic_edit"),
    ATTACH("sova_ic_attach_file"),
    STICKER("sova_ic_emoji_emotions"),
    SEND("sova_ic_send"),
    FILE("sova_ic_insert_drive_file"),
    DOWNLOAD("sova_ic_download"),
    PIN("sova_ic_push_pin"),
    SENDING("sova_ic_schedule"),
    SENT("sova_ic_done"),
    DELIVERED("sova_ic_done_all"),
    FAILED("sova_ic_error_outline"),
    COPY("sova_ic_content_copy"),
    HOME("sova_ic_home"),
    PLACE("sova_ic_place"),
    LOCATION("sova_ic_near_me"),
    ZOOM_OUT("sova_ic_remove"),
    MARK("inly_mark"),
}

/** Прочитанные векторы: XML разбирается один раз на иконку. */
private val vectors = mutableMapOf<DesktopIcon, ImageVector>()

/** Цвет в XML: Android-ссылки (@android:color/…, ?attr/…) парсер десктопа не знает — заменяем белым, красит тема. */
private val androidColorRef = Regex("=\"[@?][^\"]*\"")

/** Вектор иконки из ресурсов kit/. */
private fun vectorOf(icon: DesktopIcon): ImageVector = vectors.getOrPut(icon) { loadKitVector(icon.file) }

/** Вектор кита по имени файла в designsystem/res/drawable без «.xml». */
internal fun loadKitVector(file: String): ImageVector {
    val raw = DesktopIcon::class.java.getResourceAsStream("/kit/$file.xml")
        ?.use { it.readBytes().decodeToString() }
        ?: error("нет рисунка kit/$file.xml")
    val xml = raw.replace(androidColorRef, "=\"#FFFFFFFF\"")
    return loadXmlImageVector(InputSource(StringReader(xml)), Density(1f))
}

/** Иконка кита размером [size], цветом [tint]; [description] — для VoiceOver, `null` — иконка декоративная. */
@Composable
fun DesktopIconImage(
    icon: DesktopIcon,
    tint: Color,
    size: Dp = InlySize.icon,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = rememberVectorPainter(vectorOf(icon)),
        contentDescription = description,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier.size(size),
    )
}

/** Задержка подсказки кнопки-иконки, мс. */
private const val TOOLTIP_DELAY_MILLIS = 500

/**
 * Кнопка-иконка с подсказкой при наведении (на десктопе вместо подписи): круг [InlySize.roundButton],
 * [description] — подсказка и имя для VoiceOver.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DesktopIconButton(
    icon: DesktopIcon,
    description: String,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    TooltipArea(
        tooltip = {
            Text(
                text = description,
                style = InlyDesktop.typography.style(InlyTextStyle.CAPTION),
                color = colors.textPrimary,
                modifier = Modifier
                    .background(colors.surfaceCard, InlyRadius.languageChipShape)
                    .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.languageChipShape)
                    .padding(horizontal = InlySpacing.s, vertical = InlySpacing.xxs),
            )
        },
        delayMillis = TOOLTIP_DELAY_MILLIS,
        modifier = modifier,
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(InlySize.roundButton)) {
            DesktopIconImage(icon = icon, tint = tint, description = description)
        }
    }
}
