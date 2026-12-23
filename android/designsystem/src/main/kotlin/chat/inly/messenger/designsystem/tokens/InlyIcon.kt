/*
 * InlyIcon.kt
 * Inly Android · Кит «Sova» · Токены
 *
 * Что делает: перечисляет все иконки приложения и их векторные картинки в ресурсах кита.
 * Зачем: экраны не пишут `Icons.*` и идентификаторы картинок сами (правило R3); имена — те же роли, что у
 * `InlySymbol` на iOS, картинки — Material Icons (Rounded) вместо SF Symbols.
 * Связи: рисует InlyIconImage; картинки — designsystem/src/main/res/drawable/sova_ic_*.xml; новая иконка — сначала
 * файл в drawable, потом элемент здесь.
 */

package chat.inly.messenger.designsystem.tokens

import androidx.annotation.DrawableRes
import chat.inly.messenger.designsystem.R

/**
 * Иконка кита.
 *
 * @property resId векторная картинка иконки в ресурсах кита.
 */
public enum class InlyIcon(@DrawableRes public val resId: Int) {
    /** Вкладка «Чаты». */
    TAB_CHATS(R.drawable.sova_ic_chat_bubble),

    /** «+» в шапке «Чатов»: добавить контакт или позвонить по ссылке. */
    ADD(R.drawable.sova_ic_add),

    /** Добавить контакт. */
    ADD_CONTACT(R.drawable.sova_ic_person_add),

    /** Блок контакта. */
    BLOCK(R.drawable.sova_ic_block),

    /** Переименовать контакт («Как записать?»). */
    RENAME(R.drawable.sova_ic_edit),

    /** «Мой QR». */
    QR_CODE(R.drawable.sova_ic_qr_code_2),

    /** Сканировать QR. */
    QR_SCAN(R.drawable.sova_ic_qr_code_scanner),

    /** Выбрать фото профиля. */
    ADD_PHOTO(R.drawable.sova_ic_add_a_photo),

    /** Человек без фото (аватар). */
    PERSON(R.drawable.sova_ic_person),

    /** Вкладка «Разговор». */
    TAB_CONVERSATION(R.drawable.sova_ic_graphic_eq),

    /** Вкладка «Баланс»; оплата на иллюстрации. */
    TAB_BALANCE(R.drawable.sova_ic_credit_card),

    /** Начать разговор, «обработка» в согласии. */
    START(R.drawable.sova_ic_graphic_eq),

    /** Остановить разговор. */
    STOP(R.drawable.sova_ic_stop),

    /** Микрофон: «говорить», фаза «слушаю». */
    TALK(R.drawable.sova_ic_mic),

    /** Посмотреть камерой. */
    LOOK(R.drawable.sova_ic_photo_camera),

    /** Настройки (шестерёнка в шапке). */
    SETTINGS(R.drawable.sova_ic_settings),

    /** Обновить (маршрут, баланс). */
    REFRESH(R.drawable.sova_ic_refresh),

    /** Поменять языки местами. */
    SWAP_LANGUAGES(R.drawable.sova_ic_swap_horiz),

    /** Отметка выбранного языка в меню. */
    CHECKMARK(R.drawable.sova_ic_check),

    /** Закрыть ошибку или лист. */
    CLOSE(R.drawable.sova_ic_close),

    /** Удалить заметку. */
    REMOVE_ITEM(R.drawable.sova_ic_highlight_off),

    /** Стрелка строки формы, открывающей следующий экран. */
    CHEVRON(R.drawable.sova_ic_chevron_right),

    /** Строка формы, открывающая ссылку вне приложения. */
    OPEN_EXTERNAL(R.drawable.sova_ic_open_in_new),

    /** Фаза «выключено». */
    PHASE_IDLE(R.drawable.sova_ic_mic_none),

    /** Фаза «подключение». */
    PHASE_CONNECTING(R.drawable.sova_ic_wifi_tethering),

