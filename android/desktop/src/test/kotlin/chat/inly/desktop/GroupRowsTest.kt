/*
 * GroupRowsTest.kt
 * Inly Android · Десктоп · Группы в списке чатов
 *
 * Что делает: проверяет чистые функции показа группы на десктопе (C-0051) — строку группы с ключом `g:<id>`,
 * имя отправителя (метка контакта → своё имя → «Участник»), подпись только у первого из подряд идущих сообщений,
 * сводку реакций участников по убыванию числа.
 * Зачем: эти решения не рисуются, поэтому проверяются без окна и без Compose — быстрее кадров и точнее их.
 * Связи: GroupPresentation.kt; данные — GroupEntry, ChatMessage, MessagesState.
 */
package chat.inly.desktop

import chat.inly.desktop.ui.DesktopStrings
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.desktop.ui.withMention
import chat.inly.desktop.ui.mentionsIn
import chat.inly.desktop.ui.mentionQuery
import chat.inly.desktop.ui.mentionCandidates
import chat.inly.desktop.ui.MentionCandidate
import chat.inly.desktop.ui.chatPreview
import chat.inly.desktop.ui.groupActivity
import chat.inly.desktop.ui.groupRow
import chat.inly.desktop.ui.reactionSummary
import chat.inly.desktop.ui.senderNameAt
import chat.inly.desktop.ui.senderTitleOf
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.MessagesState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Строки, имена отправителей и реакции группы на десктопе (C-0051). */
class GroupRowsTest {
    /** Группа «Дача»: я — владелец и участник `u1`, в группе трое. */
    private fun group(id: String = "G-7", title: String = "Дача") = Group(
        id = id,
        title = title,
        photoVersion = null,
        myRole = GroupRole.OWNER,
        myMemberId = "u1",
        joinApproval = false,
        muted = false,
        memberCount = 3,
        createdAt = 1_763_000_000,
    )

    /** Запись группы: `u2` — мой контакт `c2`, `u3` — незнакомый участник. */
    private fun entry(): GroupEntry = GroupEntry(
        group = group(),
        members = listOf(
            GroupMember("u1", GroupRole.OWNER, contactId = null, me = true, avatarVersion = null, devices = emptyList()),
            GroupMember("u2", GroupRole.MEMBER, contactId = "c2", me = false, avatarVersion = null, devices = emptyList()),
            GroupMember("u3", GroupRole.MEMBER, contactId = null, me = false, avatarVersion = null, devices = emptyList()),
        ),
    )

    /** Сообщение группы от участника [member] в [at] секунд; [outgoing] — моё. */
    private fun message(
        id: String,
        member: String,
        at: Long,
        outgoing: Boolean = false,
        written: String? = null,
        reactions: Map<String, String> = emptyMap(),
    ) = ChatMessage(
        id = id,
        clientId = null,
        contactId = "g:g-7",
        outgoing = outgoing,
        text = "текст",
        createdAt = at,
        senderMemberId = member,
        senderName = written,
        memberReactions = reactions,
    )

    /** Строка группы: ключ чата `g:<id>`, название группы, превью, непрочитанные, черновик и время. */
    @Test fun groupRowUsesChatKeyAndGroupTitle() {
        // Лента группы: два чужих сообщения, оба ещё не прочитаны.
        val state = MessagesState(
            chats = mapOf("g:g-7" to listOf(message("m1", "u2", 1_763_000_100), message("m2", "u3", 1_763_000_200))),
        )
        // Строка группы: ключ чата группы, название группы, черновик и непрочитанные.
        val row = groupRow(entry(), state, draft = "черновик")
        assertEquals("g:g-7", row.id)
        assertEquals("Дача", row.title)
        assertEquals("текст", row.preview)
        assertEquals(2, row.unread)
        assertEquals("черновик", row.draft)
        assertTrue("строка группы без признака группы", row.isGroup)
        assertTrue("время строки пустое", row.time.isNotEmpty())
        assertNull("у группы нет фото", row.photo)
    }

    /** Своё сообщение в превью строки группы начинается с «Ты: », как у контактов. */
    @Test fun groupRowPreviewPrefersOwnPrefix() {
        // Своё сообщение: в строке оно начинается с «Ты: », как у контактов.
        val state = MessagesState(chats = mapOf("g:g-7" to listOf(message("m1", "u1", 1_763_000_100, outgoing = true))))
        assertEquals(DesktopStrings.you + "текст", groupRow(entry(), state).preview)
    }

    /** Свежесть чата группы: время последнего сообщения, а если их нет — когда группу создали. */
    @Test fun activityFallsBackToCreation() {
        // Сообщений ещё нет: свежесть берётся по времени создания группы.
        val empty = MessagesState()
        assertEquals(1_763_000_000L, groupActivity(entry(), empty))
        // Есть сообщение: свежесть — его время.
        val live = MessagesState(chats = mapOf("g:g-7" to listOf(message("m1", "u2", 1_763_000_200))))
        assertEquals(1_763_000_200L, groupActivity(entry(), live))
    }

