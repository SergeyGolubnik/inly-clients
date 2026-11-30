/*
 * InlyResultRowButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: описывает кнопку справа в строке результата: иконка, подпись для TalkBack, действие.
 * Зачем: строка результата получает кнопку одним значением, а не тремя параметрами.
 * Связи: использует InlyResultRow.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.compose.runtime.Immutable
import chat.inly.messenger.designsystem.tokens.InlyIcon

/**
 * Кнопка строки результата.
 *
 * @property icon иконка кнопки.
 * @property label подпись TalkBack, уже локализована («Маршрут», «Открыть»).
 * @property onClick действие по нажатию.
 */
@Immutable
public class InlyResultRowButton(
    public val icon: InlyIcon,
    public val label: String,
    public val onClick: () -> Unit,
)
