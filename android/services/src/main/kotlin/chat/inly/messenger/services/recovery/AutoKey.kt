/*
 * AutoKey.kt
 * Inly Android · Services · Автоматический возврат
 *
 * Что делает: ключ автоматического возврата одной учётной записи — секрет, имя для показа и дата.
 * Зачем: на новом телефоне человек узнаёт свой аккаунт по имени и ничего не вводит (C-0125, ADR-114).
 * Связи: хранит AutoKeyVault, создаёт и применяет AutoRestore.
 */

package chat.inly.messenger.services.recovery

/**
 * Ключ автоматического возврата.
 *
 * @property entropy секрет, 16 байт; ключи выводятся так же, как из резервной фразы.
 * @property name имя владельца на момент сохранения; пусто — не задано.
 * @property savedAt когда сохранён, unix-секунды.
 */
public class AutoKey(internal val entropy: ByteArray, public val name: String, public val savedAt: Long) {
    /** По нему сервер находит учётную запись; он же — имя записи в хранилище. */
    public val id: String = RecoveryPhrase.keys(entropy).recoveryId
}
