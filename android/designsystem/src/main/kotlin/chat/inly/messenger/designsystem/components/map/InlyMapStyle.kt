/*
 * InlyMapStyle.kt
 * Inly Android · DesignSystem · Карта
 *
 * Что делает: цвета и шрифт карты.
 * Зачем: темы телефона и компьютера собираются по-разному, карта у них общая (C-0118).
 * Связи: InlyTileMap.
 */

package chat.inly.messenger.designsystem.components.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/**
 * Цвета и шрифт карты.
 *
 * @property ground фон, пока плитка не загружена.
 * @property accent точка и круг точности.
 * @property muted точка, которая давно не обновлялась.
 * @property plate подложка подписей.
 * @property label стиль подписей.
 * @property dark тёмная тема: плитки приглушаются.
 */
public data class InlyMapStyle(
    val ground: Color,
    val accent: Color,
    val muted: Color,
    val plate: Color,
    val label: TextStyle,
    val dark: Boolean,
)
