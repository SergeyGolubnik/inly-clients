/*
 * DeviceId.kt
 * Inly Android · Models · Устройство
 *
 * Что делает: даёт идентификатору устройства собственный тип.
 * Зачем: UUID устройства — ключ кошелька на сервере; отдельный тип не даёт перепутать его с токеном или
 * отпечатком, которые тоже строки.
 * Связи: создаёт DeviceIdentity в :services; уходит на сервер как `app_account_token`.
 */

package chat.inly.messenger.models.device

/**
 * Идентификатор устройства: UUID в нижнем регистре, созданный приложением один раз.
 *
 * @property value строка UUID — так её хранит сервер.
 */
@JvmInline
public value class DeviceId(public val value: String)
