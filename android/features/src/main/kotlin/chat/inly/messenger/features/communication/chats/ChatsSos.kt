/*
 * ChatsSos.kt
 * Inly Android · Экраны · Чаты
 *
 * Что делает: кнопка SOS вкладки «Чаты» (C-0117): идёт ли SOS и чем открыть экран.
 * Зачем: вкладка не знает о сервисе SOS, только показывает вход.
 * Связи: собирает AppRoot, рисует ChatsSosButton.
 */

package chat.inly.messenger.features.communication.chats

import androidx.compose.runtime.Immutable

/**
 * Вход в SOS.
 *
 * @property isActive SOS отправлен и отбоя ещё нет, или идёт отсчёт.
 * @property onOpen открыть экран.
 */
@Immutable
public data class ChatsSos(val isActive: Boolean, val onOpen: () -> Unit)
