/*
 * AvatarInitials.kt
 * Inly Android · Models · Общение
 *
 * Что делает: делает инициалы для аватара без фото: первые буквы первых двух слов имени, прописными.
 * Зачем: контакт без фото и свой профиль без фото показывают кружок с инициалами, как на iOS (`InlyAvatar.initials`);
 * пустое имя — пустые инициалы (аватар покажет значок человека).
 * Связи: пользуются ViewModel «Чатов», карточки контакта и профиля.
 */

package chat.inly.messenger.models.communication

/** Инициалы для аватара. */
public object AvatarInitials {
    /** Сколько букв в инициалах. */
    private const val MAX_LETTERS = 2

    /** Инициалы имени [name]: до двух первых букв слов, прописными; без букв — пустая строка. */
    public fun of(name: String): String =
        name.split(' ', '\t', '\n')
            .mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
            .take(MAX_LETTERS)
            .joinToString(separator = "")
            .uppercase()
}
