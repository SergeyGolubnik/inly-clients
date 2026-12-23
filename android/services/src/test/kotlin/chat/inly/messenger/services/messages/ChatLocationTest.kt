/*
 * ChatLocationTest.kt
 * Inly Android · Services · Тесты
 *
 * Что делает: проверяет разбор и слияние отметок и геопозиции: порядок точек, конец, срок, удаление, пакет истории.
 * Зачем: у получателя не остаётся истории перемещений, а завершённая трансляция не оживает (C-0118, C-0121).
 * Связи: PlaceDto, MessageMerge, MessagesStore.finishOverdue, HistoryTransfer.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ArrivalMark
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.services.e2e.ArrivalDto
import chat.inly.messenger.services.e2e.LocationDto
import chat.inly.messenger.services.messages.history.MessageRow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Отметки и точки в истории. */
class ChatLocationTest {
    /** Файлы истории. */
    @get:Rule
    val folder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val rig by lazy { MessagesRig(folder.root, dispatcher) }

    /** Тест с остановкой фоновых задач до выхода: таймеры сервиса бесконечны, runTest ждал бы их вечно. */
    private fun check(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            rig.close()
        }
    }

    /** Новая точка заменяет прежнюю, опоздавшая — нет, после конца координат нет. */
    @Test
    fun liveKeepsOnlyLatestPoint() = check {
        apply(live(1.0, at = 100))
        assertEquals(CREATED + 900, place()?.until)
        apply(live(2.0, at = 130), edited = 1)
        assertEquals(2.0, place()?.latitude)
        apply(live(1.5, at = 110), edited = 2)
        assertEquals(2.0, place()?.latitude)
        // Диск и перезапуск сохраняют последнюю точку и срок.
        val row = rig.store.messages("c").single()
        assertEquals(row, MessageRow.of(StoredMessage.of(row)).toStored().toModel())
        apply(ChatLocation(null, null, null, 140, 900, ended = true), edited = 3)
        assertEquals(true to false, place()?.ended to place()?.hasPoint)
        apply(live(3.0, at = 200), edited = 4)
        assertFalse(checkNotNull(place()).hasPoint)
    }

    /** Срок вышел без сети: координаты стираются на устройстве. */
    @Test
    fun deadlineErasesPoint() = check {
        apply(live(1.0, at = 100))
        assertEquals(CREATED + 900, rig.store.nextExpiry())
        rig.store.finishOverdue(CREATED + 899)
        assertTrue(checkNotNull(place()).hasPoint)
        rig.store.finishOverdue(CREATED + 900)
        assertFalse(checkNotNull(place()).hasPoint)
        assertNull(rig.store.nextExpiry())
    }

    /** Квитанция карточку не трогает, удаление у всех стирает, правка обычным текстом возвращает текст. */
    @Test
    fun cardsFollowTheMessage() = check {
        val mark = ArrivalMark(ArrivalKind.HOME, "Home", "2026-12-22T18:05:00+03:00")
        rig.store.apply(listOf(item().copy(text = "Home · 18:05", arrivalMark = mark)), next = 1)
        rig.store.apply(listOf(item().copy(text = null, readAt = 5)), next = 2)
        assertEquals(mark, rig.store.messages("c").single().displayArrival)
        rig.store.apply(listOf(item().copy(text = "plain", editedAt = 9)), next = 3)
        assertNull(rig.store.messages("c").single().arrivalMark)
        apply(live(1.0, at = 100))
        rig.store.apply(listOf(item().copy(deleted = true)), next = 4)
        assertNull(place())
    }

    /** Неверное содержимое карточки не даёт, конверт и пакет не несут лишнего. */
    @Test
    fun wireFormat() {
        fun parse(json: String) = Json.decodeFromString<LocationDto>(json).model()
        assertNotNull(parse("""{"lat":55.75,"lon":37.61,"acc":12,"at":1}"""))
        assertNull(parse("""{"lat":95.0,"lon":37.61,"at":1}"""))
        assertNull(parse("""{"at":1}"""))
        assertNull(parse("""{"at":1,"live":{"d":900}}"""))
        assertNull(parse("""{"lat":1.0,"lon":1.0,"at":1,"live":{"d":90000}}"""))
        assertEquals(true, parse("""{"at":1,"live":{"d":900,"end":true}}""")?.ended)
        assertNull(Json.decodeFromString<ArrivalDto>("""{"k":"home","p":"Home","t":"yesterday"}""").model())
        val later = """{"k":"later","p":"Hi","t":"2026-12-22T18:05:00+03:00"}"""
        assertEquals(ArrivalKind.ARRIVED, Json.decodeFromString<ArrivalDto>(later).model()?.kind)
        val sent = Json.encodeToString(LocationDto.sent(live(55.123456789, at = 1).copy(until = 77)))
        assertTrue(sent, "55.12346" in sent && "until" !in sent)
        // Пакет для нового устройства не переносит живую точку.
        assertFalse(checkNotNull(LocationDto.packed(live(1.0, at = 1)).model()).hasPoint)
    }

    private fun place(): ChatLocation? = rig.store.messages("c").single().location

    private fun apply(location: ChatLocation, edited: Long? = null) =
        rig.store.apply(listOf(item().copy(text = "Live", location = location, editedAt = edited)), next = 1)

    private fun live(latitude: Double, at: Long) = ChatLocation(latitude, 1.0, 10, at, 900)

    private fun item() = incomingItem("m", seq = 1, createdAt = CREATED).copy(contactId = "c")

    private companion object {
        const val CREATED = 1_000L
    }
}
