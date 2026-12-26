//
//  StorageKeysTests.swift
//  Inly · Тесты ядра
//
//  Что делает: фиксирует снимок всех ключей UserDefaults и Keychain — каждая константа `StorageKeys` равна своему
//  литералу, наборы ключей без дублей и совпадают со снимком целиком.
//  Зачем: ключи — данные на уже установленных устройствах; переименование константы «теряет» кошелёк (UUID
//  устройства), согласие и настройки. Тест падает при любой правке значения (ADR-0009, фаза 3 рефакторинга).
//  Связи: Shared/Core/Constants/StorageKeys.swift.
//

import XCTest
@testable import GlassesVoice

/// Снимок ключей постоянного хранения.
final class StorageKeysTests: XCTestCase {
    /// Ожидаемые ключи UserDefaults: литерал, записанный на устройствах пользователей (до рефакторинга, 24.09).
    private let defaultsSnapshot: [String: String] = [
        "liveMode": "live.mode",
        "liveKeyLocation": "live.keyLocation",
        "liveBackendURL": "live.backendURL",
        "clientConfig": "config.signed",
        "liveVoice": "live.voice",
        "liveInstructions": "live.instructions",
        "liveNotes": "live.notes",
        "translateUserLanguage": "translate.userLanguage",
        "translateOtherLanguage": "translate.otherLanguage",
        "translateSourceTranscript": "translate.sourceTranscript",
        "translateAudioMode": "translate.audioMode",
        "audioSensitivity": "audio.sensitivity",
        "appearance": "ui.appearance",
        "readingTextSize": "ui.reading.size",
        "readingContrast": "ui.reading.contrast",
        "readingBold": "ui.reading.bold",
        "reviewGoodSessions": "review.goodSessions",
        "reviewPurchased": "review.purchased",
        "reviewLastPromptedAt": "review.lastPromptedAt",
        "reviewPromptCount": "review.promptCount",
        "telemetryEnabled": "telemetryEnabled",
        "analyticsEnabledSince": "analytics.enabledSince.v1",
        "analyticsPurchaseTransactions": "analytics.storeKitTransactions.v1",
        "consentVersion": "consent.version",
        "onboardingSeen": "onboarding.seen",
        "deviceAdoptedFromPhone": "device.adoptedFromPhone",
        // v1.1 (25.09): возможности ассистента.
        "capabilitySearch": "capabilities.search",
        "capabilityLocation": "capabilities.location",
        "capabilityManualCity": "capabilities.manualCity",
        "capabilityNavigator": "capabilities.navigator",
        "capabilityMessenger": "capabilities.messenger",
        "capabilityContacts": "capabilities.contacts",
        "capabilityCalendar": "capabilities.calendar",
        "capabilityImageQuality": "capabilities.imageQuality",
        "assistantLastPlace": "assistant.lastPlace",
        "assistantContactAliases": "assistant.contactAliases",
        "assistantContactMessengers": "assistant.contactMessengers",
        "assistantMemory": "assistant.memory",
        "assistantMemoryEnabled": "assistant.memoryEnabled",
        "lastTab": "app.lastTab",
        "displayName": "communication.displayName",
        "contactLabels": "communication.contactLabels",
        "callMyLanguage": "communication.myLanguage",
        "callPeerLanguage": "communication.peerLanguage",
        "callPreviewName": "communication.previewName",
        "communicationVisited": "communication.visited",
        "communicationBannerDismissed": "communication.bannerDismissed",
        "callOriginalVoiceGain": "communication.originalVoiceGain",
        "callStartsOnSpeaker": "communication.startsOnSpeaker",
        "callSpokenHint": "communication.spokenHint",
        "callTranslateByDefault": "communication.callTranslate",
        "autoDownloadPhotos": "communication.autoDownload.photos",
        "autoDownloadVideos": "communication.autoDownload.videos",
        "autoDownloadDocuments": "communication.autoDownload.documents",
        "callKitServer": "communication.callKitServer",
        "callStorefront": "communication.storefront",
        "debugCallAutoAnswer": "debug.callAutoAnswer",
        "debugCallAutoAnswerUntil": "debug.callAutoAnswerUntil",
        "chatSimpleMode": "communication.chatSimpleMode", "chatFavorites": "communication.chatFavorites",
        "calendarReminders": "communication.calendarReminders",
        "chatPinned": "communication.chatPinned",
        "chatArchived": "communication.chatArchived",
        "chatAutoTranslate": "communication.chatAutoTranslate",
        "chatPinnedMessage": "communication.chatPinnedMessage",
        "hiddenCalls": "communication.hiddenCalls",
        "callJournal": "communication.callJournal",
        "backupOff": "backup.off",
        "backupLastAt": "backup.lastAt",
        "backupMedia": "backup.media",
        "backupVideo": "backup.video",
    ]

