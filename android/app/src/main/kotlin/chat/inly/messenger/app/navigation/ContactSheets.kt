/*
 * ContactSheets.kt
 * Inly Android · App · Навигация
 *
 * Что делает: собирает в одно значение четыре экрана «Общения» поверх вкладок: «Добавить контакт», карточку контакта,
 * «Заблокированные» и экран ссылки приглашения.
 * Зачем: граф навигации, панель вкладок и корень передают их вместе, а не четырьмя параметрами (предел длины списка
 * параметров, detekt); слоты нужны, чтобы граф превьюился без ViewModel.
 * Связи: создаёт ContactSheetsFactory (корень); принимают AppRootContent, MainTabScaffold, AppNavHost.
 */

package chat.inly.messenger.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import chat.inly.messenger.features.communication.chat.ChatShare

/**
 * Экраны «Общения» поверх вкладок.
 *
 * @property invite «Добавить контакт» ([onClose] закрывает).
 * @property contact карточка контакта (идентификатор берёт ViewModel из аргументов маршрута).
 * @property chat чат с контактом: «назад», карточка, набор звонка, звонок в группе голосом и видео и вход в идущий
 * (C-0071), присланное содержимое и найденное сообщение, к которому перейти (C-0045); `null` — к низу ленты.
 * @property share выбор получателя для присланного другим приложением содержимого.
 * @property callSetup набор звонка: контакт берёт ViewModel из аргументов маршрута.
 * @property blocked «Заблокированные» ([onBack] закрывает).

 * @property privacy «Конфиденциальность в чатах» из Настроек ([onBack] закрывает).
 * @property storage «Данные и хранилище» из Настроек ([onBack] закрывает).
 * @property linkedDevices «Связанные устройства» из Настроек ([onBack] закрывает).
 * @property sos SOS близким (C-0117), [onClose] закрывает.
 * @property transfer «Перенести на новый телефон» из Настроек ([onBack] закрывает).
 * @property incomingLink экран ссылки приглашения (код берёт ViewModel из аргументов маршрута).
 * @property groupCreate создание группы (C-0051): [onOpenChat] открывает чат новой группы по ключу чата.
 * @property groupInfo «Инфо о группе» (C-0051): id группы берёт ViewModel из аргументов маршрута.
 * @property groupJoin вступление по ссылке группы (C-0051): [onOpenChat] открывает чат группы, в которую вступили.
 */
@Immutable
internal data class ContactSheets(
    val invite: @Composable (onClose: () -> Unit) -> Unit = {},
    val contact: @Composable (onClose: () -> Unit, onCall: (String) -> Unit) -> Unit = { _, _ -> },
    val chat: @Composable (
        onBack: () -> Unit,
        onOpenContact: (String) -> Unit,
        onCall: (String) -> Unit,
        shared: ChatShare,
        scrollToMessageId: String?,
    ) -> Unit = { _, _, _, _, _ -> },
    val share: @Composable (onClose: () -> Unit, onChoose: (contactId: String, share: ChatShare) -> Unit) -> Unit =
        { _, _ -> },
    val callSetup: @Composable (onClose: () -> Unit) -> Unit = {},
    val blocked: @Composable (onBack: () -> Unit) -> Unit = {},
    val privacy: @Composable (onBack: () -> Unit) -> Unit = {},
    val storage: @Composable (onBack: () -> Unit) -> Unit = {},
    val linkedDevices: @Composable (onBack: () -> Unit) -> Unit = {},
    val sos: @Composable (onClose: () -> Unit) -> Unit = {},
    val transfer: @Composable (onBack: () -> Unit) -> Unit = {},
    val incomingLink: @Composable (onClose: () -> Unit) -> Unit = {},
    val groupCreate: @Composable (onClose: () -> Unit, onOpenChat: (String) -> Unit) -> Unit = { _, _ -> },
    val groupInfo: @Composable (onBack: () -> Unit) -> Unit = {},
    val groupJoin: @Composable (onClose: () -> Unit, onOpenChat: (String) -> Unit) -> Unit = { _, _ -> },
)
