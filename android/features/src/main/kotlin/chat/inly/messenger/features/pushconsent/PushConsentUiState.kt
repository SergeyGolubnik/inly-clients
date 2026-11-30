/*
 * PushConsentUiState.kt
 * Inly Android · Уведомления: лист согласия · Состояние
 *
 * Что делает: описывает состояние листа согласия на уведомления: пункты по порядку.
 * Зачем: экран рисует состояние и ничего не решает сам (MVVM, .tech/conventions.md §2).
 * Связи: создаёт PushConsentViewModel; рисует PushConsentScreen.
 */

package chat.inly.messenger.features.pushconsent

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.pushconsent.model.PushConsentPoint
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * Состояние листа согласия на уведомления.
 *
 * @property points что будет приходить — по порядку.
 */
@Immutable
public data class PushConsentUiState(
    val points: ImmutableList<PushConsentPoint> = PushConsentPoint.entries.toImmutableList(),
)