    /// Ожидаемые имена записей Keychain (сервис `chat.inly.messenger`).
    private let keychainSnapshot: [String: String] = [
        "deviceId": "device.id",
        "deviceKey": "device.key",
        "deviceToken": "device.token",
        "appToken": "live.appToken",
        "openAIKey": "live.openAIKey",
        "backupKey": "backup.mbk",
        "backupPhraseWrap": "backup.phraseWrap",
        "backupAutoKey": "backup.autoKey", "autoRecoveryId": "recovery.auto.id",
        "autoRecoveryOwner": "recovery.auto.owner", "autoRecoveryPending": "recovery.auto.pending",
    ]

    /// Каждая константа UserDefaults равна литералу из снимка.
    func testDefaultsKeysMatchSnapshot() {
        typealias K = StorageKeys.Defaults
        // Константа → имя в снимке; пропуск любой константы ловит сравнение наборов ниже.
        let actual: [String: String] = [
            "liveMode": K.liveMode, "liveKeyLocation": K.liveKeyLocation, "liveBackendURL": K.liveBackendURL, "clientConfig": K.clientConfig,
            "liveVoice": K.liveVoice, "liveInstructions": K.liveInstructions, "liveNotes": K.liveNotes,
            "translateUserLanguage": K.translateUserLanguage, "translateOtherLanguage": K.translateOtherLanguage,
            "translateSourceTranscript": K.translateSourceTranscript, "translateAudioMode": K.translateAudioMode,
            "audioSensitivity": K.audioSensitivity, "appearance": K.appearance, "readingTextSize": K.readingTextSize,
            "readingContrast": K.readingContrast, "readingBold": K.readingBold, "reviewGoodSessions": K.reviewGoodSessions,
            "reviewPurchased": K.reviewPurchased, "reviewLastPromptedAt": K.reviewLastPromptedAt,
            "reviewPromptCount": K.reviewPromptCount, "telemetryEnabled": K.telemetryEnabled,
            "analyticsEnabledSince": K.analyticsEnabledSince,
            "analyticsPurchaseTransactions": K.analyticsPurchaseTransactions,
            "consentVersion": K.consentVersion, "onboardingSeen": K.onboardingSeen,
            "deviceAdoptedFromPhone": K.deviceAdoptedFromPhone,
            "capabilitySearch": K.capabilitySearch, "capabilityLocation": K.capabilityLocation,
            "capabilityManualCity": K.capabilityManualCity, "capabilityNavigator": K.capabilityNavigator,
            "capabilityMessenger": K.capabilityMessenger, "capabilityContacts": K.capabilityContacts,
            "capabilityCalendar": K.capabilityCalendar, "capabilityImageQuality": K.capabilityImageQuality,
            "assistantLastPlace": K.assistantLastPlace,
            "assistantContactAliases": K.assistantContactAliases, "assistantContactMessengers": K.assistantContactMessengers,
            "assistantMemory": K.assistantMemory, "assistantMemoryEnabled": K.assistantMemoryEnabled,
            "lastTab": K.lastTab, "displayName": K.displayName, "contactLabels": K.contactLabels,
            "callMyLanguage": K.callMyLanguage, "callPeerLanguage": K.callPeerLanguage, "callPreviewName": K.callPreviewName,
            "communicationVisited": K.communicationVisited, "communicationBannerDismissed": K.communicationBannerDismissed,
            "callOriginalVoiceGain": K.callOriginalVoiceGain,
            "callStartsOnSpeaker": K.callStartsOnSpeaker,
            "callSpokenHint": K.callSpokenHint,
            "callTranslateByDefault": K.callTranslateByDefault,
            "autoDownloadPhotos": K.autoDownloadPhotos, "autoDownloadVideos": K.autoDownloadVideos,
            "autoDownloadDocuments": K.autoDownloadDocuments,
            "callKitServer": K.callKitServer,
            "callStorefront": K.callStorefront,
            "debugCallAutoAnswer": K.debugCallAutoAnswer,
            "debugCallAutoAnswerUntil": K.debugCallAutoAnswerUntil,
            "chatSimpleMode": K.chatSimpleMode, "chatFavorites": K.chatFavorites, "calendarReminders": K.calendarReminders,
            "chatPinned": K.chatPinned, "chatArchived": K.chatArchived, "chatAutoTranslate": K.chatAutoTranslate,
            "chatPinnedMessage": K.chatPinnedMessage, "hiddenCalls": K.hiddenCalls, "callJournal": K.callJournal,
            "backupOff": K.backupOff, "backupLastAt": K.backupLastAt, "backupMedia": K.backupMedia, "backupVideo": K.backupVideo,
        ]
        XCTAssertEqual(actual, defaultsSnapshot)
        XCTAssertEqual(Set(K.all), Set(defaultsSnapshot.values), "StorageKeys.Defaults.all covers exactly the snapshot")
    }

