/*
 * BackendAvatarServiceTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет фото профиля: выбор → JPEG → сервер → файл, отказ сервера не меняет прежнее фото, возврат
 * своего фото после переустановки, скачивание фото контакта один раз на версию, фото заблокированного не показывается.
 * Зачем: фото — новые данные с телефона (Data safety «Фото»); лишние загрузки и показ фото того, кто заблокировал, —
 * ошибки политики и трафика.
 * Связи: проверяет BackendAvatarService с FakeCommunicationBackend, MemoryAvatarFiles и фейковым кодировщиком.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.services.backend.BackendError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты фото профиля. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackendAvatarServiceTest {
    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Сервер в памяти. */
    private val backend = FakeCommunicationBackend()

    /** Файлы фото в памяти. */
    private val files = MemoryAvatarFiles()

    /** Кодировщик: «JPEG» — те же байты с меткой; пустой вход не картинка. */
    private val encoder = AvatarEncoder { source -> if (source.isEmpty()) null else byteArrayOf(0x4A) + source }

    /** Останавливает область теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Фото уходит на сервер JPEG и ложится в файл; поток показывает его. */
    @Test
    fun setMyPhotoUploadsAndStores() = runTest(dispatcher) {
        // Дано: фото ещё нет.
        val service = service()
        advanceUntilIdle()
        assertNull(service.myPhoto.value)

        // Когда: выбрана картинка.
        val saved = service.setMyPhoto(byteArrayOf(1, 2, 3))

        // Тогда: сохранено; на сервере и в файле — JPEG кодировщика; занятость снята.
        assertTrue(saved)
        assertArrayEquals(byteArrayOf(0x4A, 1, 2, 3), backend.myAvatarBytes)
        assertArrayEquals(byteArrayOf(0x4A, 1, 2, 3), files.mine)
        assertArrayEquals(byteArrayOf(0x4A, 1, 2, 3), service.myPhoto.value?.jpeg)
        assertFalse(service.isBusy.value)
    }

    /** Не картинка и отказ сервера оставляют прежнее фото. */
    @Test
    fun failuresKeepPreviousPhoto() = runTest(dispatcher) {
        // Дано: уже есть фото.
        val service = service()
        service.setMyPhoto(byteArrayOf(9))
        // Фото до проверки.
        val before = service.myPhoto.value

        // Когда/тогда: пустой вход — отказ, сервер молчит.
        assertFalse(service.setMyPhoto(byteArrayOf()))
        backend.failure = BackendError.Network
        assertFalse(service.setMyPhoto(byteArrayOf(7)))
        assertFalse(service.removeMyPhoto())

        // Тогда: фото прежнее.
        assertEquals(before, service.myPhoto.value)
        assertNotNull(files.mine)
    }

    /** Удаление стирает фото на сервере и телефоне. */
    @Test
    fun removeClearsEverywhere() = runTest(dispatcher) {
        // Дано: фото есть.
        val service = service()
        service.setMyPhoto(byteArrayOf(9))

        // Когда: удалено.
        assertTrue(service.removeMyPhoto())

        // Тогда: нигде нет.
        assertNull(service.myPhoto.value)
        assertNull(files.mine)
        assertNull(backend.myAvatarBytes)
    }

    /** После переустановки (файла нет, на сервере есть) своё фото возвращается. */
    @Test
    fun refreshRestoresAfterReinstall() = runTest(dispatcher) {
        // Дано: на сервере фото версии 2, на телефоне пусто.
        backend.avatarVersion = 2
        backend.myAvatarBytes = byteArrayOf(5, 5)
        // Сервис под тестом.
        val service = service()
        advanceUntilIdle()

        // Когда: сверка.
        service.refreshMine()

        // Тогда: фото возвращено в файл и поток.
        assertArrayEquals(byteArrayOf(5, 5), service.myPhoto.value?.jpeg)
        assertArrayEquals(byteArrayOf(5, 5), files.mine)
    }

    /** Фото контакта скачивается один раз на версию, новая версия — снова. */
    @Test
    fun contactPhotoIsFetchedOncePerVersion() = runTest(dispatcher) {
        // Дано: у контакта фото версии 1.
        backend.contactAvatars = mapOf("c1" to byteArrayOf(1))
        // Сервис под тестом.
        val service = service()
        // Контакт под тестом.
        val contact = Contact(id = "c1", avatarVersion = 1)

        // Когда: фото запрошено дважды.
        val first = service.contactPhoto(contact)
        val second = service.contactPhoto(contact)

        // Тогда: один запрос к серверу, одно и то же фото.
        assertEquals(1, backend.calls.count { it == "contactAvatar c1" })
        assertEquals(first, second)

        // Когда: версия выросла.
        backend.contactAvatars = mapOf("c1" to byteArrayOf(2))
        // Фото новой версии.
        val updated = service.contactPhoto(contact.copy(avatarVersion = 2))

        // Тогда: скачано новое.
        assertArrayEquals(byteArrayOf(2), updated?.jpeg)
        assertEquals(2, backend.calls.count { it == "contactAvatar c1" })
    }

    /** У заблокированного, удалившего данные и без фото — фото нет, на сервер не ходим. */
    @Test
    fun noPhotoForBlockedDeletedOrMissing() = runTest(dispatcher) {
        // Дано: сервис.
        val service = service()

        // Когда/тогда: фото не показывается и не запрашивается.
        assertNull(service.contactPhoto(Contact(id = "c1", avatarVersion = 1, blocked = true)))
        assertNull(service.contactPhoto(Contact(id = "c2", avatarVersion = 1, deleted = true)))
        assertNull(service.contactPhoto(Contact(id = "c3", avatarVersion = null)))
        assertTrue(backend.calls.isEmpty())
    }

    /** Без своего фото в Inly — фото из телефонной книги; заблокированному — никакого (C-0018, ADR-043). */
    @Test
    fun phonePhotoIsFallback() = runTest(dispatcher) {
        // Дано: фото из книги у c3 и c1.
        val service = service()
        val phone = AvatarPhoto(key = "phone:c3:1", jpeg = byteArrayOf(5))
        service.setPhonePhotos(mapOf("c3" to phone, "c1" to AvatarPhoto(key = "phone:c1:1", jpeg = byteArrayOf(6))))

        // Когда/тогда: без версии — фото из книги, у заблокированного — нет, на сервер не ходим.
        assertEquals(phone, service.contactPhoto(Contact(id = "c3", avatarVersion = null)))
        assertNull(service.contactPhoto(Contact(id = "c1", avatarVersion = null, blocked = true)))
        assertTrue(backend.calls.isEmpty())
    }

    /** «Удалить мои данные» стирает фото на телефоне. */
    @Test
    fun clearLocalWipesFiles() = runTest(dispatcher) {
        // Дано: своё фото есть.
        val service = service()
        service.setMyPhoto(byteArrayOf(9))

        // Когда: локальные данные стёрты.
        service.clearLocal()

        // Тогда: ни файла, ни фото в потоке.
        assertNull(files.mine)
        assertNull(service.myPhoto.value)
    }

    /** Сервис на файлах и сервере в памяти. */
    private fun service(): BackendAvatarService = BackendAvatarService(backend, files, encoder, appScope, dispatcher)
}
