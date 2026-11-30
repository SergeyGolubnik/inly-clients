//
//  CallDefaults.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: правила параметров звонка без выбора пользователя — язык звонящего.
//  Зачем: лист набора (план «Общение» §5) решает так же, как раньше: один источник правил вместо копии в каждом месте.
//  Связи: CallSetupViewModel (лист набора); CallDefaultsTests.
//

import Foundation

/// Правила параметров звонка по умолчанию.
enum CallDefaults {
    /// «Я говорю»: последний выбор или язык интерфейса `interface`.
    static func myLanguage(saved: String?, interface: String) -> String {
        saved ?? interface
    }
}
