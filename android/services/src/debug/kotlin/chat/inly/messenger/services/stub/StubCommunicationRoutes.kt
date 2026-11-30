/*
 * StubCommunicationRoutes.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: отвечает на маршруты «Общения» без сети: приглашения (`/v1/invites`, список действующих и отзыв), ссылки
 * (`/v1/links`), контакты, блоки и фото профиля. Помнит контакты, блоки, отозванные коды и фото в памяти до
 * перезапуска процесса.
 * Зачем: флаг запуска `stubBackend` — проверка добавления контакта, QR, списка, блока и фото на эмуляторе без боевого
 * сервера (блок D паритета). Особые коды для проверки отказов: `00000000` — просрочен, `11111111` — не найден,
 * `22222222` — собственный код, `33333333` — собеседник недостижим; любой другой код создаёт контакт Anna. Коды для
 * проверки звонков (блок E): `44444444` — контакт «занят» (409 call_busy), `55555555` — недостижим при звонке,
 * `66666666` — не отвечает, `77777777` — отклоняет, `88888888` — связь обрывается один раз, `99999999` — «слишком
 * много звонков»,
 * `12121212` — телефон без видео (блок G);
 * ссылка `CA110001` — звонок по ссылке, на который можно ответить (экран «Ответить»).
 * Связи: вызывает StubBackendTransport; формат ответов — GlassesVoice `backend/API.md`; DTO — backend/dto.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendRequest
import chat.inly.messenger.services.backend.BackendResponse
import chat.inly.messenger.services.backend.dto.ActiveInviteDto
import chat.inly.messenger.services.backend.dto.AvatarUploadRequest
import chat.inly.messenger.services.backend.dto.AvatarVersionResponse
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.dto.BlockDto
import chat.inly.messenger.services.backend.dto.BlocksResponse
import chat.inly.messenger.services.backend.dto.ContactBlockResponse
import chat.inly.messenger.services.backend.dto.ContactDto
import chat.inly.messenger.services.backend.dto.ContactPatchRequest
import chat.inly.messenger.services.backend.dto.ContactsResponse
import chat.inly.messenger.services.backend.dto.ErrorDto
import chat.inly.messenger.services.backend.dto.InviteListResponse
import chat.inly.messenger.services.backend.dto.InviteRequest
import chat.inly.messenger.services.backend.dto.InviteResponse
import chat.inly.messenger.services.backend.dto.LinkDto
import chat.inly.messenger.services.backend.dto.RedeemResponse
import chat.inly.messenger.services.backend.dto.RevokeResponse
import chat.inly.messenger.services.backend.dto.UnblockResponse
import kotlinx.serialization.KSerializer
import java.net.HttpURLConnection

/**
 * Маршруты «Общения» сервера-заглушки с состоянием в памяти.
 *
 * @param seedContact контакт Boris уже есть без приглашения (флаг запуска `stubContact`): меню «Без звука» и
 * «Удалить», чат и звонок проверяются на эмуляторе без добавления контакта.
 */
internal class StubCommunicationRoutes(seedContact: Boolean = false) {
    /** Контакты заглушки по порядку добавления. */
    private val contacts = mutableListOf<ContactDto>()

    /** Блоки заглушки: id блока → контакт. */
    private val blocks = linkedMapOf<String, String>()

    /** Код выданного приглашения этого устройства; `null` — не выдавали. */
    private var ownCode: String? = null

    /** Сколько раз спросили состояние своего кода: на третий раз «его погасили». */
    private var ownCodePolls = 0

    /** Отозванные коды заглушки: их больше нет в списке действующих. */
    private val revoked = mutableSetOf<String>()

    /** Имя, под которым пригласили в последний раз. */
    private var label: String? = null

    /** Фото профиля (base64 JPEG) и его версия; `null` — фото нет. */
    private var avatar: String? = null

    /** Версия своего фото. */
    private var avatarVersion = 0

    /** Следующий номер контакта и блока. */
    private var counter = 0

    init {
        // Контакт без приглашения: Boris, как будто его добавили раньше.
        if (seedContact) addContact()
    }

