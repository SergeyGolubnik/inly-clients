//
//  DeviceRemoteRunner.swift
//  Inly · UI-тесты
//
//  Что делает: исполняет одну команду пульта (JSON `{"op": …}`) и возвращает ответ JSON: запуск/активация/выгрузка
//  приложения, нажатие по идентификатору, подписи или точке, ожидание элемента, ввод текста, свайп, долгое нажатие,
//  кнопки устройства, открытие ссылки, сброс разрешения микрофона, снимок экрана (PNG base64) и дерево элементов.
//  Зачем: «пульт» приёмки на iPhone (владелец 12.10) — список команд описан в Scripts/device-remote.mjs.
//  Связи: DeviceRemoteTests.swift, DeviceRemoteServer.swift.
//  Осторожно: элемент ищется во всём дереве приложения (`descendants(.any)`); нет элемента — ответ `ok: false`,
//  а не падение теста.
//

import XCTest

/// Исполнитель команд пульта.
@MainActor
enum DeviceRemoteRunner {
    /// Исполняет команду; второе значение — «остановить пульт».
    static func run(_ body: Data) -> (Data, Bool) {
        guard let command = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any],
              let op = command["op"] as? String else { return (reply(["ok": false, "error": "bad json"]), false) }
        var answer = perform(op, command, app: application(command["bundle"] as? String))
        answer["rid"] = command["rid"] ?? NSNull()
        answer["op"] = op
        return (reply(answer), op == "stop")
    }

    /// Сама команда.
    private static func perform(_ op: String, _ command: [String: Any], app: XCUIApplication) -> [String: Any] {
        let timeout = command["timeout"] as? Double ?? 5
        switch op {
        case "ping", "stop":
            return ["ok": true]
        case "launch":
            app.launchArguments = command["args"] as? [String] ?? []
            app.launchEnvironment = command["env"] as? [String: String] ?? [:]
            app.launch()
            return ["ok": true, "state": app.state.rawValue]
        case "activate":
            app.activate()
            return ["ok": true, "state": app.state.rawValue]
        case "terminate":
            app.terminate()
            return ["ok": true]
        case "state":
            return ["ok": true, "state": app.state.rawValue]
        case "tap", "wait", "long", "exists", "value":
            return element(op, command, app: app, timeout: timeout)
        case "point":
            let x = command["x"] as? Double ?? 0, y = command["y"] as? Double ?? 0
            app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: x, dy: y)).tap()
            return ["ok": true]
        case "hold", "drag":
            // hold: удержание в точке {x,y,seconds}; drag: удержать и потянуть в {x2,y2} (замок записи, C-0054).
            let origin = app.coordinate(withNormalizedOffset: .zero)
            let start = origin.withOffset(CGVector(dx: command["x"] as? Double ?? 0, dy: command["y"] as? Double ?? 0))
            let seconds = command["seconds"] as? Double ?? 1.5
            if op == "hold" { start.press(forDuration: seconds); return ["ok": true] }
            let end = origin.withOffset(CGVector(dx: command["x2"] as? Double ?? 0, dy: command["y2"] as? Double ?? 0))
            start.press(forDuration: seconds, thenDragTo: end)
            return ["ok": true]
        case "type":
            app.typeText(command["text"] as? String ?? "")
            return ["ok": true]
        case "swipe":
            swipe(app, command["dir"] as? String ?? "up")
            return ["ok": true]
        case "press":
            return press(command["button"] as? String ?? "home")
        case "open":
            guard let url = URL(string: command["url"] as? String ?? "") else { return ["ok": false, "error": "bad url"] }
            XCUIDevice.shared.system.open(url)
            return ["ok": true]
        case "resetMic":
            app.resetAuthorizationStatus(for: .microphone)
            return ["ok": true]
        case "tree":
            return ["ok": true, "tree": app.debugDescription]
        case "shot":
            let shot = XCUIScreen.main.screenshot()
            return ["ok": true, "png": shot.pngRepresentation.base64EncodedString(),
                    "width": shot.image.size.width, "height": shot.image.size.height]
        default:
            return ["ok": false, "error": "unknown op \(op)"]
        }
    }

    /// Команды над одним элементом: найти, дождаться и нажать / подержать / прочитать.
    private static func element(_ op: String, _ command: [String: Any], app: XCUIApplication,
                                timeout: Double) -> [String: Any] {
        guard let element = find(command, in: app) else { return ["ok": false, "error": "no selector"] }
        guard element.waitForExistence(timeout: timeout) else { return ["ok": false, "error": "not found"] }
        let found: [String: Any] = ["label": element.label, "id": element.identifier,
                                    "frame": NSCoder.string(for: element.frame)]
        switch op {
        case "tap":
            if element.isHittable { element.tap() } else {
                element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
            }
        case "long":
            element.press(forDuration: command["seconds"] as? Double ?? 1.5)
        case "value":
            return found.merging(["ok": true, "value": String(describing: element.value ?? "")]) { $1 }
        default:
            break
        }
        return found.merging(["ok": true]) { $1 }
    }

    /// Элемент по `id` (идентификатор), `label` (точная подпись) или `contains` (часть подписи), `index` — n-й.
    private static func find(_ command: [String: Any], in app: XCUIApplication) -> XCUIElement? {
        let query = app.descendants(matching: .any)
        let index = command["index"] as? Int ?? 0
        if let id = command["id"] as? String {
            return query.matching(NSPredicate(format: "identifier == %@", id)).element(boundBy: index)
        }
        if let label = command["label"] as? String {
            return query.matching(NSPredicate(format: "label == %@", label)).element(boundBy: index)
        }
        if let part = command["contains"] as? String {
            return query.matching(NSPredicate(format: "label CONTAINS[c] %@", part)).element(boundBy: index)
        }
        return nil
    }

    /// Приложение по короткому имени или идентификатору пакета; пусто — Inly.
    private static func application(_ name: String?) -> XCUIApplication {
        switch name {
        case nil, "", "app": return XCUIApplication()
        case "springboard": return XCUIApplication(bundleIdentifier: "com.apple.springboard")
        case "settings": return XCUIApplication(bundleIdentifier: "com.apple.Preferences")
        case "safari": return XCUIApplication(bundleIdentifier: "com.apple.mobilesafari")
        case "phone": return XCUIApplication(bundleIdentifier: "com.apple.mobilephone")
        case "facetime": return XCUIApplication(bundleIdentifier: "com.apple.facetime")
        case let bundle?: return XCUIApplication(bundleIdentifier: bundle)
        }
    }

    /// Свайп по всему экрану приложения.
    private static func swipe(_ app: XCUIApplication, _ direction: String) {
        switch direction {
        case "down": app.swipeDown()
        case "left": app.swipeLeft()
        case "right": app.swipeRight()
        default: app.swipeUp()
        }
    }

    /// Кнопка устройства: «Домой» или громкость.
    private static func press(_ button: String) -> [String: Any] {
        switch button {
        #if !targetEnvironment(simulator)
        // Кнопок громкости в симуляторе нет — только на iPhone.
        case "volumeUp": XCUIDevice.shared.press(.volumeUp)
        case "volumeDown": XCUIDevice.shared.press(.volumeDown)
        #endif
        default: XCUIDevice.shared.press(.home)
        }
        return ["ok": true]
    }

    /// Ответ JSON.
    private static func reply(_ object: [String: Any]) -> Data {
        (try? JSONSerialization.data(withJSONObject: object)) ?? Data(#"{"ok":false}"#.utf8)
    }
}
