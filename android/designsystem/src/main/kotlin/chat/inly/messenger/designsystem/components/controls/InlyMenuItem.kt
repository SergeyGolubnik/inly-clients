/*
 * InlyMenuItem.kt
 * Inly Android · Кит · Управление
 *
 * Что делает: описывает пункт выпадающего меню кита: подпись, отметку выбранного и действие.
 * Зачем: экраны передают меню данными, а не строят пункты Material 3 сами (вне кита Material запрещён, §6).
 * Связи: InlyDropdownMenu; пользуются плашки языков переводчика и «Пожаловаться» на строке перевода.
 */

package chat.inly.messenger.designsystem.components.controls

import androidx.compose.runtime.Immutable

/**
 * Пункт меню.
 *
 * @property title подпись, уже локализованная.
 * @property onClick действие пункта; меню закрывается само.
 * @property checked пункт выбран сейчас: слева галочка.
 */
@Immutable
public data class InlyMenuItem(
    val title: String,
    val onClick: () -> Unit,
    val checked: Boolean = false,
)
