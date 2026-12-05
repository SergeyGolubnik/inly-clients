/*
 * ChatReactionChip.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: одна реакция группы в ленте: эмодзи, сколько участников её поставили и моя ли она.
 * Зачем: в группе реакций много — вместо пары «моя/собеседника» пузырь показывает сводку по эмодзи, а моя реакция
 * выделена цветом (protocol/groups.md, `reactions.members`).
 * Связи: поле строки ChatMessageRow; строит ChatRowBuilder из `ChatMessage.memberReactions`; рисует ChatBubbleItem
 * чипами кита (InlyChip).
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable

/**
 * Реакция участников группы.
 *
 * @property emoji эмодзи реакции.
 * @property count сколько участников её поставили.
 * @property mine моя реакция: показывается цветом акцента.
 */
@Immutable
public data class ChatReactionChip(
    val emoji: String,
    val count: Int,
    val mine: Boolean,
)
