/*
 * RecoveryStatus.kt
 * Inly Android · Services · Резервная фраза
 *
 * Что делает: состояние резервной фразы на сервере (`GET /v1/account/recovery`).
 * Зачем: экран настроек показывает «включена с …» или «выключена».
 * Связи: возвращает RecoveryService.status.
 */

package chat.inly.messenger.services.recovery

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Состояние фразы на сервере.
 *
 * @property enabled фраза включена.
 * @property createdAt когда создана (unix-секунды); `null` — выключена.
 * @property autoCreatedAt когда сохранён ключ автоматического возврата; `null` — его нет (C-0125).
 */
@Serializable
public data class RecoveryStatus(
    val enabled: Boolean,
    @SerialName("created_at") val createdAt: Long? = null,
    @SerialName("auto_created_at") val autoCreatedAt: Long? = null,
)
