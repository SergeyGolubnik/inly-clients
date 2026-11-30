/*
 * ConsentGate.kt
 * Inly Android · Core · Утилиты
 *
 * Что делает: хранит текущую версию согласия на облачный ИИ и решает, можно ли начать платную сессию, зная
 * принятую версию.
 * Зачем: «сначала согласие» — требование закона о данных и политики Play; версия — одна с iOS
 * (ConsentGate.swift), потому что текст согласия общий.
 * Связи: ConsentState и сервис согласия в :services.
 */

package chat.inly.messenger.core.util

/** Версия согласия на облачный ИИ и правило старта по принятой версии. */
public object ConsentGate {
    /**
     * Текущая версия текста согласия. Поднимать при существенном изменении текста (получатель, срок хранения,
     * что отправляется) — приложение спросит снова. 3 — память разговоров (ADR-0016 iOS); 5 — общение: переводные
     * звонки, сообщения и чат Inly (как `ConsentGate.currentVersion` iOS 2.1, ADR-A49).
     */
    public const val CURRENT_VERSION: Int = 5

    /** Можно ли начать сессию при принятой версии [acceptedVersion]; `null` — версия ещё не известна. */
    public fun allowsStart(acceptedVersion: Int?): Boolean =
        acceptedVersion != null && acceptedVersion >= CURRENT_VERSION
}
