/*
 * InlyPreviews.kt
 * Inly Android · Кит «Sova» · Превью
 *
 * Что делает: мульти-превью кита — одна аннотация показывает компонент в светлой и тёмной теме, по-русски и
 * по-английски и с крупным шрифтом.
 * Зачем: у каждой `@Composable` есть превью (правило R5), и все они проверяют одно и то же: темы, длину русских
 * строк, рост шрифта.
 * Связи: ставится на функции превью в :designsystem и :features вместе с InlyPreviewSurface.
 */

package chat.inly.messenger.designsystem.preview

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** Превью компонента: светлая и тёмная тема, русский и английский, крупный шрифт. */
@Preview(name = "light · ru", locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "dark · ru", locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "light · en", locale = "en", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "dark · en", locale = "en", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "dark · ru · large font", locale = "ru", fontScale = 1.5f, uiMode = Configuration.UI_MODE_NIGHT_YES)
public annotation class InlyPreviews
