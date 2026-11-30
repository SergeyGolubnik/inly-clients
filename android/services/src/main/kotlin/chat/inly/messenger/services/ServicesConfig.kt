/*
 * ServicesConfig.kt
 * Inly Android · Services · Сборка графа
 *
 * Что делает: передаёт графу сервисов то, что он не создаёт сам: диспетчеры, часы, область приложения, режим, адрес
 * сервера и отладочные флаги запуска.
 * Зачем: всё это задаёт приложение, а тесты подменяют; сам граф про сборку и интент ничего не знает.
 * Связи: создаёт AppContainer в :app; читает ServicesGraph.
 */

package chat.inly.messenger.services

import chat.inly.messenger.core.constants.AppLinks
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.core.util.DispatcherProvider
import chat.inly.messenger.core.util.SystemWallClock
import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.services.call.CallSystem
import chat.inly.messenger.services.call.NoCallSystem
import kotlinx.coroutines.CoroutineScope

/**
 * Настройки графа сервисов.
 *
 * @property dispatchers диспетчеры корутин.
 * @property clock монотонные часы.
 * @property scope область приложения: в ней живут чтение настроек и записи, которые должны пережить экран.
 * @property mode режим: боевой сервер или заглушка.
 * @property backendUrl адрес сервера Inly по умолчанию.
 * @property launchOptions отладочные флаги запуска; в магазинной сборке их нет.
 * @property wallClock календарные часы: даты пушей, которые хранятся между запусками.
 * @property callSystem системный звонок (Telecom, строит :app); без него звонок идёт без системы.
 */
public class ServicesConfig(
    public val dispatchers: DispatcherProvider,
    public val clock: Clock,
    public val scope: CoroutineScope,
    public val mode: ServicesMode = ServicesMode.LIVE,
    public val backendUrl: String = AppLinks.DEFAULT_BACKEND_ADDRESS,
    public val launchOptions: LaunchOptions = LaunchOptions.NONE,
    public val wallClock: WallClock = SystemWallClock(),
    public val callSystem: CallSystem = NoCallSystem,
)