    /** Фаза «слышу» (пользователь говорит). */
    PHASE_HEARING(R.drawable.sova_ic_record_voice_over),

    /** Фаза «думаю». */
    PHASE_THINKING(R.drawable.sova_ic_pending),

    /** Фаза «говорю». */
    PHASE_SPEAKING(R.drawable.sova_ic_volume_up),

    /** Гарнитура (карточка маршрута). */
    HEADSET(R.drawable.sova_ic_headphones),

    /** Очки (своя иконка: в наборе Material очков нет). */
    GLASSES(R.drawable.sova_ic_eyeglasses),

    /** Беспроводные наушники (иллюстрация). */
    EARBUDS(R.drawable.sova_ic_earbuds),

    /** Машина (иллюстрация). */
    CAR(R.drawable.sova_ic_directions_car),

    /** Часы (иллюстрация). */
    WATCH(R.drawable.sova_ic_watch),

    /** Телефон (согласие: «без аккаунта»). */
    PHONE(R.drawable.sova_ic_smartphone),

    /** Ошибка в карточке «Разговора». */
    ERROR_CIRCLE(R.drawable.sova_ic_error_outline),

    /** Ошибка в карточке «Перевода». */
    ERROR_TRIANGLE(R.drawable.sova_ic_warning),

    /** Низкий баланс (баннер). */
    LOW_BALANCE(R.drawable.sova_ic_hourglass_empty),

    /** Хранение данных. */
    RETENTION(R.drawable.sova_ic_schedule),

    /** Собеседник. */
    OTHER_PERSON(R.drawable.sova_ic_group),

    /** Аналитика. */
    ANALYTICS(R.drawable.sova_ic_bar_chart),

    /** Руководство (онбординг). */
    GUIDE(R.drawable.sova_ic_menu_book),

    /** Оценить приложение. */
    RATE(R.drawable.sova_ic_star_outline),

    /** Политика конфиденциальности. */
    PRIVACY(R.drawable.sova_ic_back_hand),

    /** Пополнить баланс. */
    TOP_UP(R.drawable.sova_ic_shopping_cart),

    /** Удалить данные. */
    DELETE(R.drawable.sova_ic_delete),

    /** Возврат покупки (только отладка). */
    REFUND(R.drawable.sova_ic_undo),

    /** Запись образца звука (только отладка). */
    RECORD(R.drawable.sova_ic_fiber_manual_record),

    /** Поделиться записью (только отладка). */
    SHARE(R.drawable.sova_ic_share),

    /** Снимок на иллюстрации «Посмотри». */
    PHOTO(R.drawable.sova_ic_photo_library),

    /** Вопрос (иллюстрация). */
    QUESTION(R.drawable.sova_ic_question_mark),

    /** Реплика собеседника (иллюстрация). */
    BUBBLE_FILLED(R.drawable.sova_ic_chat_bubble),

    /** Защита данных (иллюстрация). */
    SHIELD(R.drawable.sova_ic_security),

    /** Настройки режима (иллюстрация). */
    SLIDERS(R.drawable.sova_ic_tune),

    /** Стрелка вперёд. */
    ARROW_RIGHT(R.drawable.sova_ic_arrow_forward),

    /** Стрелка назад; кнопка «Назад». */
    ARROW_LEFT(R.drawable.sova_ic_arrow_back),

    /** Поиск в интернете. */
    SEARCH(R.drawable.sova_ic_search),

    /** Цена товара. */
    PRICE(R.drawable.sova_ic_sell),

    /** Отметка «Я дома». */
    HOME(R.drawable.sova_ic_home),

    /** Карта мельче. */
    ZOOM_OUT(R.drawable.sova_ic_remove),

    /** Место рядом. */
    PLACES(R.drawable.sova_ic_place),

    /** Маршрут в навигаторе. */
    DIRECTIONS(R.drawable.sova_ic_directions),

    /** Звонок. */
    CALL(R.drawable.sova_ic_call),

