/*
 * AlbumLiveTest.kt
 * Inly Android · App · Тесты на устройстве · Альбомы
 *
 * Что делает: на эмуляторе создаёт группу на одноразовом сервере, отправляет фото и проходит альбомы руками: создание,
 * добавление, просмотр, название, изъятие, удаление и простой режим.
 * Зачем: в заглушке групп нет, а сетку, отметки и крупный шрифт видно только на устройстве.
 * Связи: scripts/check-albums-ui.sh (сервер на 127.0.0.1:18835), InlyRobot, F38. Без скрипта тест пропускается.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.di.AppMode
import chat.inly.messenger.app.messages.MessageIntents
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.groups.GroupResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** Альбомы группы на экране, F38. */
@RunWith(AndroidJUnit4::class)
class AlbumLiveTest {
    /** Пульт приложения. */
    private val robot = InlyRobot()

    /** Адрес одноразового сервера от скрипта. */
    private val server = InstrumentationRegistry.getArguments().getString("albumServer")

    /** Сохранить экран при сбое. */
    @get:Rule
    val failure = FailureShot(robot)

    /** Разрешение на уведомления получено заранее. */
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    /** Контейнер приложения. */
    private val container get() = (robot.context.applicationContext as InlyApplication).container

    /** Первый запуск с заглушкой только записывает адрес сервера: боевой сервер в проверке не участвует. */
    @Test
    fun prepare(): Unit = runBlocking {
        assumeTrue(server == SERVER)
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        assertEquals(AppMode.STUBBED_BACKEND, container.mode)
        container.services.settings.setBackendUrl(server)
        assertEquals(server, container.services.settings.backendUrl.first())
    }

    /** Второй запуск — уже с одноразовым сервером. */
    @Test
    fun albums(): Unit = runBlocking {
        assumeTrue(server == SERVER)
        robot.context.startActivity(
            robot.context.packageManager.getLaunchIntentForPackage(robot.context.packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(LaunchOption.SKIP_ONBOARDING.key, true),
        )
        assertNotNull(robot.await(robot.text(R.string.chat_list_title)))
        assertEquals(AppMode.LIVE, container.mode)
        assertEquals(server, container.services.settings.backendUrl.first())
        // Одноразовая группа из одного участника с тремя фото.
        val groups = checkNotNull(container.services.chat.groups)
        val created = groups.create("Family", emptyList())
        val key = GroupChat.key((created as? GroupResult.Done)?.value ?: error("группа: $created"))
        for (color in listOf(Color.RED, Color.GREEN, Color.BLUE)) sendPhoto(key, color)
        robot.context.startActivity(MessageIntents.openChat(robot.context, key))
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.chat_menu_more)))).click() }
        robot.shot("albums-menu")
        robot.tap(robot.text(R.string.chat_albums_title))
        assertNotNull(robot.await(robot.text(R.string.chat_albums_empty)))
        robot.shot("albums-empty")
        create()
        addPhotos()
        renameAndDrop()
        simpleMode(key)
    }

    /** Одноцветное фото обычным путём отправки. */
    private suspend fun sendPhoto(key: String, color: Int) {
        val bytes = ByteArrayOutputStream()
        Bitmap.createBitmap(PHOTO_PX, PHOTO_PX, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            .compress(Bitmap.CompressFormat.JPEG, 90, bytes)
        val messages = container.services.chat.messages
        val file = messages.files.write(bytes.toByteArray(), "jpg")
        val photo = ChatAttachment(
            AttachmentKind.IMAGE,
            "image/jpeg",
            size = bytes.size().toLong(),
            width = PHOTO_PX,
            height = PHOTO_PX,
            localFile = file,
        )
        assertNull(messages.sendAttachment(photo, "", key))
    }

    /** Новый альбом. */
    private fun create() {
        robot.tap(robot.text(R.string.chat_albums_create))
        type("Summer")
        robot.shot("albums-name")
        robot.tap(robot.text(R.string.contact_name_save))
        assertNotNull(robot.await("Summer"))
        robot.shot("albums-created")
    }

    /** Два фото из трёх. */
    private fun addPhotos() {
        if (robot.await(robot.text(R.string.chat_albums_add)) == null) robot.tap("Summer")
        robot.tap(robot.text(R.string.chat_albums_add))
        tile(1)
        tile(2)
        robot.shot("albums-choose")
        robot.tap(robot.text(R.string.chat_albums_add_count, 2))
        assertNotNull(awaitPhoto(2))
        assertTrue(findPhoto(3) == null)
        robot.shot("albums-photos")
    }

    /** Новое название и одно фото меньше. */
    private fun renameAndDrop() {
        robot.tap(robot.text(R.string.chat_albums_rename))
        type("Lake")
        robot.tap(robot.text(R.string.contact_name_save))
        assertNotNull(robot.await("Lake"))
        robot.tap(robot.text(R.string.chat_albums_drop))
        tile(1)
        robot.shot("albums-drop")
        robot.tap(robot.text(R.string.chat_albums_drop_count, 1))
        assertTrue(robot.awaitTrue { findPhoto(2) == null })
        assertNotNull(awaitPhoto(1))
        robot.tap(robot.text(R.string.chat_albums_back))
        assertNotNull(robot.await("Lake"))
        robot.shot("albums-list")
    }

    /** Простой режим: кнопка альбомов видна в чате без меню; удаление спрашивает подтверждение. */
    private fun simpleMode(key: String) {
        robot.device.pressBack()
        container.services.chat.preferences.setSimpleMode(true)
        robot.context.startActivity(MessageIntents.openChat(robot.context, key))
        assertNotNull(robot.await(robot.text(R.string.chat_albums_title)))
        robot.shot("albums-simple")
        robot.tap(robot.text(R.string.chat_albums_title))
        assertNotNull(robot.await("Lake"))
        val remove = By.desc(robot.text(R.string.chat_shopping_remove_label, "Lake"))
        robot.retrying { checkNotNull(robot.await(remove)).click() }
        assertNotNull(robot.await(robot.text(R.string.chat_albums_remove)))
        robot.shot("albums-delete")
        robot.tap(robot.text(R.string.common_action_delete))
        assertTrue(robot.awaitGone("Lake"))
        robot.device.pressBack()
        container.services.chat.preferences.setSimpleMode(false)
    }

    /** Плитка номер [number]. */
    private fun photo(number: Int) = By.desc(robot.text(R.string.chat_albums_photo, number))

    /** Плитка сейчас. Кэш узлов UiAutomator после смены сетки бывает устаревшим, поэтому сбрасываем его. */
    private fun findPhoto(number: Int): UiObject2? {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) automation.clearCache()
        return robot.device.findObject(photo(number))
    }

    /** Дождаться плитки [number]. */
    private fun awaitPhoto(number: Int): UiObject2? {
        robot.awaitTrue { findPhoto(number) != null }
        return findPhoto(number)
    }

    /** Нажать плитку [number]. */
    private fun tile(number: Int) {
        robot.retrying { checkNotNull(awaitPhoto(number)).click() }
        robot.device.waitForIdle()
    }

    /** Ввод в единственное поле. */
    private fun type(text: String) {
        robot.retrying { checkNotNull(robot.await(By.clazz("android.widget.EditText"))).text = text }
        robot.device.waitForIdle()
    }

    /** Параметры проверки. */
    private companion object {
        /** Только локальный адрес через `adb reverse`. */
        const val SERVER = "http://127.0.0.1:18835"

        /** Сторона тестового фото. */
        const val PHOTO_PX = 400
    }
}