    /** Ответ на запрос или `null`, если путь [path] не из «Общения». */
    fun respond(request: BackendRequest, path: String): BackendResponse? = when {
        path == BackendEndpoint.INVITES ->
            if (request.method == "GET") inviteList() else createInvite(request)
        path.startsWith("${BackendEndpoint.INVITES}/") -> invite(request, path.substringAfter('/').substringAfter('/'))
        path.startsWith("${BackendEndpoint.LINKS}/") -> link(path.substringAfterLast('/'))
        path == BackendEndpoint.CONTACTS -> ok(ContactsResponse.serializer(), ContactsResponse(contacts.toList()))
        path.startsWith("${BackendEndpoint.CONTACTS}/") ->
            contact(request, path.removePrefix("${BackendEndpoint.CONTACTS}/"))
        path == BackendEndpoint.BLOCKS -> ok(BlocksResponse.serializer(), BlocksResponse(blockDtos()))
        path.startsWith("${BackendEndpoint.BLOCKS}/") -> unblock(path.substringAfterLast('/'))
        path == BackendEndpoint.PROFILE -> ok(AvatarVersionResponse.serializer(), AvatarVersionResponse(version()))
        path == BackendEndpoint.PROFILE_AVATAR -> profileAvatar(request)
        else -> null
    }

    /** Действующие приглашения: свой код, если он выдан, и второй код для проверки отзыва соседней строки. */
    private fun inviteList(): BackendResponse {
        // Коды заглушки: свой последний и «второй» — оба кроме отозванных.
        val codes = listOfNotNull(
            ownCode?.let { code -> ActiveInviteDto(code, OWN_DISPLAY, url(code), now() - HOUR, now() + HOUR, label) },
            SECOND_CODE.takeIf { it !in revoked }?.let { code ->
                ActiveInviteDto(code, SECOND_DISPLAY, url(code), now() - DAY, now() + DAY, SECOND_LABEL)
            },
        ).filterNot { it.code in revoked }
        return ok(InviteListResponse.serializer(), InviteListResponse(codes))
    }

    /** Новое приглашение: фиксированный код образца из контракта. */
    private fun createInvite(request: BackendRequest): BackendResponse {
        // Тело запроса; без языков сервер отвечает 400.
        val body = try {
            BackendJson.format.decodeFromString(InviteRequest.serializer(), request.body.orEmpty())
        } catch (_: IllegalArgumentException) {
            return refuse(HttpURLConnection.HTTP_BAD_REQUEST, "bad_request")
        }
        ownCode = OWN_CODE
        ownCodePolls = 0
        label = body.label
        return ok(
            InviteResponse.serializer(),
            InviteResponse(code = OWN_CODE, displayCode = OWN_DISPLAY, url = url(OWN_CODE)),
        )
    }

    /** `DELETE` отзывает, `POST …/redeem` гасит. */
    private fun invite(request: BackendRequest, rest: String): BackendResponse {
        if (request.method == "DELETE") {
            // Отозванный код: свой забываем, чужой помечаем — в списке его больше не будет.
            if (rest == ownCode) {
                ownCode = null
                label = null
            } else {
                revoked += rest
            }
            return ok(RevokeResponse.serializer(), RevokeResponse(revoked = true))
        }
        // Код без хвоста `/redeem`.
        val code = rest.substringBefore('/')
        return when (code) {
            EXPIRED -> refuse(HttpURLConnection.HTTP_GONE, "invite_expired")
            MISSING -> refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
            OWN -> refuse(HttpURLConnection.HTTP_BAD_REQUEST, "own_invite")
            UNREACHABLE -> refuse(HttpURLConnection.HTTP_CONFLICT, "callee_unreachable")
            else -> {
                // Добавленный контакт: особые коды дают контакт со сценарием звонка.
                val scenario = CALL_SCENARIOS[code].orEmpty()
                // Код «телефона без видео»: видео недоступно с этого момента (лист набора объясняет, звонок со звуком).
                if (scenario == NO_VIDEO) StubVideoSwitch.unsupported = true
                // Контакт, добавленный по коду.
                val added = addContact(scenario)
                ok(RedeemResponse.serializer(), RedeemResponse(contact = added, fromLabel = "Anna"))
            }
        }
    }

    /** Состояние ссылки: свой код на третьем опросе гасится; чужой — открытое приглашение Anna. */
    private fun link(code: String): BackendResponse = when {
        code == EXPIRED -> refuse(HttpURLConnection.HTTP_GONE, "invite_expired")
        code == MISSING -> refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
        code == ownCode -> ownLink()
        code == CALL_LINK -> ok(
            LinkDto.serializer(),
            LinkDto(kind = "call", state = "ringing", fromLabel = "Anna", callId = CALL_LINK_ID),
        )
        else -> ok(
            LinkDto.serializer(),
            LinkDto(kind = "contact", state = "open", fromLabel = "Anna"),
        )
    }

    /** Свой код: пока открыт, а на третьем опросе «его погасили» и появился контакт. */
    private fun ownLink(): BackendResponse {
        ownCodePolls += 1
        if (ownCodePolls < REDEEM_AFTER_POLLS) {
            return ok(LinkDto.serializer(), LinkDto(kind = "contact", state = "open", fromLabel = label))
        }
        // Контакт, который «погасил» код.
        val added = addContact()
        ownCode = null
        return ok(LinkDto.serializer(), LinkDto(kind = "contact", state = "redeemed", contactId = added.id))
    }

