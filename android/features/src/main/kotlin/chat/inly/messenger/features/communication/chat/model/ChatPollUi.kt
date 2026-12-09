/*
 * ChatPollUi.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: карточка опроса в ленте (C-0070): вопрос, варианты с числом голосов и долей, режимы, признак закрытия,
 * сколько участников проголосовало и что можно сделать — голосовать, закрыть, смотреть итог.
 * Зачем: правила показа итога (после своего голоса, после закрытия, автору — всегда) считает ядро (ADR-077), карточка
 * только рисует готовые числа, поэтому их можно проверить тестом.
 * Связи: поле ChatMessageRow.poll; строит ChatRowBuilder из ChatPoll (:models); рисует ChatPollCard.
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Опрос в пузыре.
 *
 * @property question вопрос опроса.
 * @property options варианты с числом голосов и долей.
 * @property multi можно выбрать несколько вариантов.
 * @property anon анонимный: имён проголосовавших нет.
 * @property closed автор закрыл опрос.
 * @property votersCount сколько участников проголосовало.
 * @property showResults показывать итог: после своего голоса, после закрытия и автору — всегда.
 * @property canVote можно голосовать: опрос не закрыт, не удалён и не отложен.
 * @property canClose можно закрыть: свой и открытый.
 */
@Immutable
public data class ChatPollUi(
    val question: String,
    val options: ImmutableList<Option> = persistentListOf(),
    val multi: Boolean = false,
    val anon: Boolean = false,
    val closed: Boolean = false,
    val votersCount: Int = 0,
    val showResults: Boolean = false,
    val canVote: Boolean = false,
    val canClose: Boolean = false,
) {
    /**
     * Вариант опроса.
     *
     * @property text текст варианта.
     * @property count сколько голосов за вариант.
     * @property percent доля от проголосовавших, целых процентов.
     * @property mine мой выбор.
     */
    @Immutable
    public data class Option(
        val text: String,
        val count: Int = 0,
        val percent: Int = 0,
        val mine: Boolean = false,
    )
}
