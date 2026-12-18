package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import chat.inly.desktop.ui.CallPane
import chat.inly.desktop.ui.ChannelData
import chat.inly.desktop.ui.ChannelNotice
import chat.inly.desktop.ui.ChannelPane
import chat.inly.desktop.ui.ChatListPane
import chat.inly.desktop.ui.ChatListRow
import chat.inly.desktop.ui.MessageSearch
import chat.inly.desktop.ui.ChatPane
import chat.inly.desktop.ui.DesktopStrings
import chat.inly.desktop.ui.SettingsContent
import chat.inly.desktop.ui.canDeleteChannelPost
import chat.inly.desktop.ui.canPinChannelPost
import chat.inly.desktop.ui.channelAuthorName
import chat.inly.desktop.ui.channelMimeOf
import chat.inly.desktop.ui.channelNoticeFor
import chat.inly.desktop.ui.channelReadTarget
import chat.inly.desktop.ui.channelReactions
import chat.inly.desktop.ui.channelRootPosts
import chat.inly.desktop.ui.channelViewOf
import chat.inly.desktop.ui.toggledReaction
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.groupcall.GroupCallInfo
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.groups.GroupFailure
import chat.inly.messenger.services.channels.ChannelAttachment
import chat.inly.messenger.services.channels.ChannelPost
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image as SkiaImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.AttachmentTransfer
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.call.video.CallVideoState
import chat.inly.messenger.services.call.video.CallVideoSurface
import chat.inly.messenger.services.call.video.CallVideoSurfaces
import chat.inly.messenger.services.settings.AppAppearance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** Ширина кадра видео в кадре звонка, px. */
private const val FRAME_WIDTH = 640

/** Высота кадра видео в кадре звонка, px. */
private const val FRAME_HEIGHT = 480

/** Доля кадра до круга: он начинается с трети ширины и высоты. */
private const val SHAPE_INSET = 1

/** Доля кадра на круг: он занимает две трети ширины и высоты. */
private const val SHAPE_SHARE = 2

/** Где начинается земля в кадре: две трети сверху — небо. */
private const val HORIZON_SHARE = 2

/** Целая доля кадра — делитель для долей выше. */
private const val FULL_SHARE = 3

/** Заливка кадра собеседника (тёмно-синий) и фигуры в нём (жёлтый). */
private const val PEER_FILL = 0x1F3A66
private const val PEER_SHAPE = 0xF2C14E

/** Заливка своего превью (зелёный) и фигуры в нём (светло-серый). */
private const val MY_FILL = 0x2E6B4F
private const val MY_SHAPE = 0xD8DEE6

/** Сторона фото контакта в маленьком JPEG кадра, px. */
private const val AVATAR_SIDE = 48

/** Заливка фото контакта (синяя) и круга в нём (жёлтый) — по ним видно, что в аватарке фото, а не буквы. */
private const val AVATAR_FILL = 0x3366CC
private const val AVATAR_SHAPE = 0xFFCC33

/** Ключ фото в кадре: по нему картинка декодируется один раз и не перечитывается на каждую перерисовку. */
private const val AVATAR_KEY = "c2-photo"

/**
 * Кадры панелей «Чатов», чата с вложениями, содержимого настроек и экранов звонка без окна: тёмная и светлая тема
 * (C-0027 Ф2–Ф4, H-0050, H-0051, H-0053 и H-0058). Панели без состояния, поэтому данные здесь свои, сеть не нужна;
 * файл фото для превью пишется во временную папку, фото контакта рисуется в памяти маленьким JPEG.
 */
class DesktopScreensSnapshotTest {
    /** «Сейчас» кадров звонка на монотонной шкале движка, мс. */
    private val now = 1_065_000L

    /** Когда ответили в кадрах звонка: таймер идущего разговора показывает 01:05. */
    private val answeredAt = now - 65_000L

    /** Папка с файлами вложений кадра: подменяет папку данных десктопа, чтобы не трогать настоящую. */
    private val attachments: File = Files.createTempDirectory("inly-desktop-attachments").toFile()

    /** Контакты левой панели: первый выбран и с буквами, у второго фото и непрочитанное. */
    private val rows = listOf(
        ChatListRow(id = "c1", title = "Аня", preview = "Вы: Увидимся завтра"),
        ChatListRow(id = "c2", title = "Костя", preview = "Привет! Как дела?", unread = 2, photo = contactPhoto()),
    )

    /** Лента выбранного чата: два чужих сообщения и два своих, старыми первыми. */
    private val messages = listOf(
        message(id = "m1", outgoing = false, text = "Привет! Как дела?", at = 1_763_000_000),
        message(id = "m2", outgoing = true, text = "Привет, всё хорошо. Ты как?", at = 1_763_000_060),
        message(id = "m3", outgoing = false, text = "Тоже нормально. Давай созвонимся вечером", at = 1_763_000_120),
        message(id = "m4", outgoing = true, text = "Увидимся завтра", at = 1_763_000_180),
    )

