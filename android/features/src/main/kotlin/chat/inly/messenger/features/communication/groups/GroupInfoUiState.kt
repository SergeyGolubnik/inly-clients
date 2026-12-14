/*
 * GroupInfoUiState.kt
 * Inly Android · Общение · Группы · Состояние «Инфо о группе»
 *
 * Что делает: описывает «Инфо о группе»: название, участников с их ролями и допустимыми действиями, заявки, жалобы,
 * ссылку, таймер исчезающих сообщений (C-0068), открытые вопросы и отказ.
 * Зачем: действия по ролям (таблица «Права» `protocol/groups.md`) решает ViewModel, а экран только показывает то, что
 * разрешено; имена участников живут на телефоне (ADR-0034).
 * Связи: строит GroupInfoViewModel; показывает GroupInfoScreen.
 */

package chat.inly.messenger.features.communication.groups

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.channels.subscriberCountText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние «Инфо о группе».
 *
 * @property isFound группа есть у меня: нет — экран закрывается.
 * @property title название группы.
 * @property memberCount участников группы.
 * @property isChannel это канал (C-0073): заголовки, счётчик и действия — канальные.
 * @property subscriberCount подписчиков канала.
 * @property isMuted мои пуши по группе выключены.
 * @property isOwner я владелец группы.
 * @property canManage я владелец или админ: состав и содержимое мне доступны.
 * @property joinApproval вступление по ссылке — с одобрением админа.
 * @property disappearS таймер исчезающих сообщений группы, секунды; `0` — выключен (C-0068).
 * @property disappearSheet открыт лист выбора срока исчезающих сообщений.
 * @property members участники группы.
 * @property requests заявки на вступление; пусто — заявок нет или я не админ.
 * @property reports открытые жалобы; пусто — жалоб нет или я не админ.
 * @property inviteUrl активная ссылка группы (есть что отзывать); `null` — нет.
 * @property shareUrl ссылка, только что созданная здесь, — её отдаём системному «Поделиться».
 * @property choices мои контакты, которых в группе ещё нет.
 * @property renaming открыто окно названия.
 * @property addingMembers открыто окно выбора контактов.
 * @property confirm открытый вопрос об опасном действии; `null` — вопроса нет.
 * @property isBusy идёт операция.
 * @property error текст отказа последней операции; `null` — ошибки нет.
 * @property isFinished я вышел, меня удалили или группу стёрли: экран закрывается.
 */
@Immutable
public data class GroupInfoUiState(
    val isFound: Boolean = true,
    val title: String = "",
    val memberCount: Int = 0,
    val isChannel: Boolean = false,
    val subscriberCount: Int = 0,
    val isMuted: Boolean = false,
    val isOwner: Boolean = false,
    val canManage: Boolean = false,
    val joinApproval: Boolean = false,
    val disappearS: Int = 0,
    val disappearSheet: Boolean = false,
    val members: ImmutableList<Member> = persistentListOf(),
    val requests: ImmutableList<Request> = persistentListOf(),
    val reports: ImmutableList<Report> = persistentListOf(),
    val inviteUrl: String? = null,
    val shareUrl: String? = null,
    val choices: ImmutableList<Choice> = persistentListOf(),
    val renaming: Boolean = false,
    val addingMembers: Boolean = false,
    val confirm: Confirm? = null,
    val isBusy: Boolean = false,
    val error: UiText? = null,
    val isFinished: Boolean = false,
) {
    /** Число участников или подписчиков формой множественного числа. */
    public val countText: UiText
        get() = if (isChannel) subscriberCountText(subscriberCount) else memberCountText(memberCount)

    /**
     * Участник группы.
     *
     * @property memberId `member_id` участника.
     * @property title имя: метка контакта, «Вы» или «Участник».
     * @property subtitle подпись роли («Владелец», «Админ»); `null` — у участника подписи нет.
     * @property initials инициалы для аватара без фото.
     * @property isMe это я.
     * @property canRemove я могу удалить участника.
     * @property canMakeAdmin я могу назначить участника админом.
     * @property canDismissAdmin я могу снять с участника админа.
     * @property canTakeOwnership я могу передать участнику владение.
     */
    @Immutable
    public data class Member(
        val memberId: String,
        val title: UiText,
        val subtitle: UiText?,
        val initials: String,
        val isMe: Boolean,
        val canRemove: Boolean,
        val canMakeAdmin: Boolean,
        val canDismissAdmin: Boolean,
        val canTakeOwnership: Boolean,
    ) {
        /** Надо мной можно что-то сделать: строка открывает меню действий. */
        public val hasActions: Boolean
            get() = canRemove || canMakeAdmin || canDismissAdmin || canTakeOwnership
    }

    /**
     * Заявка на вступление.
     *
     * @property id идентификатор заявки.
     * @property title имя: метка контакта или «Новый участник».
     * @property initials инициалы для аватара без фото.
     */
    @Immutable
    public data class Request(val id: String, val title: UiText, val initials: String)

    /**
     * Жалоба участника.
     *
     * @property id идентификатор жалобы.
     * @property text копия текста или «Не удалось расшифровать».
     * @property reason причина: спам, оскорбления, другое.
     */
    @Immutable
    public data class Report(val id: String, val text: UiText, val reason: UiText)

    /**
     * Контакт, которого можно добавить в группу.
     *
     * @property id идентификатор контакта.
     * @property title имя: метка телефона или «Контакт Inly».
     * @property initials инициалы для аватара без фото.
     * @property selected контакт отмечен.
     */
    @Immutable
    public data class Choice(val id: String, val title: UiText, val initials: String, val selected: Boolean)

    /** Вопрос об опасном действии. */
    public enum class Confirm {
        /** Выйти из группы. */
        LEAVE,

        /** Удалить группу. */
        DELETE,

        /** Передать владение участнику. */
        TRANSFER,

        /** Удалить участника. */
        REMOVE,
    }
}
