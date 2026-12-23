/*
 * NotificationIds.kt
 * Inly Android · Core · Константы
 *
 * Что делает: хранит каналы и номера уведомлений «Советы и новости» (пуши сервера), звонков и сообщений.
 * Зачем: канал создаёт приложение (NotificationChannels в :app), уведомление показывает InlyMessagingService (:app),
 * а сервис пушей (:services) проверяет, не выключил ли пользователь этот канал, — значение нужно двум модулям.
 * Канал после выхода приложения не переименовывать: новый идентификатор — новый канал, выбор пользователя потеряется.
 * Связи: NotificationChannels, InlyMessagingService, AndroidPushSystem. Канал идущей сессии —
 * NotificationChannels.SESSION.
 */

package chat.inly.messenger.core.constants

/** Каналы и номера уведомлений пушей, звонков и сообщений. Значения не менять. */
public object NotificationIds {
    /** Канал пушей сервера: советы и новости Inly (маркетинг — только с согласием, днём, не чаще раза в день). */
    public const val NEWS_CHANNEL: String = "news"

    /** Номер уведомления пуша сервера: новый пуш заменяет прежний, а не копится в шторке. */
    public const val NEWS_NOTIFICATION: Int = 2001

    /** Канал звонков: входящие (мелодия, экран блокировки) и пропущенные. Идущий звонок — в канале сессии. */
    public const val CALLS_CHANNEL: String = "calls"

    /** Номер уведомления входящего звонка: оно же открывает экран звонка поверх экрана блокировки. */
    public const val CALL_INCOMING_NOTIFICATION: Int = 2003

    /** Номер уведомления идущего звонка (foreground-сервис `phoneCall`). */
    public const val CALL_ONGOING_NOTIFICATION: Int = 2004

    /** Идущая трансляция геопозиции (C-0118). */
    public const val LIVE_LOCATION_NOTIFICATION: Int = 2010

    /** Номер уведомления пропущенного звонка и сообщений «открыл ссылку» / «снова на связи». */
    public const val CALL_MISSED_NOTIFICATION: Int = 2005

    /** Номер уведомления «Разрешите микрофон» после входящего без разрешения. */
    public const val CALL_MICROPHONE_NOTIFICATION: Int = 2006

    /** Канал сообщений: новое сообщение от контакта (звук по умолчанию, видно на экране блокировки без текста). */
    public const val MESSAGES_CHANNEL: String = "messages"

    /** Номер уведомления «Новое сообщение»; у каждого контакта своя метка, поэтому они не затирают друг друга. */
    public const val MESSAGE_NOTIFICATION: Int = 2007

    /** Номер уведомления «Звонок в группе» (C-0071); у каждого звонка своя метка. */
    public const val GROUP_CALL_INCOMING_NOTIFICATION: Int = 2008

    /** Номер уведомления «Пропущенный звонок в группе». */
    public const val GROUP_CALL_MISSED_NOTIFICATION: Int = 2009

    /** Канал SOS близких (C-0117): баннер и вибрация, звук ведёт приложение (ADR-110). */
    public const val SOS_CHANNEL: String = "sos_alarm"

    /** Прежний канал SOS со своим звуком (сборки 52 и 53): удаляется при запуске. */
    public const val SOS_CHANNEL_OLD: String = "sos"

    /** Номер уведомления SOS; у каждого контакта своя метка. */
    public const val SOS_NOTIFICATION: Int = 2011

    /** Канал напоминаний календаря групп (C-0115): локальные, без сервера. */
    public const val CALENDAR_CHANNEL: String = "calendar"

    /** Номер напоминания календаря; у каждого события своя метка. */
    public const val CALENDAR_NOTIFICATION: Int = 2010
}