    /** Лента с вложениями: документ с компьютера, фото с сервера без файла и своё фото с передачей. */
    private val attachmentMessages = listOf(
        attached(
            id = "a1",
            outgoing = false,
            attachment = ChatAttachment(
                kind = AttachmentKind.FILE,
                mime = "application/pdf",
                size = 128_400,
                name = "договор.pdf",
                localFile = "doc-1.pdf",
            ),
        ),
        attached(
            id = "a2",
            outgoing = false,
            attachment = ChatAttachment(
                kind = AttachmentKind.IMAGE,
                mime = "image/jpeg",
                size = 2_400_000,
                width = 1600,
                height = 1200,
                available = true,
            ),
        ),
        attached(
            id = "a3",
            outgoing = true,
            attachment = ChatAttachment(
                kind = AttachmentKind.IMAGE,
                mime = "image/png",
                size = 240_000,
                width = 480,
                height = 320,
                localFile = photoFile().name,
                transfer = AttachmentTransfer.UPLOADING,
                progress = 0.42f,
            ),
        ),
    )

    /** Лента группы (C-0051): двое подряд от Наташи, Боря и своё — у первого сводка реакций участников. */
    private val groupMessages = listOf(
        groupMessage(
            id = "g1",
            memberId = "u2",
            text = "Привет! Кто едет в субботу?",
            at = 1_763_000_000,
            reactions = mapOf("u2" to "👍", "u3" to "👍", "u1" to "❤️"),
        ),
        groupMessage(id = "g2", memberId = "u2", text = "Я могу взять мангал", at = 1_763_000_060),
        groupMessage(id = "g3", memberId = "u3", text = "Я приеду к обеду", at = 1_763_000_120),
        message(id = "g4", outgoing = true, text = "Отлично, договорились", at = 1_763_000_180),
    )

    /** Имена участников группы для кадра: `u2` — Наташа, `u3` — Боря. */
    private val groupNames = mapOf("u2" to "Наташа", "u3" to "Боря")

    /** Посты канала для кадра (C-0073 Ф7): текст, фото, файл, закреп, правка, реакции, комментарии, locked, deleted. */
    private val channelPosts = listOf(
        channelPost(
            id = "p1",
            num = 1,
            authorName = "Аня",
            text = "Первый пост канала",
            at = 1_763_000_000,
            reactions = mapOf("👍" to 2, "❤️" to 1),
            myReaction = "👍",
            commentCount = 3,
        ),
        channelPost(
            id = "p2",
            num = 2,
            authorName = "",
            text = "Пост с фото",
            at = 1_763_000_060,
            editedAt = 1_763_000_120,
            pinned = true,
            mine = true,
            attachment = ChannelAttachment("photo-1", "image/jpeg", "photo.jpg", 1024),
        ),
        channelPost(
            id = "p3",
            num = 3,
            authorName = "Аня",
            text = null,
            at = 1_763_000_180,
            attachment = ChannelAttachment("file-1", "application/pdf", "договор.pdf", 128_400),
        ),
        channelPost(id = "p4", num = 4, authorName = "Аня", text = "Ждём ключ", at = 1_763_000_240, locked = true),
        channelPost(id = "p5", num = 5, authorName = "Аня", text = null, at = 1_763_000_300, deleted = true),
    )

