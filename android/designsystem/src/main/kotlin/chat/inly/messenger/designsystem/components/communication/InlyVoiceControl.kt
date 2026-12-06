/*
 * InlyVoiceControl.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: данные и команды записи голосового (или видеокружка, C-0054) для композера: идёт ли запись, закреплена
 * ли «замком», сколько записано, подписи и действия (начать по удержанию, отмена влево, замок вверх, отпустить или
 * «Отправить»); в режиме кружка — подпись переключения режима.
 * Зачем: голосовые «как в WhatsApp» (ADR-0037 iOS); запись ведёт ViewModel экрана, композер только рисует и ловит жест.
 * Связи: параметр InlyComposer; собирает ChatViewModel в :features. Аналог на iOS — InlyVoiceControl.swift.
 */

package chat.inly.messenger.designsystem.components.communication

import androidx.compose.runtime.Immutable

/**
 * Запись голосового в композере.
 *
 * @property isRecording идёт запись.
 * @property isLocked запись закреплена «замком»: палец отпущен, запись продолжается.
 * @property elapsed сколько записано («0:07»).
 * @property recordLabel подпись кнопки записи для TalkBack.
 * @property modeLabel подпись переключения режима для TalkBack: «Нажми, чтобы переключить…» (C-0054).
 * @property videoMode кнопка пишет видеокружок, а не голосовое: на ней камера вместо микрофона (C-0054).
 * @property cancelHint подсказка «Влево — отмена».
 * @property lockLabel подпись «замка».
 * @property deleteLabel подпись «Удалить запись».
 * @property sendLabel подпись «Отправить».
 * @property onStart палец лёг на микрофон.
 * @property onCancel отмена: влево или корзина.
 * @property onLock замок: вверх.
 * @property onFinish отпустить (без замка) или «Отправить» (с замком).
 */
@Immutable
public data class InlyVoiceControl(
    val recordLabel: String,
    val cancelHint: String,
    val lockLabel: String,
    val deleteLabel: String,
    val sendLabel: String,
    val onStart: () -> Unit,
    val onCancel: () -> Unit,
    val onLock: () -> Unit,
    val onFinish: () -> Unit,
    val isRecording: Boolean = false,
    val isLocked: Boolean = false,
    val elapsed: String = "",
    val videoMode: Boolean = false,
    val modeLabel: String = "",
)
