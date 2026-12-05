/*
 * DebugLaunchOptions.kt
 * Inly Android · App · Отладка
 *
 * Что делает: читает отладочные флаги запуска из логических extras интента:
 * `adb shell am start -S -n chat.inly.messenger/chat.inly.messenger.app.MainActivity --ez stubBackend true`.
 * Зачем: UI-тесты, скриншоты и проверка на эмуляторе управляют приложением без пересборки; в магазинной сборке
 * этого файла нет — там ReleaseLaunchOptions, и флаги не действуют.
 * Связи: реализует LaunchOptions; имена флагов — LaunchOption; вызывает MainActivity через `launchOptionsOf`.
 */

package chat.inly.messenger.app.debug

import android.content.Intent
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.features.transfer.TransferSendViewModel

/** Флаги запуска отладочной сборки — из интента [intent]. */
internal fun launchOptionsOf(intent: Intent?): LaunchOptions = DebugLaunchOptions(intent)

/** Пульт: код QR переноса из extra `inly.debugScan` — сканер старого телефона возьмёт его вместо камеры. */
internal fun adoptDebugScan(intent: Intent?) {
    intent?.getStringExtra("inly.debugScan")?.let { code -> TransferSendViewModel.debugScanCode = code }
}

/**
 * Флаги запуска из extras интента.
 *
 * @param intent интент, которым запущена Activity.
 */
internal class DebugLaunchOptions(intent: Intent?) : LaunchOptions {
    /** Флаги, переданные со значением `true`; читаются один раз при создании. */
    private val present: Set<LaunchOption> =
        LaunchOption.entries.filter { option -> intent?.getBooleanExtra(option.key, false) == true }.toSet()

    /** Передан ли флаг при запуске. */
    override fun isPresent(option: LaunchOption): Boolean = option in present
}
