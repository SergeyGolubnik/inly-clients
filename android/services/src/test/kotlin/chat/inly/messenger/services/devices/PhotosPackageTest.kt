/*
 * PhotosPackageTest.kt
 * Inly Android · Services · Устройства · тесты
 *
 * Что проверяет: снимок фото из книги C-0043 (protocol/history-package.md § «Снимок фото») — запись и чтение, отбор
 * по пределу, отпечаток не зависит от порядка, не снимок — null.
 */

package chat.inly.messenger.services.devices

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Снимок фото из книги. */
class PhotosPackageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val a = "aaaaaaaa-0000-0000-0000-000000000001"
    private val b = "bbbbbbbb-0000-0000-0000-000000000002"

    /** Фото проходят запись и чтение; пустое и больше предела не уходят. */
    @Test
    fun roundTrip() {
        val file = folder.newFile()
        val photos =
            mapOf(
                a.uppercase() to byteArrayOf(1, 2, 3),
                b to ByteArray(PhotosPackage.PHOTO_LIMIT + 1),
                "c" to ByteArray(0)
            )
        PhotosPackage.write(file, photos)
        val read = file.inputStream().use(PhotosPackage::read)!!
        assertEquals(setOf(a), read.keys)
        assertArrayEquals(byteArrayOf(1, 2, 3), read[a])
    }

    /** Пустой снимок — пустой словарь (не null): десктоп стирает фото книги. */
    @Test
    fun emptySnapshot() {
        val file = folder.newFile()
        PhotosPackage.write(file, emptyMap())
        assertEquals(emptyMap<String, ByteArray>(), file.inputStream().use(PhotosPackage::read))
    }

    /** Пакет истории — не снимок фото. */
    @Test
    fun historyIsNotPhotos() {
        val file = folder.newFile()
        HistoryPackage.write(file, emptyMap(), null)
        assertNull(file.inputStream().use(PhotosPackage::read))
    }

    /** Отпечаток: порядок не важен, байты важны. */
    @Test
    fun digest() {
        val one = PhotosPackage.digest(linkedMapOf(a to byteArrayOf(1), b to byteArrayOf(2)))
        assertEquals(one, PhotosPackage.digest(linkedMapOf(b to byteArrayOf(2), a to byteArrayOf(1))))
        assertNotEquals(one, PhotosPackage.digest(mapOf(a to byteArrayOf(1), b to byteArrayOf(3))))
    }
}
