/*
 * StickerBackend.kt
 * Inly Android · Services · Стикеры
 *
 * Что делает: каталог наборов `GET /v1/stickers` и набор целиком `GET /v1/stickers/{pack}/{v}.zip` (C-0072, ADR-079).
 * Зачем: набор, которого нет в приложении, приходит с сервера только целиком — сервер не видит, какой стикер открыт.
 * Связи: StickerService; шлюз с токеном — AuthorizedGateway; протокол — e2e.md § «Стикеры», openapi `stickers`.
 */

package chat.inly.messenger.services.stickers

import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call
import kotlinx.serialization.Serializable
import java.net.HttpURLConnection
import java.util.Base64

/** Сервер наборов стикеров. */
internal interface StickerBackend {
    /** Каталог наборов. */
    suspend fun catalog(): BackendResult<List<StickerPackInfoDto>>

    /** Архив набора [pack] версии [v]; `404` — `null`. */
    suspend fun pack(pack: String, v: Int): BackendResult<ByteArray?>
}

/**
 * Набор в каталоге (`StickerPackInfo`).
 *
 * @property id id набора.
 * @property v версия.
 * @property title название по языкам.
 * @property cover id стикера-обложки.
 * @property count стикеров в наборе.
 * @property size размер zip в байтах.
 */
@Serializable
internal data class StickerPackInfoDto(
    val id: String,
    val v: Int,
    val title: Map<String, String> = emptyMap(),
    val cover: String,
    val count: Int,
    val size: Long,
)

/** Ответ каталога `{packs}`. */
@Serializable
internal data class StickerCatalogDto(val packs: List<StickerPackInfoDto> = emptyList())

/** HTTP-реализация через шлюз с токеном устройства. */
internal class HttpStickerBackend(private val gateway: AuthorizedGateway) : StickerBackend {
    override suspend fun catalog(): BackendResult<List<StickerPackInfoDto>> =
        gateway.call(GET, PATH, null, StickerCatalogDto.serializer()).map { it.packs }

    override suspend fun pack(pack: String, v: Int): BackendResult<ByteArray?> =
        when (val reply = gateway.send(GET, "$PATH/$pack/$v.zip", null, binary = true)) {
            is BackendResult.Success -> runCatching { Base64.getDecoder().decode(reply.value) }
                .fold({ BackendResult.Success(it) }, { BackendResult.Failure(BackendError.Malformed) })
            is BackendResult.Failure ->
                if ((reply.error as? BackendError.Http)?.status == HttpURLConnection.HTTP_NOT_FOUND) {
                    BackendResult.Success(null)
                } else {
                    reply
                }
        }

    /** Пути и методы. */
    private companion object {
        const val GET = "GET"
        const val PATH = "/v1/stickers"
    }
}
