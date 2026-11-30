/*
 * MediaSessionBridge.kt
 * Inly Android · Services · Система
 *
 * Что делает: на время сессии делает приложение адресатом кнопки гарнитуры и показывает его в системной
 * карточке «сейчас играет»; нажатие кнопки заканчивает сессию.
 * Зачем: разговор идёт и с погасшим экраном, а руки заняты; кнопка на проводе или нажатие на AirPods — самый
 * быстрый «Стоп». Пока сессии нет, кнопка остаётся у других приложений.
 * Связи: реализует PlatformMediaSessionBridge; создаёт ServicesGraph; включает и выключает AppCommandRouter вместе
 * с foreground-сервисом. Аналог на iOS — MediaSessionBridge (MPRemoteCommandCenter).
 */

package chat.inly.messenger.services.system

/** Мост к системной медиасессии. */
public interface MediaSessionBridge {
    /**
     * Включает медиасессию: кнопка гарнитуры и «Пауза» на системной карточке зовут [controls]. Повторное
     * включение заменяет адресата.
     *
     * @param title строка карточки «сейчас играет» — что идёт сейчас.
     */
    public fun activate(title: String, controls: SessionControlling)

    /** Выключает медиасессию: кнопка гарнитуры возвращается другим приложениям. */
    public fun deactivate()
}
