/*
 * ReleaseLaunchOptions.kt
 * Inly Android · App · Магазинная сборка
 *
 * Что делает: отвечает «флага нет» на любой вопрос об отладочных флагах запуска.
 * Зачем: в магазинной сборке интент не может включить заглушку сервера, демо-режим или сбросить согласие;
 * отладочная реализация (DebugLaunchOptions) в неё не попадает.
 * Связи: реализует LaunchOptions; вызывает MainActivity через `launchOptionsOf`.
 */

package chat.inly.messenger.app.debug

import android.content.Intent
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions

/** Флаги запуска магазинной сборки: интент намеренно не читается — сигнатура общая с отладочной сборкой. */
@Suppress("UNUSED_PARAMETER", "UnusedParameter")
internal fun launchOptionsOf(intent: Intent?): LaunchOptions = ReleaseLaunchOptions

/** В магазинной сборке подстановки кода нет. */
@Suppress("UNUSED_PARAMETER")
internal fun adoptDebugScan(intent: Intent?) = Unit

/** Флаги запуска магазинной сборки: ни одного. */
internal object ReleaseLaunchOptions : LaunchOptions {
    /** Флагов нет. */
    override fun isPresent(option: LaunchOption): Boolean = false
}
