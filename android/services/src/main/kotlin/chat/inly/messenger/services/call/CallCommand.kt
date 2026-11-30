/*
 * CallCommand.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: намерение приложения в сокет реле (GlassesVoice `backend/API.md` «Реле»): ответить, отклонить,
 * положить, удержание, микрофон, субтитр.
 * Зачем: одна сериализация для движка и тестов (снимок JSON команд); повторяемые команды (`hangup`, `decline`)
 * дублирует HTTP.
 * Связи: отправляет CallSignalClient; создаёт LiveCallEngine. Аналог на iOS — CallCommand.swift.
 */

package chat.inly.messenger.services.call

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Команда серверу через реле. */
internal sealed interface CallCommand {
    /** JSON-текст команды для текстового кадра. */
    val text: String

    /** Ответить (вызываемый). */
    data object Answer : CallCommand {
        /** JSON-текст команды. */
        override val text: String = simple("answer")
    }

    /** Отклонить до ответа. */
    data object Decline : CallCommand {
        /** JSON-текст команды. */
        override val text: String = simple("decline")
    }

    /** Положить трубку. */
    data object Hangup : CallCommand {
        /** JSON-текст команды. */
        override val text: String = simple("hangup")
    }

    /**
     * Удержание (входящий сотовый) или снятие.
     *
     * @property on на удержании.
     */
    data class Hold(val on: Boolean) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = simple(if (on) "hold" else "resume")
    }

    /**
     * Микрофон выключен или включён.
     *
     * @property on микрофон выключен.
     */
    data class Mute(val on: Boolean) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = buildJsonObject {
            put("type", "mute")
            put("on", on)
        }.toString()
    }

    /**
     * Субтитр моего перевода собеседнику (его экран показывает перевод нашей речи).
     *
     * @property dir `out` — моя речь для собеседника, `in` — его речь для меня.
     * @property line текст строки.
     * @property final строка закончена.
     * @property lang язык текста.
     */
    data class Subtitle(val dir: String, val line: String, val final: Boolean, val lang: String?) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = buildJsonObject {
            put("type", "subtitle")
            put("dir", dir)
            put("text", line)
            put("final", final)
            lang?.let { put("lang", it) }
        }.toString()
    }

    /**
     * Моя камера включена или выключена; звонящий называет транспорт видео.
     *
     * @property on камера включена.
     * @property transport `webrtc` или `relay`; `null` — не называть (вызываемый).
     */
    data class Video(val on: Boolean, val transport: String?) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = buildJsonObject {
            put("type", "video")
            put("on", on)
            transport?.let { put("transport", it) }
        }.toString()
    }

    /**
     * Предложение WebRTC (только звонящий).
     *
     * @property sdp описание сессии.
     */
    data class SdpOffer(val sdp: String) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = buildJsonObject {
            put("type", "sdp_offer")
            put("sdp", sdp)
        }.toString()
    }

    /**
     * Ответ WebRTC (только вызываемый).
     *
     * @property sdp описание сессии.
     */
    data class SdpAnswer(val sdp: String) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = buildJsonObject {
            put("type", "sdp_answer")
            put("sdp", sdp)
        }.toString()
    }

    /**
     * Свой кандидат ICE собеседнику (trickle).
     *
     * @property candidate строка кандидата.
     * @property mid идентификатор медиа-секции.
     * @property index номер медиа-секции.
     */
    data class Ice(val candidate: String, val mid: String?, val index: Int) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = buildJsonObject {
            put("type", "ice")
            put("candidate", candidate)
            mid?.let { put("mid", it) }
            put("index", index)
        }.toString()
    }

    /** Просьба прислать ключевой кадр (видео через реле). */
    data object Keyframe : CallCommand {
        /** JSON-текст команды. */
        override val text: String = simple("keyframe")
    }

    /**
     * Путь видео для статистики сервера (собеседнику не пересылается).
     *
     * @property path `p2p`, `turn`, `turn-cloudflare`, `turn-coturn` или `relay`.
     */
    data class VideoPath(val path: String) : CallCommand {
        /** JSON-текст команды. */
        override val text: String get() = buildJsonObject {
            put("type", "video_path")
            put("path", path)
        }.toString()
    }

    /** Общие значения команд. */
    companion object {
        /** Команда из одного поля `type`. */
        internal fun simple(type: String): String = buildJsonObject { put("type", type) }.toString()
    }
}
