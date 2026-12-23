/*
 * AppRoute.kt
 * Inly Android · App · Навигация
 *
 * Что делает: перечисляет маршруты навигации приложения как типы с @Serializable.
 * Зачем: маршрут — тип, а не строка: опечатка не компилируется, аргументы экранов проверяет компилятор.
 * Связи: AppNavHost (граф), AppTab (вкладки).
 */

package chat.inly.messenger.app.navigation

import kotlinx.serialization.Serializable

/** Маршрут навигации. */
@Serializable
internal sealed interface AppRoute {
    /** Вкладка «Чаты». */
    @Serializable
    data object Chats : AppRoute

    /** Вкладка «Настройки». */
    @Serializable
    data object Settings : AppRoute

    /** «Добавить контакт»: «Мой QR» и «Сканировать» (блок D паритета). */
    @Serializable
    data object Invite : AppRoute

    /**
     * Карточка контакта (блок D).
     *
     * @property id идентификатор контакта; ViewModel читает его из аргументов маршрута.
     */
    @Serializable
    data class Contact(val id: String) : AppRoute

    /**
     * Чат с контактом (блок H): сообщения, вложения, голосовые.
     *
     * @property contactId контакт переписки; ViewModel читает его из аргументов маршрута.
     * @property shareText текст, присланный другим приложением («Поделиться»); `null` — обычный вход.
     * @property shareUris адреса присланных файлов.
     * @property shareMimes типы присланных файлов в том же порядке.
     * @property messageId сообщение, к которому перейти после открытия (поиск по всем чатам, C-0045); `null` — к низу
     * ленты.
     */
    @Serializable
    data class Chat(
        val contactId: String,
        val shareText: String? = null,
        val shareUris: List<String> = emptyList(),
        val shareMimes: List<String> = emptyList(),
        val messageId: String? = null,
    ) : AppRoute

    /** Выбор получателя для присланного другим приложением содержимого («Поделиться»). */
    @Serializable
    data object Share : AppRoute

    /**
     * Набор звонка (блок F): языки, перевод, «Позвонить» / «Отправить ссылку».
     *
     * @property contactId контакт, которому звоним; `null` — звонок по ссылке. ViewModel читает его из аргументов.
     */
    @Serializable
    data class CallSetup(val contactId: String? = null) : AppRoute

    /** «Заблокированные» из Настроек (блок D). */
    @Serializable
    data object Blocked : AppRoute

    /**
     * Ссылка приглашения `https://inly.chat/c/<код>` или `inly://c/<код>` (блок D).
     *
     * @property code код приглашения в каноническом виде; ViewModel читает его из аргументов маршрута.
     */
    @Serializable
    data class IncomingLink(val code: String) : AppRoute

    /** «Конфиденциальность в чатах» из Настроек → «Сообщения» (блок J). */
    @Serializable
    data object ChatPrivacy : AppRoute

    /** «Данные и хранилище» из Настроек → «Сообщения» (блок J). */
    @Serializable
    data object Storage : AppRoute

    /** «Связанные устройства» из Настроек → «Мои данные» (C-0040, ADR-055): список, привязка по QR, отвязка. */
    @Serializable
    data object LinkedDevices : AppRoute

    /** SOS близким (C-0117): из Чатов и Настроек. */
    @Serializable
    data object Sos : AppRoute

    /** «Перенести на новый телефон» из Настроек → «Мои данные» (C-0065, ADR-070): сканер QR, перенос, стирание. */
    @Serializable
    data object Transfer : AppRoute

    /** Инструкция (онбординг заново) из Настроек: «Как пользоваться приложением», как лист на iOS. */
    @Serializable
    data object Guide : AppRoute

    /** Создание группы (C-0051, ADR-071): шаг контактов и шаг названия. */
    @Serializable
    data object GroupCreate : AppRoute

    /**
     * «Инфо о группе» (C-0051): участники, роли, ссылка, заявки и жалобы.
     *
     * @property id id группы; ViewModel читает его из аргументов маршрута.
     */
    @Serializable
    data class GroupInfo(val id: String) : AppRoute

    /**
     * Вступление по ссылке группы `https://inly.chat/g/<код>` (C-0051).
     *
     * @property code код ссылки группы; ViewModel читает его из аргументов маршрута.
     */
    @Serializable
    data class GroupJoin(val code: String) : AppRoute
}
