/*
 * LinkedDevicesViewModel.kt
 * Inly Android · Настройки · Связанные устройства · ViewModel
 *
 * Что делает: при открытии читает список устройств учётной записи, привязывает устройство по коду из QR (сканера) и
 * отвязывает выбранное после вопроса; отказ сервера показывает текстом над списком.
 * Зачем: десктоп работает только как привязанное устройство телефона (C-0040, ADR-055), поэтому список, привязка и
 * отвязка живут рядом; источник правды — сервер.
 * Связи: LinkedDevicesService (список, link, unlink); рисует LinkedDevicesScreen; причина отказа —
 * LinkedDevicesFailureDisplay.
 */

package chat.inly.messenger.features.settings.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.devices.LINK_QR_PREFIX
import chat.inly.messenger.services.devices.LinkedDevice
import chat.inly.messenger.services.devices.LinkedDevicesService
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel экрана «Связанные устройства».
 *
 * @property devices устройства учётной записи на сервере.
 */
public class LinkedDevicesViewModel(private val devices: LinkedDevicesService) : ViewModel() {
    /** Что решает сам экран: загрузка, отказ, сканер и вопрос «Отвязать?». */
    private val local = MutableStateFlow(LinkedDevicesUiState(devices.devices.value.toImmutableList()))

    /** Идёт привязка: второй код из кадра не отправляется. */
    private var linking = false

    /** Список сервера и состояние экрана; пока на экран никто не подписан, сбор стоит. */
    public val uiState: StateFlow<LinkedDevicesUiState> =
        combine(devices.devices, local) { list, state -> state.copy(devices = list.toImmutableList()) }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            local.value,
        )

    /** Экран открыт: список читается с сервера. */
    public fun onAppear() {
        refresh()
    }

    /** «Повторить» после отказа: список читается снова. */
    public fun onRetry() {
        refresh()
    }

    /** «Привязать устройство»: открывается сканер QR. */
    public fun onStartScan() {
        local.update { state -> state.copy(isScanning = true, error = null) }
    }

    /** Сканер закрыт без кода. */
    public fun onCancelScan() {
        local.update { state -> state.copy(isScanning = false) }
    }

    /**
     * В кадре прочитан текст [scanned]. Подходит только содержимое QR привязки (префикс `inly-link:`): сканер
     * закрывается, устройство привязывается, список обновляет сам сервис.
     */
    public fun onScanned(scanned: String) {
        if (linking || !scanned.startsWith(LINK_QR_PREFIX)) return
        linking = true
        local.update { state -> state.copy(isScanning = false) }
        viewModelScope.launch {
            val result = devices.link(scanned)
            linking = false
            local.update { state ->
                when (result) {
                    is BackendResult.Success -> state.copy(error = null)
                    is BackendResult.Failure -> state.copy(error = result.error.linkedDevicesReason())
                }
            }
        }
    }

    /** «Отвязать» у устройства [device]: открывается вопрос. */
    public fun onAskUnlink(device: LinkedDevice) {
        local.update { state -> state.copy(unlinkTarget = device) }
    }

    /** Ответ на вопрос «Отвязать?»: «Отвязать» убирает устройство с сервера, «Отмена» — ничего. */
    public fun onUnlinkAnswered(confirmed: Boolean) {
        val target = local.value.unlinkTarget ?: return
        local.update { state -> state.copy(unlinkTarget = null) }
        if (!confirmed) return
        viewModelScope.launch {
            val result = devices.unlink(target.id)
            if (result is BackendResult.Failure) {
                local.update { state -> state.copy(error = result.error.linkedDevicesReason()) }
            }
        }
    }

    /** Читает список с сервера; отказ показывается над списком. */
    private fun refresh() {
        local.update { state -> state.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val result = devices.refresh()
            local.update { state ->
                when (result) {
                    is BackendResult.Success -> state.copy(isLoading = false)
                    is BackendResult.Failure -> state.copy(
                        isLoading = false,
                        error = result.error.linkedDevicesReason(),
                    )
                }
            }
        }
    }

    /** Постоянные значения. */
    private companion object {
        /** Сколько состояние живёт без подписчиков: поворот экрана не перечитывает список заново. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