    /** Действия над контактом `…/<id>`, `…/<id>/block`, `…/<id>/avatar`. */
    private fun contact(request: BackendRequest, rest: String): BackendResponse {
        // Идентификатор контакта и действие.
        val id = rest.substringBefore('/')
        val action = rest.substringAfter('/', missingDelimiterValue = "")
        val index = contacts.indexOfFirst { it.id == id }
        if (index < 0) return refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
        return when {
            action == "avatar" -> BackendResponse(HttpURLConnection.HTTP_OK, CONTACT_PHOTO)
            action == "block" -> block(request, index)
            request.method == "DELETE" -> {
                contacts.removeAt(index)
                ok(RevokeResponse.serializer(), RevokeResponse(revoked = true))
            }
            else -> patch(request, index)
        }
    }

    /** `PATCH`: «Без звука». */
    private fun patch(request: BackendRequest, index: Int): BackendResponse {
        // Присланные поля; пустое тело — ничего не менять.
        val body = try {
            BackendJson.format.decodeFromString(ContactPatchRequest.serializer(), request.body.orEmpty())
        } catch (_: IllegalArgumentException) {
            ContactPatchRequest()
        }
        contacts[index] = contacts[index].copy(muted = body.muted ?: contacts[index].muted)
        return ok(ContactBlockResponse.serializer(), ContactBlockResponse(blocked = contacts[index].blocked))
    }

    /** Блок контакта: `POST` ставит, `DELETE` снимает. */
    private fun block(request: BackendRequest, index: Int): BackendResponse {
        // Контакт и новое состояние блока.
        val current = contacts[index]
        val blocked = request.method == "POST"
        contacts[index] = current.copy(blocked = blocked)
        if (blocked) blocks["block-${current.id}"] = current.id else blocks.remove("block-${current.id}")
        return ok(ContactBlockResponse.serializer(), ContactBlockResponse(blocked = blocked))
    }

    /** Снимает блок по его id. */
    private fun unblock(blockId: String): BackendResponse {
        // Контакт, чей блок снимают.
        val contactId = blocks.remove(blockId)
        contacts.indexOfFirst { it.id == contactId }.takeIf { it >= 0 }?.let { index ->
            contacts[index] = contacts[index].copy(blocked = false)
        }
        return ok(UnblockResponse.serializer(), UnblockResponse(unblocked = contactId != null))
    }

    /** Блоки в виде записей сервера. */
    private fun blockDtos(): List<BlockDto> =
        blocks.map { (id, contactId) -> BlockDto(id = id, kind = "contact", contactId = contactId, createdAt = now()) }

    /** Своё фото: `GET` файл, `PUT` загрузка, `DELETE` удаление. */
    private fun profileAvatar(request: BackendRequest): BackendResponse = when (request.method) {
        "PUT" -> {
            // Загруженное фото; без поля `image` сервер отвечает 400.
            val upload = try {
                BackendJson.format.decodeFromString(AvatarUploadRequest.serializer(), request.body.orEmpty())
            } catch (_: IllegalArgumentException) {
                null
            }
            if (upload == null) {
                refuse(HttpURLConnection.HTTP_BAD_REQUEST, "bad_image")
            } else {
                avatar = upload.image
                avatarVersion += 1
                ok(AvatarVersionResponse.serializer(), AvatarVersionResponse(avatarVersion))
            }
        }
        "DELETE" -> {
            avatar = null
            ok(AvatarVersionResponse.serializer(), AvatarVersionResponse(null))
        }
        else -> avatar?.let { BackendResponse(HttpURLConnection.HTTP_OK, it) }
            ?: refuse(HttpURLConnection.HTTP_NOT_FOUND, "not_found")
    }

    /** Версия своего фото или `null`. */
    private fun version(): Int? = if (avatar == null) null else avatarVersion

    /** Добавляет контакта «Аня» (со сценарием звонка [scenario] в конце id) и возвращает его. */
    private fun addContact(scenario: String = ""): ContactDto {
        counter += 1
        // Контакт с фото версии 1 (кружок образца).
        val added = ContactDto(
            id = "stub-contact-$counter$scenario",
            peerLastSeenAt = now(),
            avatarVersion = 1,
            createdAt = now(),
        )
        contacts += added
        return added
    }

    /** «Сейчас» заглушки: часы телефона, секунды Unix (контакты — «был в сети сегодня»). */
    private fun now(): Long = System.currentTimeMillis() / MILLIS_PER_SECOND

    /** Ссылка приглашения на код [code]. */
    private fun url(code: String): String = "https://inly.chat/c/$code"

