/*
 * VideoCallContext.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: связывает видеосессию со звонком — роль, отправка команд сигналинга, ICE-серверы, «камера включилась».
 * Зачем: сессия не знает про движок и сокет; в тестах вместо них лямбды.
 * Связи: создаёт CallEngineVideo; читает VideoCallSession; аналог на iOS — CallVideoContext.swift.
 */

package chat.inly.messenger.services.call.video

import chat.inly.messenger.services.call.CallCommand

/**
 * Связь видеосессии со звонком.
 *
 * @property isCaller этот телефон — звонящий (предложение делает он).
 * @property send команда сигналинга.
 * @property iceServers ICE-серверы звонка; `null` — сервер не отдал (останется публичный STUN).
 * @property cameraStarted моя камера включилась: звонок переводит звук на динамик.
 * @property mediaFailed WebRTC не соединился: голоса нет, звонок завершается.
 */
internal class VideoCallContext(
    val isCaller: Boolean,
    val send: (CallCommand) -> Unit,
    val iceServers: suspend () -> VideoIceConfig?,
    val cameraStarted: () -> Unit,
    val mediaFailed: () -> Unit = {},
)
