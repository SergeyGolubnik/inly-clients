/*
 * InlyLegalLink.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: описывает юридическую ссылку — подпись и адрес документа.
 * Зачем: ряд ссылок получает готовый список, а не пары строк.
 * Связи: использует InlyLegalLinks; адреса — константы AppLinks в :core; аналог iOS — InlyLegalLink.swift.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.runtime.Immutable

/**
 * Юридическая ссылка.
 *
 * @property title подпись, уже локализована («Политика», «Условия»).
 * @property url адрес документа.
 */
@Immutable
public data class InlyLegalLink(val title: String, val url: String)
