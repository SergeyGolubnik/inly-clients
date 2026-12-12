/*
 * ChatHeaderActions.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: действия шапки чата одним набором: назад, карточка, звонок, звонок в группе и вход в идущий (C-0071),
 * поиск, закреп, таймер исчезающих (C-0068).
 * Зачем: шапка и плашки получают один параметр, а превью — набор-пустышку.
 * Связи: строится из ChatViewModel; пользуются ChatHeaderView и ChatContent.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatViewModel

/**
 * Действия шапки.
 *
 * @property onBack «назад».
 * @property onOpenContact карточка собеседника.
 * @property onCall позвонить.
 * @property onGroupCall начать звонок в группе (`true` — видео), C-0071.
 * @property onJoinGroupCall войти в идущий звонок группы: id звонка из плашки, C-0071.
 * @property onSearchOpen открыть поиск.
 * @property onSearchClose закрыть поиск.
 * @property onSearchText текст поиска изменился.
 * @property onShowPinned к закреплённому сообщению.
 * @property onUnpin открепить закреплённое.
 * @property onUnpinAll открепить все закреплённые.
 * @property onDisappear «Исчезающие сообщения»: открыть лист выбора срока.
 * @property onDisappearPick срок исчезающих выбран, секунды (`0` — выключить).
 * @property onDisappearDismiss лист выбора срока закрыт.
 */
@Immutable
internal class ChatHeaderActions(
    val onBack: () -> Unit = {},
    val onOpenContact: () -> Unit = {},
    val onCall: () -> Unit = {},
    val onGroupCall: (Boolean) -> Unit = {},
    val onJoinGroupCall: (String) -> Unit = {},
    val onSearchOpen: () -> Unit = {},
    val onSearchClose: () -> Unit = {},
    val onSearchText: (String) -> Unit = {},
    val onShowPinned: (String) -> Unit = {},
    val onUnpin: (String) -> Unit = {},
    val onUnpinAll: () -> Unit = {},
    val onDisappear: () -> Unit = {},
    val onDisappearPick: (Int) -> Unit = {},
    val onDisappearDismiss: () -> Unit = {},
) {
    /** Наборы действий. */
    companion object {
        /** Действия, привязанные к ViewModel [model]; навигация приходит снаружи. */
        fun of(
            model: ChatViewModel,
            onBack: () -> Unit,
            onOpenContact: () -> Unit,
            onCall: () -> Unit,
            onGroupCall: (Boolean) -> Unit = {},
            onJoinGroupCall: (String) -> Unit = {},
        ) = ChatHeaderActions(
            onBack = onBack,
            onOpenContact = onOpenContact,
            onCall = onCall,
            onGroupCall = onGroupCall,
            onJoinGroupCall = onJoinGroupCall,
            onSearchOpen = model.search::onOpen,
            onSearchClose = model.search::onClose,
            onSearchText = model.search::onTextChange,
            onShowPinned = model.search::onShowMessage,
            onUnpin = model.menu::onUnpin,
            onUnpinAll = model.menu::onUnpinAll,
            onDisappear = model::onDisappearOpen,
            onDisappearPick = model::onDisappearPick,
            onDisappearDismiss = model::onDisappearDismiss,
        )
    }
}
