/*
 * PushState.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: состояние пушей для экранов: разрешение, согласие на советы и новости, открыт ли лист согласия и ждёт
 * ли приложение системного запроса разрешения.
 * Зачем: корень показывает лист и системный запрос, Настройки — выключатель и строки действий; всё выводится из одного
 * состояния сервиса (MVVM, ADR-A04).
 * Связи: PushService.state; читают RootViewModel, PushConsentViewModel, SettingsViewModel.
 */

package chat.inly.messenger.services.push

/**
 * Состояние пушей.
 *
 * @property permission разрешение на уведомления; `null` — ещё не прочитано.
 * @property marketing советы и новости включены (пока пользователь не отказался).
 * @property isPresented открыт лист согласия на уведомления.
 * @property requestsPermission корень должен показать системный запрос разрешения (Android 13+) и погасить просьбу.
 */
public data class PushState(
    val permission: PushPermission? = null,
    val marketing: Boolean = true,
    val isPresented: Boolean = false,
    val requestsPermission: Boolean = false,
)
