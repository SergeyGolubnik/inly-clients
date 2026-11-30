/*
 * RootUiState.kt
 * Inly Android · App · Корень интерфейса
 *
 * Что делает: описывает состояние корня приложения: первый слой (онбординг или вкладки), открыт ли лист уведомлений,
 * ждёт ли системный запрос разрешения на уведомления и куда ведёт касание пуша.
 * Зачем: корень рисует состояние и ничего не решает сам (MVVM); состояние не хранится — оно выводится из
 * сервисов (.tech/conventions.md §2).
 * Связи: строит RootViewModel; рисуют AppRoot и MainTabScaffold.
 */

package chat.inly.messenger.app.root

import androidx.compose.runtime.Immutable
import chat.inly.messenger.services.push.PushLink

/**
 * Состояние корня приложения.
 *
 * @property gate первый слой: загрузка, онбординг или вкладки.
 * @property isPushConsentPresented открыт ли лист согласия на уведомления.
 * @property requestsNotificationPermission корень должен показать системный запрос разрешения на уведомления.
 * @property pushLink куда ведёт касание пуша; `null` — переходить некуда.
 * @property inviteCode код ссылки приглашения из интента; `null` — ссылки нет или она уже показана.
 */
@Immutable
internal data class RootUiState(
    val gate: RootGate = RootGate.LOADING,
    val isPushConsentPresented: Boolean = false,
    val requestsNotificationPermission: Boolean = false,
    val pushLink: PushLink? = null,
    val inviteCode: String? = null,
)
