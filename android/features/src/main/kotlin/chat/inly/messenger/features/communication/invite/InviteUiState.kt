/*
 * InviteUiState.kt
 * Inly Android · Общение · Приглашение · Состояние
 *
 * Что делает: описывает экран «Добавить контакт»: вкладку, вопрос об имени, QR/ссылку/код приглашения, ручной ввод
 * кода, доступ к камере, вопрос «Как записать?» и подсказку про уведомления.
 * Зачем: экран выбирает по состоянию, что показать, и не хранит логику (MVVM).
 * Связи: строит InviteViewModel; показывает InviteScreen и его вид (папка views).
 */

package chat.inly.messenger.features.communication.invite

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.CameraAccess
import chat.inly.messenger.features.communication.model.InviteTab
import chat.inly.messenger.features.communication.model.NamePrompt
import chat.inly.messenger.models.communication.AvatarPhoto

/**
 * Состояние экрана «Добавить контакт».
 *
 * @property tab выбранная вкладка.
 * @property isLoaded локальные данные прочитаны: до этого вопрос об имени не показывается.
 * @property asksName спросить имя перед первым кодом: человек ещё не представился.
 * @property name имя, как оно введено.
 * @property inviteUrl ссылка приглашения (то же в QR); `null` — код ещё создаётся.
 * @property displayCode код для глаз «XXXX-XXXX».
 * @property isCreating код создаётся.
 * @property shareText текст для «Поделиться ссылкой»; `null` — кода пока нет.
 * @property initials инициалы пригласившего для аватара без фото.
 * @property photo своё фото профиля.
 * @property error текст последней ошибки; `null` — ошибки нет.
 * @property manualCode код, введённый руками.
 * @property canAddByCode введённый код похож на код приглашения и погашение не идёт.
 * @property isRedeeming код гасится.
 * @property cameraAccess доступ к камере.
 * @property namePrompt вопрос «Как записать?» после добавления контакта; `null` — не задан.
 * @property notificationsOff уведомления выключены: звонок и сообщения до человека не дойдут (ERR-0204 iOS).
 */
@Immutable
public data class InviteUiState(
    val tab: InviteTab = InviteTab.MY_QR,
    val isLoaded: Boolean = false,
    val asksName: Boolean = false,
    val name: String = "",
    val inviteUrl: String? = null,
    val displayCode: String? = null,
    val isCreating: Boolean = false,
    val shareText: UiText? = null,
    val initials: String = "",
    val photo: AvatarPhoto? = null,
    val error: UiText? = null,
    val manualCode: String = "",
    val canAddByCode: Boolean = false,
    val isRedeeming: Boolean = false,
    val cameraAccess: CameraAccess = CameraAccess.UNKNOWN,
    val namePrompt: NamePrompt? = null,
    val notificationsOff: Boolean = false,
)
