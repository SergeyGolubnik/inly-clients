/*
 * YuvPlane.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: одна плоскость YUV_420_888: байты, шаг строки и шаг пикселя.
 * Зачем: у камеры и кодека свои шаги; копирование идёт по строкам (I420Frames).
 * Связи: создают CameraXFrameSource и кодеки реле; читает I420Frames.
 */

package chat.inly.messenger.services.call.video.webrtc

import java.nio.ByteBuffer

/**
 * Одна плоскость YUV_420_888.
 *
 * @property buffer байты плоскости.
 * @property rowStride шаг строки, байт.
 * @property pixelStride шаг пикселя, байт (1 — плотная, 2 — перемежающаяся NV12/NV21).
 */
internal class YuvPlane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int)
