// Двойник Android-интерфейса CallVideoSurface для десктопа (C-0027 Ф4): вместо android.view.View — поток кадров,
// экран звонка рисует последний кадр. Движок звонка только передаёт поверхность, свои методы не зовёт.
package chat.inly.messenger.services.call.video

import java.awt.image.BufferedImage
import kotlinx.coroutines.flow.StateFlow

/** Видео одной стороны звонка. */
public interface CallVideoSurface {
    /** Последний кадр (null — видео нет). */
    public val frame: StateFlow<BufferedImage?>

    /** Отражать по горизонтали (своя фронтальная камера). */
    public val mirror: Boolean
}
