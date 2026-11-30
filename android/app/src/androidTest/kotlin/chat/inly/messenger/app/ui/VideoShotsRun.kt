/*
 * VideoShotsRun.kt
 * Inly Android · App · Тесты на устройстве · Снимки видеозвонка
 *
 * Что делает: на эмуляторе со stub доводит приложение до экранов видеозвонка (лист набора с кнопкой «Видеозвонок»,
 * видеозвонок с видео собеседника и своей камерой, звонок на «телефоне без видео») и сохраняет снимок в
 * `/sdcard/Download/sova-ui/<имя>.png`.
 * Зачем: блок G паритета — снять экраны в светлой и тёмной теме (тему задаёт `adb shell cmd uimode night yes|no` перед
 * запуском) без ручных касаний; пульт тот же, что в UI-тестах.
 * Связи: InlyRobot; имя класса не оканчивается на `UiTest`, поэтому `scripts/ui-tests.sh` его не гоняет; запуск —
 * `am instrument -e class …VideoShotsRun#<метод> -e shotName <имя>`.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Снимки экранов видеозвонка; каждый метод — один кадр в отдельном запуске процесса. */
@RunWith(AndroidJUnit4::class)
class VideoShotsRun {
    /** Пульт приложения. */
    private val robot = InlyRobot()

    /** Снимок при падении — для разбора. */
    @get:Rule
    val failureShot = FailureShot(robot)

    /** Микрофон и камера разрешены заранее. */
    @get:Rule
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)

    /** Лист набора контакту: «Позвонить» и «Видеозвонок». */
    @Test
    fun setup() {
        openChat(INVITE_LINK)
        openDialSheet()
        assertNotNull("Нет кнопки «Видеозвонок»", robot.await(robot.text(R.string.call_setup_videoCall)))
        capture()
    }

    /** Видеозвонок: видео собеседника на весь экран, своя камера в углу, панель. */
    @Test
    fun active() {
        openChat(INVITE_LINK)
        openDialSheet()
        robot.tap(robot.text(R.string.call_setup_videoCall))
        assertNotNull("Нет «Сменить камеру»", robot.await(By.desc(robot.text(R.string.call_video_flipCamera)), WAIT_MS))
        Thread.sleep(FRAMES_PAUSE_MS)
        capture()
    }

    /** Лист набора на «телефоне без видео»: вместо кнопки — «Видео недоступно». */
    @Test
    fun noVideo() {
        openChat(NO_VIDEO_LINK)
        openDialSheet()
        assertNotNull("Нет пояснения", robot.await(robot.text(R.string.call_video_unavailableAndroid)))
        capture()
    }

    /** Запуск, контакт Anna по ссылке [link], вход в чат с ней. */
    private fun openChat(link: String) {
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        robot.ensureContact(
            CONTACT,
            robot.text(R.string.chat_list_title),
            robot.text(R.string.incoming_contact_add),
            robot.text(R.string.contact_name_save),
            link = link,
        )
        robot.retrying { checkNotNull(robot.awaitRow(CONTACT)).click() }
    }

    /** «Позвонить» в шапке чата. */
    private fun openDialSheet() {
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.communication_chat_callLabel)))).click() }
        assertNotNull("Нет листа набора", robot.await(robot.text(R.string.call_setup_call)))
    }

    /** Сохраняет снимок под именем из аргумента `shotName`. */
    private fun capture() {
        // Имя снимка из аргументов запуска.
        val name = InstrumentationRegistry.getArguments().getString("shotName") ?: "video"
        robot.shot(name)
    }

    /** Константы снимков. */
    private companion object {
        /** Имя контакта stub. */
        const val CONTACT = "Anna"

        /** Ссылка-приглашение обычного контакта. */
        const val INVITE_LINK = "inly://c/ABCD2345"

        /** Ссылка-приглашение «телефона без видео». */
        const val NO_VIDEO_LINK = "inly://c/12121212"

        /** Ожидание видео, мс. */
        const val WAIT_MS = 20_000L

        /** Пауза, чтобы кадры заглушек успели побежать, мс. */
        const val FRAMES_PAUSE_MS = 2_500L
    }
}
