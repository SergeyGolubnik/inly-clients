/*
 * CallDefaults.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: значение языка звонка без выбора пользователя — «я говорю» из последнего выбора или из языка интерфейса.
 * Зачем: лист набора и звонок голосом «через Сову» должны решать одинаково: один источник правил.
 * Связи: пользуется CallSetupViewModel (:features). Аналог на iOS — CallDefaults.swift.
 */

package chat.inly.messenger.services.call

/** Правила параметров звонка по умолчанию. */
public object CallDefaults {
    /** «Я говорю»: последний выбор [saved] или язык интерфейса [interfaceLanguage]. */
    public fun myLanguage(saved: String?, interfaceLanguage: String): String = saved ?: interfaceLanguage
}
