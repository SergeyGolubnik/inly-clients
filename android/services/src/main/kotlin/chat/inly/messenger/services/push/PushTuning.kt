/*
 * PushTuning.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: хранит числа пушей: версия текста согласия, пауза до второго показа листа, досылка профиля, срок выдачи
 * токена и сколько языков уходит на сервер.
 * Зачем: те же значения, что на iOS (PushService.swift) и на сервере (`CONSENT_VERSION` в `backend/lib/push.mjs`).
 * Версию согласия поднимать при существенной правке текста листа — вместе с сервером и iOS.
 * Связи: StoredPushService, PushProfile и их тесты.
 */

package chat.inly.messenger.services.push

/** Числа пушей. */
internal object PushTuning {
    /** Версия текста согласия на советы и новости. */
    const val CONSENT_VERSION = 1

    /** Через сколько после первого «Не сейчас» лист показывается второй (и последний) раз, с. */
    const val SECOND_PROMPT_DELAY_SECONDS = 3 * 86_400L

    /** Раз в сколько профиль уходит на сервер без изменений (сервер видит, что устройство живо), с. */
    const val RESYNC_INTERVAL_SECONDS = 86_400L

    /** Сколько ждать адрес FCM (Firebase Installation ID), мс: без Google Play services задача может не завершиться. */
    const val TOKEN_TIMEOUT_MILLIS = 15_000L

    /** Сколько языков устройства уходит на сервер (как на iOS и в `upsertProfile`). */
    const val LANGUAGES_LIMIT = 5
}