    /// Сервис и имена записей Keychain равны литералам из снимка.
    func testKeychainKeysMatchSnapshot() {
        typealias K = StorageKeys.Keychain
        XCTAssertEqual(K.service, "chat.inly.messenger")
        // Константа → имя в снимке.
        let actual: [String: String] = [
            "deviceId": K.deviceId, "deviceKey": K.deviceKey, "deviceToken": K.deviceToken,
            "appToken": K.appToken, "openAIKey": K.openAIKey,
            "backupKey": K.backupKey, "backupPhraseWrap": K.backupPhraseWrap,
            "backupAutoKey": K.backupAutoKey, "autoRecoveryId": K.autoRecoveryId,
            "autoRecoveryOwner": K.autoRecoveryOwner, "autoRecoveryPending": K.autoRecoveryPending,
        ]
        XCTAssertEqual(actual, keychainSnapshot)
        XCTAssertEqual(Set(K.allAccounts), Set(keychainSnapshot.values), "StorageKeys.Keychain.allAccounts covers exactly the snapshot")
    }

    /// В наборах ключей нет дублей: два значения под одним ключом затёрли бы друг друга.
    func testKeysAreUnique() {
        XCTAssertEqual(Set(StorageKeys.Defaults.all).count, StorageKeys.Defaults.all.count, "duplicate UserDefaults key")
        XCTAssertEqual(Set(StorageKeys.Keychain.allAccounts).count, StorageKeys.Keychain.allAccounts.count, "duplicate Keychain account")
    }

    /// Адреса, бренд и значения приглашений совпадают с прежними литералами.
    func testLinksBrandAndAnalyticsMatchSnapshot() {
        XCTAssertEqual(AppLinks.privacy.absoluteString, "https://inly.chat/privacy")
        XCTAssertEqual(AppLinks.terms.absoluteString, "https://www.apple.com/legal/internet-services/itunes/dev/stdeula/")
        XCTAssertEqual(AppLinks.writeReview.absoluteString, "https://apps.apple.com/app/id6812529125?action=write-review")
        XCTAssertEqual(AppLinks.defaultBackendAddress, "https://inly.chat")
        XCTAssertEqual(Brand.appName, "Inly")
        XCTAssertEqual(CommunicationService.RedeemVia.manualCode.rawValue, "manual_code")
    }
}
