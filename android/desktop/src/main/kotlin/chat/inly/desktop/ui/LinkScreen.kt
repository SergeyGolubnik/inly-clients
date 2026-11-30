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
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
            Text(DesktopStrings.linkTitle, style = InlyDesktop.typography.style(InlyTextStyle.SCREEN_TITLE), color = colors.textPrimary)
            QrImage(qr)
            Text(
                text = when {
                    offline -> DesktopStrings.linkOffline
                    qr == null -> DesktopStrings.linkLoading
                    else -> DesktopStrings.linkSteps
                },
                style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                color = colors.textSecondary,
            )
        }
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