    @Test fun rendersBothThemes() {
        // Папка кадров модуля десктопа.
        val out = File("build/snapshots").apply { mkdirs() }
        for (dark in listOf(true, false)) {
            val theme = if (dark) "dark" else "light"
            render(File(out, "chats-$theme.png"), 300, 680, dark) {
                ChatListPane(
                    rows = rows,
                    selectedId = "c1",
                    onSelect = {},
                    onInvite = {},
                    onCode = {},
                    onSettings = {},
                )
            }
            render(File(out, "chat-$theme.png"), 660, 680, dark) {
                ChatPane(title = "Аня", messages = messages, onSend = {}, photo = contactPhoto())
            }
            render(File(out, "chat-attachments-$theme.png"), 660, 680, dark) {
                ChatPane(
                    title = "Аня",
                    messages = attachmentMessages,
                    onSend = {},
                    onAttach = {},
                    onOpenAttachment = {},
                    onDownload = {},
                    attachmentPath = { local -> File(attachments, local) },
                )
            }
            render(File(out, "settings-$theme.png"), 520, 700, dark) {
                SettingsContent(
                    displayName = "Сергей",
                    onDisplayNameChange = {},
                    hasPhoto = true,
                    onPickPhoto = {},
                    onRemovePhoto = {},
                    appearance = if (dark) AppAppearance.DARK else AppAppearance.LIGHT,
                    onAppearanceChange = {},
                    serverUrl = "https://inly.chat",
                    onErase = {},
                    appVersion = "1.0.0",
                    updateVersion = "1.1.0",
                    onClose = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    /**
     * Аватарки контактов (H-0058): в списке — буквы, фото и битое фото (декод не удался → снова буквы), в шапке
     * чата — фото и, в светлой теме, буквы. Тёмная тема: на ней подложка кита и фото различимы.
     */
    @Test fun rendersAvatars() {
        // Папка кадров модуля десктопа.
        val out = File("build/snapshots").apply { mkdirs() }
        render(File(out, "chats-avatars-dark.png"), 300, 680, true) {
            ChatListPane(
                rows = listOf(
                    ChatListRow(id = "c1", title = "Аня", preview = "Буквы на подложке кита"),
                    ChatListRow(id = "c2", title = "Костя", preview = "Фото из Inly", photo = contactPhoto()),
                    ChatListRow(
                        id = "c3",
                        title = "Мария",
                        preview = "Битое фото — снова буквы",
                        photo = AvatarPhoto(key = "broken", jpeg = byteArrayOf(1, 2, 3, 4)),
                    ),
                ),
                selectedId = "c2",
                onSelect = {},
                onInvite = {},
                onCode = {},
            )
        }
        // Поиск по чатам и сообщениям (C-0045): найденный чат и блок «Сообщения».
        render(File(out, "chats-search-light.png"), 300, 680, false) {
            ChatListPane(
                rows = listOf(ChatListRow(id = "c1", title = "Аня", preview = "Привет")),
                selectedId = null,
                onSelect = {},
                onInvite = {},
                onCode = {},
                query = "ан",
                found = MessageSearch.search(
                    mapOf("c2" to listOf(message("m1", false, "Завтра в бане, не опаздывай", 1L))),
                    "ан",
                ) { "Костя" },
            )
        }
        render(File(out, "chat-header-avatar-dark.png"), 660, 680, true) {
            ChatPane(title = "Аня", messages = messages, onSend = {}, photo = contactPhoto())
        }
        render(File(out, "chat-header-initials-light.png"), 660, 680, false) {
            ChatPane(title = "Аня", messages = messages, onSend = {})
        }
        // Несколько закрепов (C-0056): плашка «Закреплённое 1 из 2» с полосками, метка 📌 у пузырей.
        for ((theme, dark) in listOf("light" to false, "dark" to true)) {
            render(File(out, "chat-pinned-$theme.png"), 660, 680, dark) {
                ChatPane(title = "Аня", messages = messages, onSend = {}, pinnedIds = messages.take(2).map { it.id })
            }
        }
    }

    /**
     * Кадр чата группы (C-0051): в шапке название и «3 участника» без звонков и «Как записать?», над пузырём —
     * имя отправителя у первого из подряд идущих, под первым пузырём — сводка реакций участников.
     * Второй кадр — меня убрали из группы: в шапке «Ты больше не участник», кнопки выхода нет, поля ввода нет.
     */
    /** Лента с исчезающими (C-0068): строка включения таймера, ⏱ у времени, ⏱ у названия. */
    @Test fun rendersDisappearing() {
        val out = File("build/snapshots").apply { mkdirs() }
        val feed = listOf(
            message(id = "d0", outgoing = false, text = "Привет!", at = 1_763_000_000),
            message(id = "d1", outgoing = false, text = "", at = 1_763_000_060).copy(text = null, disappearSet = 604_800),
            message(id = "d2", outgoing = false, text = "Теперь всё исчезнет через неделю", at = 1_763_000_120)
                .copy(disappearS = 604_800, expiresAt = 1_763_604_920),
            message(id = "d3", outgoing = true, text = "Ок", at = 1_763_000_180).copy(disappearS = 604_800),
            message(id = "d4", outgoing = true, text = "", at = 1_763_000_240).copy(text = null, disappearSet = 0),
        )
        render(File(out, "chat-disappearing-light.png"), 660, 680, false) {
            ChatPane(title = "Аня", messages = feed, onSend = {}, disappearing = true)
        }
    }

    @Test fun rendersGroupChat() {
        // Папка кадров модуля десктопа.
        val out = File("build/snapshots").apply { mkdirs() }
        // Тот же звонок при доступной группе и при запоздалом кадре после исключения.
        val call = GroupCallInfo(
            id = "c1", groupId = "g1", video = false, startedBy = "m1", startedAt = 0L, ended = false,
            participants = listOf("m1", "m2"),
        )
        fun hasBanner(scene: ImageComposeScene) =
            scene.semanticsNodes().any { DesktopStrings.groupCallBar(2) in it.texts() }
        for (dark in listOf(true, false)) {
            // Тема кадра: тёмная и светлая.
            val theme = if (dark) "dark" else "light"
            render(File(out, "chat-group-$theme.png"), 660, 680, dark) {
                ChatPane(
                    title = "Дача",
                    messages = groupMessages,
                    onSend = {},
                    isGroup = true,
                    subtitle = "3 участника",
                    senderTitle = { message -> if (message.outgoing) null else groupNames[message.senderMemberId] },
                    onLeave = {},
                )
            }
            // Идёт звонок группы (C-0071 Ф7): плашка «ответь с телефона» под шапкой.
            render(File(out, "chat-group-call-$theme.png"), 660, 680, dark, inspect = { assertTrue(hasBanner(it)) }) {
                ChatPane(
                    title = "Дача",
                    messages = groupMessages,
                    onSend = {},
                    isGroup = true,
                    subtitle = "3 участника",
                    senderTitle = { message -> if (message.outgoing) null else groupNames[message.senderMemberId] },
                    groupCall = call,
                )
            }
            render(File(out, "chat-group-left-$theme.png"), 660, 680, dark, inspect = { assertTrue(!hasBanner(it)) }) {
                ChatPane(
                    title = "Дача",
                    messages = groupMessages,
                    onSend = {},
                    isGroup = true,
                    subtitle = DesktopStrings.noLongerMember,
                    canWrite = false,
                    groupCall = call,
                    senderTitle = { message -> if (message.outgoing) null else groupNames[message.senderMemberId] },
                )
            }
        }
    }

    /**
     * Экраны звонка (C-0027 Ф4): входящий, идущий голосовой с таймером 01:05 и идущий видео — кадр собеседника
     * на всё окно и своё превью в углу. Данные свои: экран звонка без состояния, сеть не нужна.
     */
    @Test fun rendersCallScreens() {
        // Папка кадров модуля десктопа.
        val out = File("build/snapshots").apply { mkdirs() }
        render(File(out, "call-incoming-dark.png"), 660, 680, true) {
            callPane(
                state = CallState(phase = CallPhase.Incoming, peerContactId = "c1"),
                surfaces = null,
            )()
        }
        // Звонок по ссылке ждёт гостя (C-0027 Ф5): ссылка и «Копировать».
        render(File(out, "call-link-dark.png"), 660, 680, true) {
            callPane(
                state = CallState(phase = CallPhase.Ringing, linkUrl = "https://inly.chat/c/7K2M9QXA"),
                surfaces = null,
            )()
        }
        render(File(out, "call-active-light.png"), 660, 680, false) {
            callPane(
                state = CallState(
                    phase = CallPhase.Active,
                    peerContactId = "c1",
                    answeredAtMillis = answeredAt,
                    isMuted = true,
                    video = CallVideoState(available = true),
                ),
                surfaces = null,
            )()
        }
        render(File(out, "call-video-dark.png"), 660, 680, true) {
            callPane(
                state = CallState(
                    phase = CallPhase.Active,
                    peerContactId = "c1",
                    answeredAtMillis = answeredAt,
                    video = CallVideoState(
                        available = true,
                        cameraOn = true,
                        peerCameraOn = true,
                        hasPeerVideo = true,
                    ),
                ),
                surfaces = callSurfaces(),
            )()
        }
    }

    /** Канал (C-0073 Ф7): лента с фото из файла без сети, шапка с подписчиками, автор и подписчик. */
    @Test fun rendersChannel() {
        val out = File("build/snapshots").apply { mkdirs() }
        val photo = SkiaImage.makeFromEncoded(photoFile().readBytes()).toComposeImageBitmap()
        for (dark in listOf(true, false)) {
            val theme = if (dark) "dark" else "light"
            render(File(out, "channel-$theme.png"), 660, 680, dark) {
                ChannelPane(
                    title = "Новости",
                    subscriberCount = 3,
                    posts = channelPosts,
                    canManage = true,
                    waitingKey = false,
                    error = null,
                    commentsEnabled = true,
                    loadPhoto = { id -> if (id == "photo-1") photo else null },
                )
            }
            render(File(out, "channel-subscriber-$theme.png"), 660, 680, dark) {
                ChannelPane(
                    title = "Новости",
                    subscriberCount = 3,
                    posts = channelPosts,
                    canManage = false,
                    waitingKey = true,
                    error = DesktopStrings.channelWaitingKey,
                    commentsEnabled = false,
                    loadPhoto = { id -> if (id == "photo-1") photo else null },
                )
            }
        }
    }

    /** Канал: лента — только корневые посты по порядку; подпись — имя автора, иначе название канала. */
    @Test fun channelPostsAreRootsInOrder() {
        val root2 = channelPost("p2", 2, "Аня", "второй")
        val root1 = channelPost("p1", 1, "Аня", "первый")
        val comment = channelPost("c1", 3, "Боря", "коммент", parentId = "p1")
        assertEquals(listOf("p1", "p2"), channelRootPosts(listOf(root2, comment, root1)).map { it.id })
        assertEquals("Новости", channelAuthorName(root1.copy(authorName = ""), "Новости"))
        assertEquals(DesktopStrings.channelAuthorUnknown, channelAuthorName(root1.copy(authorName = null), ""))
    }

    /** Канал: меню по правам протокола — закреп только автор канала, удаление автор поста или автор канала. */
    @Test fun channelPostRightsFollowProtocol() {
        val own = channelPost("p1", 1, "Аня", "текст", mine = true)
        val alien = channelPost("p2", 2, "Боря", "текст", mine = false)
        assertTrue(canDeleteChannelPost(canManage = false, own))
        assertTrue(!canDeleteChannelPost(canManage = false, alien))
        assertTrue(!canPinChannelPost(canManage = false, own))
        assertTrue(canPinChannelPost(canManage = true, own))
        assertTrue(canDeleteChannelPost(canManage = true, alien))
        assertTrue(!canPinChannelPost(canManage = true, own.copy(deleted = true)))
    }

    /** Канал: повторная реакция снимается по моей реакции; mime фото по расширению; моя реакция в счётчиках. */
    @Test fun channelReactionToggleUsesMine() {
        assertEquals(null, toggledReaction("👍", "👍"))
        assertEquals("❤️", toggledReaction("👍", "❤️"))
        assertEquals("👍", toggledReaction(null, "👍"))
        assertEquals("image/jpeg", channelMimeOf("/tmp/photo.JPG"))
        assertEquals("image/png", channelMimeOf("a/b/photo.png"))
        assertEquals("application/octet-stream", channelMimeOf("doc.pdf"))
        val reactions = channelReactions(
            channelPost("p1", 1, "Аня", "текст", reactions = mapOf("👍" to 2), myReaction = "🔥"),
        )
        assertEquals(listOf("👍", "🔥"), reactions.map { it.emoji })
        assertTrue(reactions.first { it.emoji == "🔥" }.mine)
        assertTrue(!reactions.first { it.emoji == "👍" }.mine)
    }

    /** Канал: подписчик не видит поля ввода и скрепки, видит запрет писать, но кликает реакцию. */
    @Test fun channelSubscriberCannotWriteAndCanReact() {
        var reacted: Triple<String, String, String>? = null
        val scene = channelScene(
            canManage = false,
            onReact = { channelId, id, emoji -> reacted = Triple(channelId, id, emoji) },
        )
        scene.render()
        val nodes = scene.semanticsNodes()
        assertEquals(1, nodes.count { node -> DesktopStrings.channelWriteDenied in node.texts() })
        assertTrue(nodes.none { node -> DesktopStrings.channelAttachPhoto in node.descriptions() })
        assertTrue(nodes.none { node -> node.config.contains(SemanticsProperties.EditableText) })
        val chip = scene.findClickableText("👍 2")
        assertTrue("чип реакции не найден", chip != null && chip.click())
        assertEquals(Triple("ch-1", "p1", "👍"), reacted)
        scene.close()
    }

    /** Канал: автор отправляет текст, открывает меню поста и удаляет свой пост только после подтверждения. */
    @Test fun channelAuthorSendsTextAndDeletesWithConfirm() {
        var sent: String? = null
        var deleted: String? = null
        var pinned: Boolean? = null
        val own = channelPost("p1", 1, "Аня", "Мой пост", mine = true, reactions = mapOf("👍" to 1), myReaction = "👍")
        val scene = channelScene(
            canManage = true,
            posts = listOf(own),
            onSendPost = { _, text -> sent = text; true },
            onDeletePost = { _, id -> deleted = id },
            onPinPost = { _, _, value -> pinned = value },
        )
        scene.render()
        val input = scene.semanticsNodes().firstOrNull { node -> DesktopStrings.channelInputHint in node.descriptions() }
        assertTrue("поле ввода не найдено", input != null)
        assertTrue("SetText не сработал", input!!.setText("Новый пост"))
        scene.render()
        val send = scene.semanticsNodes().firstOrNull { node ->
            DesktopStrings.send in node.descriptions() && node.config.contains(SemanticsActions.OnClick)
        }
        assertTrue("кнопка отправки не найдена", send != null && send.click())
        scene.render()
        assertEquals("Новый пост", sent)
        // Меню поста: «Закрепить» у автора канала, затем «Удалить» с подтверждением.
        val menu = scene.semanticsNodes().firstOrNull { node -> DesktopStrings.channelMenuMore in node.descriptions() }
        assertTrue("меню поста не найдено", menu != null && menu.click())
        scene.render()
        val pinItem = scene.semanticsNodes().firstOrNull { node ->
            DesktopStrings.pin in node.texts() && node.config.contains(SemanticsActions.OnClick)
        }
        assertTrue("пункт закрепа не найден", pinItem != null && pinItem.click())
        scene.render()
        assertEquals(true, pinned)
        val menuAgain = scene.semanticsNodes().firstOrNull { node -> DesktopStrings.channelMenuMore in node.descriptions() }
        assertTrue(menuAgain != null && menuAgain.click())
        scene.render()
        val deleteItem = scene.semanticsNodes().firstOrNull { node ->
            DesktopStrings.channelDelete in node.texts() && node.config.contains(SemanticsActions.OnClick)
        }
        assertTrue("пункт удаления не найден", deleteItem != null && deleteItem.click())
        assertTrue("удаление без подтверждения", deleted == null)
        scene.render()
        assertTrue(
            "подтверждение не показано",
            scene.semanticsNodes().any { node -> DesktopStrings.channelDeleteConfirm in node.texts() },
        )
        val confirm = scene.semanticsNodes().firstOrNull { node ->
            DesktopStrings.channelDelete in node.texts() && node.config.contains(SemanticsActions.OnClick)
        }
        assertTrue("кнопка подтверждения не найдена", confirm != null && confirm.click())
        scene.render()
        assertEquals("p1", deleted)
        scene.close()
    }

    /** Канал: переключение не показывает чужие посты, ожидание и ошибку под другой шапкой. */
    @Test fun channelSwitchFiltersStaleSnapshot() {
        val channelA = channelEntry("ch-a", "Канал A")
        val channelB = channelEntry("ch-b", "Канал B")
        val postA = channelPost("p1", 5, "Аня", "старый")
        val stale = channelViewOf(
            channel = channelB,
            data = ChannelData("ch-a", listOf(postA), waitingKey = true),
            notice = ChannelNotice("ch-a", "Ошибка A"),
        )
        assertEquals("ch-b", stale.channel?.group?.id)
        assertTrue("показаны посты прошлого канала", stale.posts.isEmpty())
        assertTrue("показано ожидание ключа прошлого канала", !stale.waitingKey)
        assertEquals("показана ошибка прошлого канала", null, stale.error)
        val postB = channelPost("p2", 5, "Аня", "новый")
        val fresh = channelViewOf(
            channel = channelB,
            data = ChannelData("ch-b", listOf(postB), waitingKey = true),
            notice = ChannelNotice("ch-b", "Ошибка B"),
        )
        assertEquals(listOf("p2"), fresh.posts.map { it.id })
        assertTrue(fresh.waitingKey)
        assertEquals("Ошибка B", fresh.error)
        assertEquals("ch-a", channelEntry("ch-a", "Канал A").group.id)
    }

    /** Канал: markRead и ошибка привязаны к id канала, даже если num совпал. */
    @Test fun channelReadAndNoticeStayWithOriginChannel() {
        assertEquals(null, channelReadTarget(activeChannelId = "ch-b", fromChannelId = "ch-a", num = 5))
        assertEquals(5L, channelReadTarget(activeChannelId = "ch-a", fromChannelId = "ch-a", num = 5))
        assertEquals(null, channelReadTarget(activeChannelId = "ch-a", fromChannelId = "ch-a", num = 0))
        assertEquals(
            null,
            channelNoticeFor(activeChannelId = "ch-b", groupId = "ch-a", failure = GroupFailure.FORBIDDEN),
        )
        val notice = channelNoticeFor("ch-a", "ch-a", GroupFailure.FORBIDDEN)
        assertEquals("ch-a", notice?.channelId)
        assertTrue(notice?.text?.isNotBlank() == true)
    }

    /** Канал: onPostsShown при смене канала с тем же num несёт id того канала, откуда посты. */
    @Test fun channelPostsShownCarriesCurrentChannelId() {
        val shown = mutableListOf<Pair<String, Long>>()
        val channelId = mutableStateOf("ch-a")
        val title = mutableStateOf("A")
        val posts = mutableStateOf(listOf(channelPost("p1", 7, "Аня", "A")))
        val scene = ImageComposeScene(660, 680, Density(1f)) {
            InlyDesktopTheme(darkTheme = true) {
                ChannelPane(
                    title = title.value,
                    subscriberCount = 1,
                    posts = posts.value,
                    canManage = false,
                    waitingKey = false,
                    error = null,
                    commentsEnabled = true,
                    channelId = channelId.value,
                    onPostsShown = { id, num -> shown += id to num },
                )
            }
        }
        scene.render()
        assertEquals(listOf("ch-a" to 7L), shown)
        channelId.value = "ch-b"
        title.value = "B"
        posts.value = listOf(channelPost("p2", 7, "Аня", "B"))
        scene.render()
        assertEquals("ch-a" to 7L, shown.first())
        assertEquals("ch-b" to 7L, shown.last())
        scene.close()
    }

    /** Канал: на пост без счётчика можно поставить стандартную реакцию локализованной кнопкой. */
    @Test fun channelCanAddStandardReactionWithoutCounter() {
        var reacted: Pair<String, String>? = null
        val post = channelPost("p1", 1, "Аня", "Без реакций")
        val scene = channelScene(
            canManage = false,
            posts = listOf(post),
            onReact = { _, id, emoji -> reacted = id to emoji },
        )
        scene.render()
        val add = scene.semanticsNodes().firstOrNull { node ->
            DesktopStrings.channelAddReaction in node.descriptions() && node.config.contains(SemanticsActions.OnClick)
        }
        assertTrue("кнопка реакции не найдена", add != null && add.click())
        scene.render()
        val like = scene.semanticsNodes().firstOrNull { node ->
            "👍" in node.texts() && node.config.contains(SemanticsActions.OnClick)
        }
        assertTrue("👍 в выборе не найден", like != null && like.click())
        assertEquals("p1" to "👍", reacted)
        scene.close()
    }

    /** Канал: текст черновика остаётся в поле, если отправка не удалась. */
    @Test fun channelDraftStaysWhenSendFails() {
        val own = channelPost("p1", 1, "Аня", "Пост", mine = true)
        val scene = channelScene(
            canManage = true,
            posts = listOf(own),
            onSendPost = { _, _ -> false },
        )
        scene.render()
        val input = scene.semanticsNodes().firstOrNull { node ->
            DesktopStrings.channelInputHint in node.descriptions()
        }
        assertTrue("поле ввода не найдено", input != null && input.setText("Черновик"))
        scene.render()
        val send = scene.semanticsNodes().firstOrNull { node ->
            DesktopStrings.send in node.descriptions() && node.config.contains(SemanticsActions.OnClick)
        }
        assertTrue("кнопка отправки не найдена", send != null && send.click())
        scene.render()
        val draft = scene.semanticsNodes().firstNotNullOfOrNull { node -> node.editableText() }
        assertEquals("Черновик", draft)
        scene.close()
    }

    /** Канал: фото грузятся лениво только для созданных элементов ленты, а не всей истории. */
    @Test fun channelPhotosLoadLazily() {
        val requested = mutableListOf<String>()
        val many = (1..60).map { n ->
            channelPost(
                id = "p$n",
                num = n.toLong(),
                authorName = "Аня",
                text = "Пост $n",
                attachment = ChannelAttachment("photo-$n", "image/jpeg", "p$n.jpg", 1024),
            )
        }
        val scene = channelScene(
            canManage = false,
            posts = many,
            loadPhoto = { id -> requested += id; null },
        )
        scene.render()
        assertTrue("фото не запрошено", requested.isNotEmpty())
        assertTrue("запрошена вся история: ${requested.size}", requested.size < many.size)
        scene.close()
    }

    /** Сцена ChannelPane для интерактивных проверок без сети. */
    private fun channelScene(
        canManage: Boolean,
        posts: List<ChannelPost> = channelPosts,
        onSendPost: suspend (String, String) -> Boolean = { _, _ -> true },
        onReact: (String, String, String) -> Unit = { _, _, _ -> },
        onDeletePost: (String, String) -> Unit = { _, _ -> },
        onPinPost: (String, String, Boolean) -> Unit = { _, _, _ -> },
        onPostsShown: (String, Long) -> Unit = { _, _ -> },
        loadPhoto: suspend (String) -> ImageBitmap? = { null },
    ): ImageComposeScene = ImageComposeScene(660, 680, Density(1f)) {
        InlyDesktopTheme(darkTheme = true) {
            ChannelPane(
                title = "Новости",
                subscriberCount = 3,
                posts = posts,
                canManage = canManage,
                waitingKey = false,
                error = null,
                commentsEnabled = true,
                channelId = "ch-1",
                loadPhoto = loadPhoto,
                onSendPost = onSendPost,
                onReact = onReact,
                onDeletePost = onDeletePost,
                onPinPost = onPinPost,
                onPostsShown = onPostsShown,
            )
        }
    }

    /** Все узлы семантики сцены, включая попапы меню. */
    private fun ImageComposeScene.semanticsNodes(): List<SemanticsNode> =
        semanticsOwners.flatMap { owner -> owner.rootSemanticsNode.walk() }

    /** Узел и его потомки. */
    private fun SemanticsNode.walk(): List<SemanticsNode> =
        listOf(this) + children.flatMap { child -> child.walk() }

    /** Тексты узла семантики. */
    private fun SemanticsNode.texts(): List<String> =
        if (config.contains(SemanticsProperties.Text)) config.get(SemanticsProperties.Text).map { it.text } else emptyList()

    /** Описания для чтения с экрана у узла семантики. */
    private fun SemanticsNode.descriptions(): List<String> =
        if (config.contains(SemanticsProperties.ContentDescription)) {
            config.get(SemanticsProperties.ContentDescription)
        } else {
            emptyList()
        }

    /** Кликабельный узел с текстом [text]. */
    private fun ImageComposeScene.findClickableText(text: String): SemanticsNode? =
        semanticsNodes().firstOrNull { node -> text in node.texts() && node.config.contains(SemanticsActions.OnClick) }

    /** Нажатие кликабельного узла через семантическое действие. */
    private fun SemanticsNode.click(): Boolean = config.get(SemanticsActions.OnClick).action?.invoke() ?: false

    /** Ввод текста в поле через семантическое действие. */
    private fun SemanticsNode.setText(text: String): Boolean {
        if (!config.contains(SemanticsActions.SetText)) return false
        return config.get(SemanticsActions.SetText).action?.invoke(AnnotatedString(text)) ?: false
    }

    /** Текст редактируемого поля узла; не поле — `null`. */
    private fun SemanticsNode.editableText(): String? =
        if (config.contains(SemanticsProperties.EditableText)) config.get(SemanticsProperties.EditableText).text else null

    /** Канал-группа для проверок привязки данных к id. */
    private fun channelEntry(id: String, title: String): GroupEntry = GroupEntry(
        group = Group(
            id = id,
            title = title,
            photoVersion = null,
            myRole = GroupRole.OWNER,
            myMemberId = "u1",
            joinApproval = false,
            muted = false,
            memberCount = 1,
            createdAt = 1_763_000_000,
            kind = GroupKind.CHANNEL,
            comments = true,
            subscriberCount = 1,
        ),
        members = emptyList(),
    )

    /** Пост канала для тестов и кадров. */
    private fun channelPost(
        id: String,
        num: Long,
        authorName: String?,
        text: String?,
        parentId: String? = null,
        at: Long = 1_763_000_000,
        editedAt: Long? = null,
        deleted: Boolean = false,
        pinned: Boolean = false,
        locked: Boolean = false,
        mine: Boolean = false,
        reactions: Map<String, Int> = emptyMap(),
        myReaction: String? = null,
        commentCount: Int = 0,
        attachment: ChannelAttachment? = null,
    ): ChannelPost = ChannelPost(
        id = id,
        num = num,
        seq = num,
        authorMemberId = "u1",
        parentId = parentId,
        ep = 1,
        createdAt = at,
        editedAt = editedAt,
        deleted = deleted,
        pinned = pinned,
        commentCount = commentCount,
        views = 2,
        reactions = reactions,
        myReaction = myReaction,
        text = text,
        attachment = attachment,
        sticker = null,
        linkPreview = null,
        authorName = authorName,
        replyTo = null,
        locked = locked,
        mine = mine,
    )

    /** Экран звонка кадра: имя «Аня» и пустые колбэки — кадр рисуется без нажатий. */
    private fun callPane(state: CallState, surfaces: CallVideoSurfaces?): @Composable () -> Unit = {
        CallPane(
            peerName = "Аня",
            state = state,
            nowMillis = now,
            surfaces = surfaces,
            onAnswer = {},
            onHangUp = {},
            onToggleMute = {},
            onToggleCamera = {},
            onDismiss = {},
        )
    }

    /** Экраны видео кадра: кадр собеседника и своё превью (фронтальная камера — зеркальное). */
    private fun callSurfaces(): CallVideoSurfaces = CallVideoSurfaces(
        remote = stillSurface(picture(PEER_FILL, PEER_SHAPE), mirror = false),
        local = stillSurface(picture(MY_FILL, MY_SHAPE), mirror = true),
    )

    /** Поверхность с застывшим кадром: в кадре поток из одного значения, камера уже «включена». */
    private fun stillSurface(image: BufferedImage, mirror: Boolean): CallVideoSurface = object : CallVideoSurface {
        override val frame: StateFlow<BufferedImage?> = MutableStateFlow<BufferedImage?>(image)
        override val mirror: Boolean = mirror
    }

    /**
     * Картинка звонка: небо [fill], земля [shape] и круг посередине — кадр читается как изображение с камеры,
     * а не как фон окна; по земле видно, что кадр растянут на всё окно.
     */
    private fun picture(fill: Int, shape: Int): BufferedImage {
        val image = BufferedImage(FRAME_WIDTH, FRAME_HEIGHT, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color(fill)
        graphics.fillRect(0, 0, image.width, image.height)
        graphics.color = Color(shape)
        graphics.fillRect(0, image.height * HORIZON_SHARE / FULL_SHARE, image.width, image.height)
        graphics.fillOval(
            image.width * SHAPE_INSET / FULL_SHARE,
            image.height * SHAPE_INSET / FULL_SHARE,
            image.width * SHAPE_SHARE / FULL_SHARE,
            image.height * SHAPE_SHARE / FULL_SHARE,
        )
        graphics.dispose()
        return image
    }

    /** Рисует [content] в кадр [width] × [height] и сохраняет PNG в [file]. */
    private fun render(
        file: File,
        width: Int,
        height: Int,
        dark: Boolean,
        inspect: (ImageComposeScene) -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        // Фон окна под панелью: панель занимает не весь кадр (список — 300 dp из 660).
        val background = if (dark) InlyColors.dark.screenBackground else InlyColors.light.screenBackground
        renderSnapshot(file, width, height, dark, inspect) {
            Box(Modifier.fillMaxSize().background(background)) {
                content()
            }
        }
    }

    /** Сообщение ленты для кадра. */
    private fun message(id: String, outgoing: Boolean, text: String, at: Long) = ChatMessage(
        id = id,
        clientId = null,
        contactId = "c1",
        outgoing = outgoing,
        text = text,
        createdAt = at,
    )

    /** Сообщение группы для кадра: отправитель [memberId], реакции участников [reactions]. */
    private fun groupMessage(
        id: String,
        memberId: String,
        text: String,
        at: Long,
        reactions: Map<String, String> = emptyMap(),
    ) = ChatMessage(
        id = id,
        clientId = null,
        contactId = "g:1",
        outgoing = false,
        text = text,
        createdAt = at,
        senderMemberId = memberId,
        memberReactions = reactions,
    )

    /** Сообщение с вложением: текст — подпись, её нет. */
    private fun attached(id: String, outgoing: Boolean, attachment: ChatAttachment) = ChatMessage(
        id = id,
        clientId = null,
        contactId = "c1",
        outgoing = outgoing,
        text = null,
        createdAt = 1_763_000_240,
        attachment = attachment,
    )

    /** Файл фото для превью вложения: рисуется skia и лежит во временной папке кадра. */
    private fun photoFile(): File {
        val file = File(attachments, "photo.png")
        if (file.isFile) return file
        file.parentFile?.mkdirs()
        val surface = Surface.makeRasterN32Premul(480, 320)
        surface.canvas.clear(0xFF3366CC.toInt())
        surface.canvas.drawRect(Rect.makeXYWH(60f, 50f, 360f, 220f), Paint().apply { color = 0xFFFFCC33.toInt() })
        val image = surface.makeImageSnapshot()
        file.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        image.close()
        surface.close()
        return file
    }

    /** Фото контакта для кадра: маленький JPEG рисуется AWT (Android-кода в тесте десктопа нет). */
    private fun contactPhoto(key: String = AVATAR_KEY): AvatarPhoto {
        val image = BufferedImage(AVATAR_SIDE, AVATAR_SIDE, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = Color(AVATAR_FILL)
        graphics.fillRect(0, 0, image.width, image.height)
        graphics.color = Color(AVATAR_SHAPE)
        graphics.fillOval(image.width / 4, image.height / 4, image.width / 2, image.height / 2)
        graphics.dispose()
        // JPEG: фото профиля на телефоне тоже приходит JPEG-ом.
        val bytes = ByteArrayOutputStream().use { out ->
            ImageIO.write(image, "jpg", out)
            out.toByteArray()
        }
        return AvatarPhoto(key = key, jpeg = bytes)
    }
}
