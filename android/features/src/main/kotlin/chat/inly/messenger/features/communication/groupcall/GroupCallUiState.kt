/*
 * GroupCallUiState.kt
 * Inly Android · Features · Групповой звонок · Состояние
 *
 * Что делает: описывает экран группового звонка (C-0071): название группы и число участников, подключение, плитки
 * участников (видео, имя, «говорит», микрофон, «Подключается…»), мои микрофон и камеру, сообщение об отказе.
 * Зачем: экран не вычисляет ничего сам: кто в звонке, чьё видео и кто говорит — уже решено в состоянии; плитки
 * упорядочены раз на состояние, чтобы вёрстка только раскладывала их по сетке.
 * Связи: строит GroupCallViewModel из GroupCalls и каталога групп; рисуют GroupCallScreen и GroupCallGrid.
 * Аналог на iOS — значения GroupCallViewModel (C-0071 Ф6).
 */

package chat.inly.messenger.features.communication.groupcall

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние экрана группового звонка.
 *
 * @property closed звонок кончился: окно пора закрыть.
 * @property groupName название группы; группы нет в каталоге — «Группа».
 * @property memberCount сколько человек в звонке, включая меня.
 * @property connecting вход: сервер и комната, участников ещё нет.
 * @property tiles плитки сетки: я первым, за мной участники (не больше комнаты).
 * @property micOn мой микрофон включён.
 * @property cameraOn моя камера включена.
 * @property speakerOn громкая связь подтверждена системой.
 * @property error отказ: «В звонке уже 6 человек» или «Не удалось подключиться к звонку»; `null` — отказа нет.
 */
@Immutable
public data class GroupCallUiState(
    val closed: Boolean = false,
    val groupName: UiText = UiText.Res(R.string.groupCall_incomingAndroid),
    val memberCount: Int = 0,
    val connecting: Boolean = false,
    val tiles: ImmutableList<Tile> = persistentListOf(),
    val micOn: Boolean = false,
    val cameraOn: Boolean = false,
    val speakerOn: Boolean = false,
    val error: UiText? = null,
) {
    /**
     * Плитка сетки: я или участник.
     *
     * @property identity identity в комнате; `null` — моя плитка (моё видео).
     * @property name имя: «Вы» у моей плитки, метка контакта или «Участник» у чужой.
     * @property initials инициалы для круга, пока камеры нет; пусто — значок человека.
     * @property video камера включена: плитка показывает видео.
     * @property speaking говорит сейчас — рамка акцентного цвета.
     * @property micOn микрофон включён: выключен — значок MIC_OFF.
     * @property secured ключ кадров участника получен; иначе «Подключается…».
     */
    @Immutable
    public data class Tile(
        val identity: String?,
        val name: UiText,
        val initials: String = "",
        val video: Boolean = false,
        val speaking: Boolean = false,
        val micOn: Boolean = true,
        val secured: Boolean = true,
    )
}
