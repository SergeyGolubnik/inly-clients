/*
 * LinkScreen.kt
 * Inly · Десктоп · Привязка к телефону
 *
 * Что делает: стартовый экран непривязанного десктопа (C-0040, ADR-055): QR `inly-link:<код>` и шаги «Телефон →
 * Настройки → Связанные устройства». Код обновляет DesktopAppState.
 * Зачем: десктоп без телефона не работает — своей регистрации, приглашений и поиска контактов на нём нет.
 * Связи: показывает DesktopApp, пока DesktopGraph.link ≠ LINKED; QR — zxing, как InlyQrCode на Android.
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Сторона QR на экране. */
private val QR_SIZE = 240.dp

/** Белая рамка вокруг QR (тихая зона). */
private val QR_QUIET = 16.dp

/**
 * Экран привязки.
 *
 * @param qr содержимое QR; `null` — кода ещё нет.
 * @param offline нет связи с сервером.
 */
@Composable
fun LinkScreen(qr: String?, offline: Boolean, modifier: Modifier = Modifier) {
    val colors = InlyDesktop.colors
    Box(modifier = modifier.fillMaxSize().background(colors.screenBackground), contentAlignment = Alignment.Center) {
        // Карточка (C-0063): слева QR, справа знак, заголовок и шаги кружками-номерами — как экран входа в веб-версии.
        Row(
            modifier = Modifier
                .background(colors.surfaceCard, InlyRadius.cardShape)
                .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.cardShape)
                .padding(InlySpacing.screen * 2),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.screen * 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.l), modifier = Modifier.widthIn(max = InlySize.illustrationCanvas)) {
                DesktopIconImage(icon = DesktopIcon.MARK, tint = colors.accent, size = InlySize.markHeader)
                Text(DesktopStrings.linkTitle, style = InlyDesktop.typography.style(InlyTextStyle.PAGE_TITLE), color = colors.textPrimary)
                when {
                    offline -> Text(DesktopStrings.linkOffline, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = colors.error)
                    qr == null -> Text(DesktopStrings.linkLoading, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = colors.textSecondary)
                    else -> Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
                        DesktopStrings.linkSteps.lines().filter { it.isNotBlank() }.forEachIndexed { index, line ->
                            StepRow(number = index + 1, text = line.substringAfter(". ", line))
                        }
                    }
                }
            }
            Box(modifier = Modifier.clip(InlyRadius.captureShape).border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.captureShape)) {
                QrImage(qr)
            }
        }
    }
}

/** Шаг привязки: номер в круге акцента и текст. */
@Composable
private fun StepRow(number: Int, text: String) {
    val colors = InlyDesktop.colors
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.m), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(InlySize.unreadBadge + InlySpacing.xxs).background(colors.accent.copy(alpha = InlyOpacity.chipFill), InlyRadius.circle),
            contentAlignment = Alignment.Center,
        ) {
            Text(number.toString(), style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD), color = colors.accent)
        }
        Text(text, style = InlyDesktop.typography.style(InlyTextStyle.BODY), color = colors.textPrimary)
    }
}

/** QR по тексту; без текста — пустая белая подложка. Тот же QR рисует диалог «Пригласить» (C-0042). */
@Composable
internal fun QrImage(text: String?) {
    val matrix = remember(text) { text?.let(::encode) }
    Canvas(modifier = Modifier.background(Color.White).padding(QR_QUIET).size(QR_SIZE)) {
        val grid = matrix ?: return@Canvas
        val cell = size.width / grid.width
        for (y in 0 until grid.height) {
            for (x in 0 until grid.width) {
                if (grid[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell, cell))
            }
        }
    }
}

/** Матрица QR, коррекция M, без своей рамки. */
private fun encode(text: String): BitMatrix? = try {
    QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0),
    )
} catch (_: WriterException) {
    null
}