    /** Успешный ответ 200 с телом [value]. */
    private fun <T> ok(serializer: KSerializer<T>, value: T): BackendResponse =
        BackendResponse(HttpURLConnection.HTTP_OK, BackendJson.format.encodeToString(serializer, value))

    /** Отказ с кодом контракта. */
    private fun refuse(status: Int, code: String): BackendResponse =
        BackendResponse(
            status,
            BackendJson.format.encodeToString(ErrorDto.serializer(), ErrorDto(code = code, error = code)),
        )

    /** Постоянные значения заглушки. */
    private companion object {
        /** Код приглашения этого устройства (образец контракта). */
        const val OWN_CODE = "7K2M9QXA"

        /** Тот же код для глаз: «XXXX-XXXX». */
        const val OWN_DISPLAY = "7K2M-9QXA"

        /** Второй действующий код заглушки: на нём проверяется отзыв соседней строки списка. */
        const val SECOND_CODE = "M4TQ8ZKD"

        /** Второй код для глаз. */
        const val SECOND_DISPLAY = "M4TQ-8ZKD"

        /** Имя, под которым выдан второй код. */
        const val SECOND_LABEL = "Work"

        /** Час в секундах: сроки приглашений заглушки. */
        const val HOUR = 3_600L

        /** Сутки в секундах. */
        const val DAY = 86_400L

        /** Просроченный код. */
        const val EXPIRED = "00000000"

        /** Код, которого нет. */
        const val MISSING = "11111111"

        /** Собственный код (нельзя погасить). */
        const val OWN = "22222222"

        /** Код, по которому собеседник недостижим. */
        const val UNREACHABLE = "33333333"

        /** Код ссылки-звонка, на который можно ответить. */
        const val CALL_LINK = "CA110001"

        /** Звонок по ссылке `CA110001` (id звонка заглушки). */
        const val CALL_LINK_ID = "00000000-0000-4000-8000-0000000000c1"

        /** Коды приглашения → сценарий звонка контакту (конец id контакта, см. StubCallRoutes). */
        val CALL_SCENARIOS: Map<String, String> = mapOf(
            "44444444" to "-busy",
            "55555555" to "-unreachable",
            "66666666" to "-silent",
            "77777777" to "-declines",
            "88888888" to "-flaky",
            "99999999" to "-toomany",
            NO_VIDEO_CODE to NO_VIDEO,
        )

        /** Код приглашения, после которого «телефон не умеет видео» (блок G). */
        const val NO_VIDEO_CODE = "12121212"

        /** Конец id контакта «телефона без видео» (см. StubCallRoutes). */
        const val NO_VIDEO = "-novideo"

        /** После скольких опросов своего кода его «погасили». */
        const val REDEEM_AFTER_POLLS = 3

        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L

        /** Фото контактов заглушки: JPEG 64 × 64 в base64. */
        const val CONTACT_PHOTO =
            "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAA0JCgsKCA0LCgsODg0PEyAVExISEyccHhcgLikxMC4pLSwzOko+MzZGNywtQFdBRkxO" +
                "UlNSMj5aYVpQYEpRUk//2wBDAQ4ODhMREyYVFSZPNS01T09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09P" +
                "T09PT09PT0//wAARCABAAEADASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUF" +
                "BAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVW" +
                "V1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi" +
                "4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAEC" +
                "AxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVm" +
                "Z2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq" +
                "8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDpqKKKo+aCiio5p4bdA88scSk4Bdgoz+NAElFRQXVvc7vs88Uu372xw2PyqWgGrBRRRQAU" +
                "UVHcTLb28s7glY0LkDrgDNAGD4i197OQ2dkcTjBeQjO3vgA9T/n6cfLLJNIZJpGkc9WY5J/GiWR5pnlkO53YsxxjJPWm1qlY9elS" +
                "VNWQqMyOroxVlOQQcEGuo8P+IZWnSzv3Mm8hY5Mcg9AD659fXr7ctRTauOpTjNWZ6pRVPSLo3ul29wxJZkwxIAyw4J49wauVieQ1" +
                "Z2YVFdw/abSaDdt82Nk3YzjIxmpaKBJ2PLHVkdkdSrKcEEYINJXU+JdCladr6yQybz+8iReQfUAdc9/fn6ctWydz2KdRTjdBRRW9" +
                "4f0KW7nS5ukKWyEMAy/63uOD/D79/wCQ3Yc5qCuzqNEtmtNHtoXzuCbiCMEEnOMe2cVeoorE8eTu2wooooEFU7vS7C9Ja5tY3YnJ" +
                "YDax4xyRzVyigabWqKNro2m2j74bSMNkEFssQR0xnOPwq9RRQDk3uwooooEf/9k="
    }
}