    /** Имя отправителя: метка моего контакта важнее имени из содержимого; без метки — имя из содержимого. */
    @Test fun senderTitlePrefersMyLabel() {
        // Моя метка контакта: её и показывает список.
        val label: (String) -> String? = { id -> if (id == "c2") "Наташа" else null }
        assertEquals("Наташа", senderTitleOf(message("m1", "u2", 10, written = "Ната"), entry(), label))
        // Метки нет: показывается имя, которое отправитель написал сам.
        val unlabelled = senderTitleOf(message("m1", "u2", 10, written = "Ната"), entry()) { null }
        assertEquals("Ната", unlabelled)
    }

    /** Имя отправителя, которого нет в контактах: его собственное имя, иначе «Участник». */
    @Test fun senderTitleFallsBackToWrittenName() {
        assertEquals("Боря", senderTitleOf(message("m1", "u3", 10, written = "Боря"), entry()) { null })
        assertEquals(DesktopStrings.memberUnknown, senderTitleOf(message("m1", "u3", 10), entry()) { null })
    }

    /** Подписи нет в личном чате и у своих сообщений. */
    @Test fun senderTitleIsHiddenForPersonalChatAndOwnMessages() {
        // Личный чат: имени над пузырём нет.
        assertNull(senderTitleOf(message("m1", "u3", 10, written = "Боря"), entry = null) { null })
        // Своё сообщение: имени тоже нет.
        assertNull(senderTitleOf(message("m1", "u1", 10, outgoing = true), entry()) { null })
    }

    /** Подряд идущие сообщения одного участника подписаны один раз, после своего — снова. */
    @Test fun senderNameOnlyAtFirstOfRun() {
        // Лента: двое от Наташи подряд, потом Боря, моё сообщение и снова Наташа.
        val messages = listOf(
            message("m1", "u2", 10),
            message("m2", "u2", 20),
            message("m3", "u3", 30),
            message("m4", "u1", 40, outgoing = true),
            message("m5", "u2", 50),
        )
        // Имя отправителя по участнику: у `u2` — «Наташа», у `u3` — «Боря», у своего — нет.
        val titles = mapOf("u2" to "Наташа", "u3" to "Боря")
        val titleOf = { message: ChatMessage -> titles[message.senderMemberId ?: ""] }
        // Имя над сообщением [index]: та же функция, что у ленты.
        val nameAt = { index: Int -> senderNameAt(messages, index, titleOf) }
        assertEquals("Наташа", nameAt(0))
        assertNull("подряд идущее сообщение подписано второй раз", nameAt(1))
        assertEquals("Боря", nameAt(2))
        assertNull(nameAt(3))
        assertEquals("Наташа", nameAt(4))
    }

    /** Сводка реакций: по эмодзи — сколько участников, по убыванию числа. */
    @Test fun reactionSummaryCountsByEmoji() {
        // Реакции участников: два «👍» и одно «❤️» — по убыванию числа.
        val reactions = mapOf("u1" to "👍", "u2" to "👍", "u3" to "❤️")
        assertEquals("👍 2 ❤️ 1", reactionSummary(reactions))
        assertEquals("❤️ 1", reactionSummary(mapOf("u1" to "❤️")))
        assertNull(reactionSummary(emptyMap()))
    }

    /** Упоминания (C-0052): запрос после «@», участники кроме меня с именами, вставка и разметка «@Имя». */
    @Test
    fun mentionsPickAndMark() {
        assertEquals("Бо", mentionQuery("Привет @Бо"))
        assertEquals("", mentionQuery("@"))
        assertNull(mentionQuery("почта a@b"))
        assertNull(mentionQuery("@Боря уже"))
        val withName = listOf(message("m1", "u3", 1).copy(senderName = "Вера"))
        val all = mentionCandidates(entry(), withName, { id -> if (id == "c2") "Боря" else null }, "")
        assertEquals(listOf(MentionCandidate("u2", "Боря"), MentionCandidate("u3", "Вера")), all)
        assertEquals(listOf(MentionCandidate("u2", "Боря")), mentionCandidates(entry(), withName, { "Боря" }, "бо").take(1))
        val text = withMention("Привет @Бо", all[0]).trim()
        assertEquals("Привет @Боря", text)
        assertEquals(listOf(ChatMention("u2", 7, 5)), mentionsIn(text, all))
    }

    /** Строка таймера исчезающих (C-0068): в превью — её текст без «Ты: »; неизвестный срок — днями. */
    @Test
    fun disappearingLine() {
        val line = message("s1", "u1", 10, outgoing = true).copy(text = null, disappearSet = 0)
        assertEquals(DesktopStrings.disappearLine(0, outgoing = true, name = null), chatPreview(line))
        assertTrue(!chatPreview(line).startsWith(DesktopStrings.you))
        assertEquals("⏱ 3d", DesktopStrings.disappearLabel(3 * 86_400))
        assertTrue(DesktopStrings.disappearLine(86_400, outgoing = false, name = "Аня").contains("Аня"))
    }
}
