/*
 * LinkedDevicesUiState.kt
 * Inly Android · Настройки · Связанные устройства · Состояние
 *
 * Что делает: описывает экран «Связанные устройства»: список устройств учётной записи, идёт ли загрузка, текст отказа,
 * открыт ли сканер QR, какое устройство ждёт ответа на «Отвязать?» и можно ли ещё привязать одно.
 * Зачем: экран рисует только его (MVVM); даты привязки и активности остаются секундами — их раскладывает экран на языке
 * телефона в момент показа (conventions.md §7).
 * Связи: строит LinkedDevicesViewModel; рисует LinkedDevicesScreen.
 */

package chat.inly.messenger.features.settings.devices

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.devices.LinkedDevice
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние экрана «Связанные устройства».
 *
 * @property devices устройства учётной записи; телефон учётной записи первым.
 * @property isLoading список читается с сервера.
 * @property error текст отказа сервера; `null` — всё в порядке.
 * @property isScanning открыт сканер QR (состояние того же экрана).
 * @property unlinkTarget устройство, у которого спросили «Отвязать?»; `null` — вопроса нет.
 */
@Immutable
public data class LinkedDevicesUiState(
    val devices: ImmutableList<LinkedDevice> = persistentListOf(),
    val isLoading: Boolean = false,
    val error: UiText? = null,
    val isScanning: Boolean = false,
    val unlinkTarget: LinkedDevice? = null,
) {
    /** Ещё можно привязать устройство: привязанных меньше [MAX_LINKED]. */
    val canLink: Boolean get() = devices.count { device -> !device.primary } < MAX_LINKED
}

/** Сколько устройств, кроме телефона, разрешает сервер. */
internal const val MAX_LINKED: Int = 4