    /** Завершить звонок (красная кнопка трубки). */
    CALL_END(R.drawable.sova_ic_call_end),

    /** Микрофон выключен в звонке. */
    MIC_OFF(R.drawable.sova_ic_mic_off),

    /** Звонок у уха: пункт «Телефон» меню «Звук». */
    EARPIECE(R.drawable.sova_ic_phone_in_talk),

    /** Громкий динамик: пункт «Динамик» меню «Звук». */
    SPEAKER(R.drawable.sova_ic_volume_up),

    /** Звонок на удержании. */
    CALL_ON_HOLD(R.drawable.sova_ic_pause),

    /** Сообщение. */
    MESSAGE(R.drawable.sova_ic_message),

    /** Календарь. */
    CALENDAR(R.drawable.sova_ic_event),

    /** Напоминание. */
    REMINDER(R.drawable.sova_ic_notifications),

    /** Ссылка на источник. */
    LINK(R.drawable.sova_ic_link),

    /** Местоположение. */
    LOCATION(R.drawable.sova_ic_near_me),

    /** Контакты. */
    CONTACTS(R.drawable.sova_ic_account_circle),

    /** Уведомления. */
    NOTIFICATIONS(R.drawable.sova_ic_notifications_active),

    /** Страница «Возможности». */
    CAPABILITIES(R.drawable.sova_ic_toggle_on),

    /** Интернет (раздел возможностей). */
    INTERNET(R.drawable.sova_ic_language),

    /** Память разговоров. */
    MEMORY(R.drawable.sova_ic_psychology),

    /** Имя пользователя в памяти. */
    MEMORY_NAME(R.drawable.sova_ic_badge),

    /** Тема прошлого запроса. */
    MEMORY_TOPIC(R.drawable.sova_ic_chat),

    /** Отправить сообщение. */
    SEND(R.drawable.sova_ic_send),

    /** Прикрепить: фото, камера, документ. */
    ATTACH(R.drawable.sova_ic_attach_file),

    /** Играть голосовое и видео. */
    PLAY(R.drawable.sova_ic_play_arrow),

    /** Ответить на сообщение. */
    REPLY(R.drawable.sova_ic_reply),

    /** Переслать сообщение и метка «Переслано». */
    FORWARD(R.drawable.sova_ic_forward_arrow),

    /** Скопировать текст. */
    COPY(R.drawable.sova_ic_content_copy),

    /** Сообщение принято сервером. */
    MESSAGE_SENT(R.drawable.sova_ic_done),

    /** Сообщение доставлено или прочитано. */
    MESSAGE_DELIVERED(R.drawable.sova_ic_done_all),

    /** Документ во вложении. */
    DOCUMENT(R.drawable.sova_ic_insert_drive_file),

    /** Видео во вложении. */
    VIDEO(R.drawable.sova_ic_videocam),

    /** Закрепить сообщение или чат. */
    PIN(R.drawable.sova_ic_push_pin),

    /** Список: «Все закреплённые» (C-0056). */
    LIST(R.drawable.sova_ic_format_list_bulleted),

    /** Чат «Без звука». */
    NOTIFICATIONS_OFF(R.drawable.sova_ic_notifications_off),

    /** Меню «Ещё». */
    MORE(R.drawable.sova_ic_more_vert),

    /** Скачать вложение. */
    DOWNLOAD(R.drawable.sova_ic_download),

    /** Фото во вложении. */
    IMAGE(R.drawable.sova_ic_image),

    /** Закрепить запись голосового. */
    LOCK(R.drawable.sova_ic_lock),

    /** Реакция на сообщение. */
    REACTION(R.drawable.sova_ic_emoji_emotions),

    /** Кнопка стикеров в композере (C-0072). */
    EMOJI(R.drawable.sova_ic_emoji_emotions),

    /** Раздел «Архив» в «Чатах». */
    ARCHIVE(R.drawable.sova_ic_archive),
}
