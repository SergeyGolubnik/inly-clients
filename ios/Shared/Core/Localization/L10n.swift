//
//  L10n.swift
//  SovaAI · Локализация
//
//  Что делает: типизированный доступ ко всем строкам интерфейса — свойство или функция на каждый ключ.
//  Зачем: строки UI только через L10n (ADR-0009): опечатка в ключе — ошибка компиляции, а не сырой ключ на экране.
//  Связи: СГЕНЕРИРОВАНО Scripts/l10n-generate.py из Shared/Resources/Localization/en.lproj — руками не править;
//         значения отдаёт Localizer (текущий язык с откатом на английский).
//

import Foundation

/// Все строки интерфейса SovaAI; вложенный раздел = первый сегмент ключа (`live.button.start` → `L10n.Live.buttonStart`).
enum L10n {
    /// Все ключи таблицы `Localizable.strings` — тест сверяет их с файлами каждого языка.
    static let allKeys: [String] = [
        "audio.port.builtInMic",
        "audio.port.builtInReceiver",
        "audio.port.builtInSpeaker",
        "audio.port.headphones",
        "audio.port.headsetMic",
        "backend.error.badResponse",
        "backend.error.deviceNotRecognized",
        "backend.error.http",
        "backend.error.unauthorizedDebug",
        "backend.error.unreachable",
        "common.action.cancel",
        "common.action.clear",
        "common.action.close",
        "common.action.delete",
        "common.action.done",
        "common.action.next",
        "common.error.noInternet",
        "common.link.privacy",
        "common.screen.settings",
        "demo.chat.peerLine1",
        "demo.chat.myLine1",
        "demo.chat.peerLine2",
        "onboarding.action.skip",
        "onboarding.action.start",
        "onboarding.invite.text",
        "onboarding.invite.title",
        "onboarding.people.text",
        "onboarding.people.title",
        "onboarding.privacy.text",
        "onboarding.privacy.title",
        "onboarding.video.text",
        "onboarding.video.title",
        "paywall.error.unavailable",
        "realtime.error.unknown",
        "settings.appearance.dark.title",
        "settings.appearance.header",
        "settings.appearance.light.title",
        "settings.appearance.picker",
        "settings.appearance.system.title",
        "settings.reading.size",
        "settings.reading.sizeSystem",
        "settings.reading.sizeLarge",
        "settings.reading.sizeHuge",
        "settings.reading.contrast",
        "settings.reading.contrastHint",
        "settings.reading.bold",
        "settings.reading.sample",
        "settings.linkPreviews",
        "settings.linkPreviews.hint",
        "settings.storage.title",
        "settings.storage.autoDownload",
        "settings.storage.photos",
        "settings.storage.videos",
        "settings.storage.documents",
        "settings.storage.always",
        "settings.storage.wifi",
        "settings.storage.never",
        "settings.storage.footer",
        "settings.storage.used",
        "settings.storage.clear",
        "settings.storage.clearConfirm",
        "settings.backend.appToken.footer",
        "settings.backend.appToken.header",
        "settings.backend.appToken.placeholder",
        "settings.backend.url.footer",
        "settings.backend.url.header",
        "settings.backend.url.invalid",
        "settings.backend.url.placeholder",
        "settings.data.delete",
        "settings.data.deleteConfirm.message",
        "settings.data.deleteConfirm.title",
        "settings.data.deleteFailed",
        "settings.data.deleted",
        "settings.data.deleting",
        "settings.data.footer",
        "settings.data.header",
        "settings.data.unconfirmed",
        "settings.data.afterDeletion",
        "settings.help.header",
        "settings.help.onboarding",
        "settings.help.rateApp",
        "settings.privacy.policyLink",
        "settings.state.configured",
        "settings.state.notConfigured",
        "settings.state.title",
        "push.consent.navigation",
        "push.consent.title",
        "push.consent.point.actions",
        "push.consent.point.tips",
        "push.consent.point.news",
        "push.consent.footer",
        "push.consent.action.allow",
        "push.consent.action.later",
        "settings.notifications.header",
        "settings.profile.header",
        "settings.calls.header",
        "settings.messages.header",
        "settings.notifications.tips",
        "settings.notifications.footer",
        "settings.notifications.footerDenied",
        "settings.notifications.openSystemSettings",
        "settings.notifications.enable",
        "linkedDevices.title",
        "linkedDevices.thisPhone",
        "linkedDevices.computer",
        "linkedDevices.platformAndroid",
        "linkedDevices.platformIos",
        "linkedDevices.linkedAt",
        "linkedDevices.lastSeen",
        "linkedDevices.unlink",
        "linkedDevices.unlinkConfirmTitle",
        "linkedDevices.unlinkConfirm",
        "linkedDevices.link",
        "linkedDevices.footer",
        "linkedDevices.scanHint",
        "linkedDevices.errorCodeExpired",
        "linkedDevices.errorTooMany",
        "linkedDevices.cameraDenied",
        "linkedDevices.openSettings",
        "communication.tabTitle",
        "communication.empty.title",
        "communication.empty.subtitle",
        "communication.chat.empty",
        "communication.chat.callOutgoing",
        "communication.chat.callIncoming",
        "communication.chat.info",
        "communication.chat.callLabel",
        "communication.search.prompt",
        "communication.settings.startOnSpeaker",
        "communication.settings.startOnSpeakerFooter",
        "communication.action.callByLink",
        "communication.action.addContact",
        "communication.section.contacts",
        "communication.section.messages",
        "communication.contact.unnamed",
        "communication.contact.seenRecently",
        "communication.contact.seenLongAgo",
        "communication.contact.deleted",
        "communication.contact.blocked",
        "communication.recent.outgoingLink",
        "communication.recent.outgoing",
        "communication.recent.incoming",
        "communication.recent.notAnswered",
        "communication.recent.detail",
        "communication.unavailable",
        "communication.loadFailed",
        "communication.action.retry",
        "communication.readiness.unreachable",
        "communication.phoneContacts.save",
        "communication.phoneContacts.new",
        "communication.phoneContacts.existing",
        "communication.phoneContacts.unlink",
        "communication.phoneContacts.denied",
        "communication.phoneContacts.failed",
        "call.setup.titleLink",
        "call.setup.titleContact",
        "call.setup.previewName",
        "call.setup.sendLink",
        "call.setup.call",
        "call.mic.denied",
        "call.mic.openSettings",
        "call.state.connecting",
        "call.state.ringing",
        "call.state.reconnecting",
        "call.state.peerOnHold",
        "call.waiting.title",
        "call.waiting.subtitle",
        "call.waiting.qrLabel",
        "call.waiting.shareAgain",
        "call.warning.endsSoon",
        "call.warning.balance",
        "call.control.mute",
        "call.control.end",
        "call.control.video",
        "call.video.flipCamera",
        "call.video.connecting",
        "call.video.cameraDenied",
        "call.video.openSettings",
        "call.setup.videoCall",
        "communication.chat.videoLabel",
        "call.control.audio",
        "call.control.minimize",
        "call.route.menuTitle",
        "call.route.phone",
        "call.route.speaker",
        "call.route.wired",
        "call.miniBar.return",
        "call.state.onHold",
        "call.incoming.title",
        "call.incoming.videoTitle",
        "call.incoming.plain",
        "call.incoming.answer",
        "call.incoming.decline",
        "call.incoming.unknownName",
        "call.mic.deniedAnswer",
        "call.mic.deniedTitle",
        "call.subtitle.me",
        "call.subtitle.peer",
        "call.peer.guest",
        "call.ended.title",
        "call.ended.duration",
        "call.ended.noAnswer",
        "call.ended.busy",
        "call.ended.declined",
        "call.ended.unreachable",
        "call.ended.waitTimeout",
        "call.ended.lostConnection",
        "call.ended.maxDuration",
        "call.ended.balanceEmpty",
        "call.ended.serverShutdown",
        "call.ended.recall",
        "call.ended.recallLink",
        "call.ended.blockGuest",
        "call.failure.callsOff",
        "call.failure.balance",
        "call.failure.serverBusy",
        "call.failure.tooManyCalls",
        "call.failure.callerBusy",
        "call.failure.linkExpired",
        "call.failure.callEnded",
        "call.failure.network",
        "call.failure.generic",
        "groupCall.mic",
        "groupCall.camera",
        "groupCall.switchCamera",
        "groupCall.speaker",
        "groupCall.leave",
        "groupCall.connectingMember",
        "groupCall.full",
        "groupCall.failed",
        "groupCall.banner",
        "groupCall.join",
        "groupCall.chatCall",
        "groupCall.chatMissed",
        "groupCall.videoCallGroup",
        "invite.title",
        "invite.tab.myQR",
        "invite.tab.scan",
        "invite.myQR.hint",
        "invite.myQR.label",
        "invite.myQR.code",
        "invite.myQR.loading",
        "invite.shareLink",
        "invite.sendToContact",
        "invite.tiedToPhone",
        "invite.name.title",
        "invite.name.prompt",
        "invite.name.footnote",
        "invite.name.continue",
        "invite.scan.hint",
        "invite.scan.manualTitle",
        "invite.scan.add",
        "invite.scan.codePlaceholder",
        "invite.scan.cameraDenied",
        "invite.scan.invalid",
        "invite.error.own",
        "invite.error.expired",
        "invite.error.notFound",
        "invite.error.unreachable",
        "invite.share.callText",
        "invite.share.contactText",
        "invite.list.title",
        "invite.list.open",
        "invite.list.expires",
        "invite.list.personal",
        "invite.list.revoke",
        "invite.list.confirmTitle",
        "invite.list.confirmMessage",
        "invite.list.empty",
        "invite.list.retry",
        "contact.name.title",
        "contact.name.footnote",
        "contact.name.save",
        "contact.added",
        "contact.detail.call",
        "contact.detail.rename",
        "contact.detail.block",
        "contact.detail.unblock",
        "contact.detail.blockConfirm",
        "contact.detail.delete",
        "contact.blocked.title",
        "contact.blocked.empty",
        "contact.blocked.guest",
        "contact.blocked.guestDetail",
        "contact.media.title",
        "contact.media.empty",
        "incoming.loading",
        "incoming.failedTitle",
        "incoming.call.title",
        "incoming.call.titleNoName",
        "incoming.call.answer",
        "incoming.call.decline",
        "incoming.contact.title",
        "incoming.contact.titleNoName",
        "incoming.contact.add",
        "groups.create.title",
        "groups.create.choose",
        "groups.create.empty",
        "groups.create.name",
        "groups.create.nameHint",
        "groups.action.create",
        "groups.action.back",
        "groups.action.next",
        "groups.join.title",
        "groups.join.open",
        "groups.join.join",
        "groups.join.pending",
        "groups.join.loading",
        "groups.error.full",
        "groups.error.network",
        "groups.error.inviteInvalid",
        "groups.error.unavailable",
        "groups.error.other",
        "groups.info.title",
        "groups.info.members",
        "groups.info.mute",
        "groups.action.rename",
        "groups.action.addMembers",
        "groups.action.invite",
        "groups.action.shareInvite",
        "groups.action.revokeInvite",
        "groups.action.save",
        "groups.action.leave",
        "groups.action.delete",
        "groups.info.joinApproval",
        "groups.info.requests",
        "groups.info.reports",
        "groups.request.approve",
        "groups.request.decline",
        "groups.request.unknown",
        "groups.report.unreadable",
        "groups.report.delete",
        "groups.report.remove",
        "groups.report.dismiss",
        "groups.report.title",
        "groups.report.sent",
        "groups.reason.spam",
        "groups.reason.abuse",
        "groups.reason.other",
        "groups.member.me",
        "groups.member.unknown",
        "groups.member.actions",
        "groups.member.remove",
        "groups.role.owner",
        "groups.role.admin",
        "groups.role.makeAdmin",
        "groups.role.dismissAdmin",
        "groups.role.transfer",
        "groups.rename.title",
        "groups.rename.footnote",
        "groups.addMembers.title",
        "groups.addMembers.empty",
        "groups.confirm.leaveTitle",
        "groups.confirm.leaveMessage",
        "groups.confirm.deleteTitle",
        "groups.confirm.deleteMessage",
        "groups.confirm.transferTitle",
        "groups.confirm.transferMessage",
        "groups.confirm.removeTitle",
        "groups.confirm.removeMessage",
        "groups.error.ownerMustTransfer",
        "groups.error.notFound",
        "groups.error.forbidden",
        "groups.chat.left",
        "groups.chat.untitled",
        "groups.chat.empty",
        "web.call.title",
        "web.call.titleNoName",
        "web.call.plain",
        "web.call.keepScreenOn",
        "web.call.join",
        "web.call.connecting",
        "web.call.waiting",
        "web.call.active",
        "web.call.reconnecting",
        "web.call.peerAway",
        "web.call.yourTurn",
        "web.call.speaking",
        "web.call.mute",
        "web.call.unmute",
        "web.call.hangUp",
        "web.call.video",
        "web.call.videoFailed",
        "web.call.cameraDenied",
        "web.call.ended",
        "web.call.lost",
        "web.call.callAgain",
        "web.call.callAgainSent",
        "web.call.endingSoon",
        "web.call.linkExpired",
        "web.call.alreadyEnded",
        "web.call.busy",
        "web.call.unavailable",
        "web.call.micDenied",
        "web.call.micHowTo",
        "web.call.openInBrowser",
        "web.call.openInBrowserHint",
        "web.call.copyLink",
        "web.call.copied",
        "web.call.openSafari",
        "web.call.openChrome",
        "web.call.cta",
        "web.call.openInApp",
        "web.call.report",
        "web.call.reportSpam",
        "web.call.reportAbuse",
        "web.call.reportOther",
        "web.call.reportThanks",
        "web.call.subtitles",
        "web.call.originalVolume",
        "web.invite.title",
        "web.invite.titleNoName",
        "web.invite.code",
        "web.invite.copyCode",
        "web.invite.steps",
        "web.invite.used",
        "web.store.appStore",
        "web.store.googlePlay",
        "web.page.description",
        "push.call.incoming",
        "push.call.missed",
        "push.group_call.incoming",
        "push.group_call.missed",
        "push.call.linkOpened",
        "push.call.peerBack",
        "call.holdResume",
        "chat.you",
        "chat.empty",
        "chat.newMessages",
        "chat.day.today",
        "chat.day.yesterday",
        "chat.message.deleted",
        "chat.message.metaEdited",
        "chat.message.forwarded",
        "chat.message.unreadable",
        "chat.disappear.title",
        "chat.disappear.off",
        "chat.disappear.day",
        "chat.disappear.week",
        "chat.disappear.month",
        "chat.disappear.hint",
        "chat.disappear.onYou",
        "chat.disappear.offYou",
        "chat.disappear.onPeer",
        "chat.disappear.offPeer",
        "chat.disappear.onUnknown",
        "chat.disappear.offUnknown",
        "chat.message.vanished",
        "chat.status.sending",
        "chat.status.sent",
        "chat.status.delivered",
        "chat.status.read",
        "chat.status.failed",
        "chat.failure.retry",
        "chat.failure.blocked",
        "chat.failure.outdated",
        "chat.failure.deleted",
        "chat.failure.rejected",
        "chat.failure.tooLong",
        "chat.failure.tooMany",
        "chat.failure.off",
        "chat.action.failed",
        "chat.composer.placeholder",
        "chat.composer.send",
        "chat.composer.editing",
        "chat.composer.replyTo",
        "chat.composer.blocked",
        "chat.composer.peerDeleted",
        "chat.header.typing",
        "chat.header.online",
        "chat.header.lastSeen",
        "chat.linkPreview.dismiss",
        "chat.linkPreview.loading",
        "chat.linkPreview.open",
        "chat.videoNote.record",
        "chat.videoNote.switchToVideo",
        "chat.videoNote.switchToVoice",
        "chat.videoNote.flipCamera",
        "chat.videoNote.cameraDenied",
        "chat.videoNote.label",
        "chat.videoNote.play",
        "chat.videoNote.pause",
        "chat.menu.react",
        "chat.menu.reply",
        "chat.menu.forward",
        "chat.menu.copy",
        "chat.menu.edit",
        "chat.menu.retry",
        "chat.menu.delete",
        "chat.menu.report",
        "chat.menu.more",
        "chat.delete.title",
        "chat.delete.forMe",
        "chat.delete.forEveryone",
        "chat.forward.title",
        "chat.forward.empty",
        "chat.preview.you",
        "chat.preview.sticker",
        "chat.preview.draft",
        "call.control.chat",
        "call.control.chatUnread",
        "call.chat.title",
        "call.chat.empty",
        "call.chat.unavailable",
        "call.chat.ended",
        "call.chat.peerOffline",
        "call.chat.notSent",
        "push.message.new",
        "push.mention.new",
        "push.message.reply",
        "push.message.replySend",
        "push.message.replyPlaceholder",
        "web.call.chat.title",
        "web.call.chat.empty",
        "web.call.chat.placeholder",
        "web.call.chat.send",
        "web.call.chat.failed",
        "web.call.chat.peerOffline",
        "web.call.chat.rejected",
        "web.call.chat.tooLong",
        "web.call.chat.tooMany",
        "chat.list.pin",
        "chat.list.unpin",
        "chat.list.mute",
        "chat.list.unmute",
        "chat.list.archive",
        "chat.list.unarchive",
        "chat.list.delete",
        "chat.list.pinned",
        "chat.list.muted",
        "chat.list.archiveTitle",
        "chat.list.pinLimit",
        "chat.list.deleteTitle",
        "chat.list.deleteMessage",
        "chat.list.deleteConfirm",
        "chat.list.failed",
        "chat.search.action",
        "chat.search.prompt",
        "chat.search.empty",
        "communication.settings.privacy",
        "communication.settings.lastSeen",
        "communication.settings.lastSeenFooter",
        "communication.settings.readReceipts",
        "communication.settings.readReceiptsFooter",
        "communication.settings.privacyFailed",
        "chat.list.title",
        "chat.list.newChat",
        "communication.settings.photo",
        "communication.settings.photoChoose",
        "communication.settings.photoRemove",
        "communication.settings.photoFooter",
        "communication.settings.photoFailed",
        "chat.pinned.title",
        "chat.pinned.position",
        "chat.pinned.all",
        "chat.pinned.unpinAll",
        "chat.attach.menu",
        "chat.attach.photos",
        "chat.attach.camera",
        "chat.attach.document",
        "chat.attach.kindPhoto",
        "chat.attach.kindVideo",
        "chat.attach.kindVoice",
        "chat.attach.open",
        "chat.attach.download",
        "chat.attach.gone",
        "chat.attach.hd",
        "chat.attach.captionPrompt",
        "chat.attach.failureTooLarge",
        "chat.attach.failureType",
        "chat.attach.failureQuota",
        "chat.attach.failurePrepare",
        "chat.voice.record",
        "chat.voice.slideCancel",
        "chat.voice.lock",
        "chat.voice.micDenied",
        "chat.attach.cameraDenied",
        "chat.attach.openSettings",
        "chat.voice.busy",
        "chat.voice.play",
        "chat.voice.pause",
        "chat.voice.speed",
        "lock.title.enter",
        "lock.title.new",
        "lock.title.repeat",
        "lock.title.current",
        "lock.error.wrong",
        "lock.error.paused",
        "lock.error.mismatch",
        "lock.action.biometric",
        "lock.action.forgot",
        "lock.action.delete",
        "lock.forgot.message",
        "lock.biometric.reason",
        "settings.lock.header",
        "settings.lock.passcode",
        "settings.lock.biometric",
        "settings.lock.autoLock",
        "settings.lock.change",
        "settings.lock.footer",
        "settings.lock.timeout.immediate",
        "settings.lock.timeout.1m",
        "settings.lock.timeout.5m",
        "settings.lock.timeout.1h",
        "recovery.onboarding.restore",
        "recovery.settings.header",
        "recovery.settings.status.created",
        "recovery.settings.status.none",
        "recovery.settings.action.create",
        "recovery.settings.action.recreate",
        "recovery.settings.action.disable",
        "recovery.settings.footer",
        "recovery.settings.failed",
        "recovery.settings.disable.title",
        "recovery.settings.disable.message",
        "recovery.settings.disable.failed",
        "recovery.create.title",
        "recovery.create.intro.title",
        "recovery.create.intro.text",
        "recovery.create.words.title",
        "recovery.create.words.text",
        "recovery.create.check.title",
        "recovery.create.check.text",
        "recovery.create.check.placeholder",
        "recovery.create.check.error",
        "recovery.create.check.failed",
        "recovery.create.action.submit",
        "recovery.create.done.title",
        "recovery.create.done.text",
        "recovery.restore.title",
        "recovery.restore.intro",
        "recovery.restore.word",
        "recovery.restore.placeholder",
        "recovery.restore.action.restore",
        "recovery.restore.error.count",
        "recovery.restore.error.word",
        "recovery.restore.error.checksum",
        "recovery.restore.error.invalid",
        "recovery.restore.error.rateLimited",
        "recovery.restore.error.network",
        "recovery.restore.done.title",
        "recovery.restore.done.text",
        "recovery.restore.action.newPhrase",
        "recovery.restore.action.later",
        "backup.header",
        "backup.toggle",
        "backup.running",
        "backup.last",
        "backup.never",
        "backup.noAccess",
        "backup.noPhrase",
        "backup.failed",
        "backup.now",
        "backup.media",
        "backup.video",
        "backup.footer",
        "backup.restore.running",
        "backup.restore.done",
        "backup.restore.notFound",
        "backup.restore.failed",
        "backup.restore.noAccess",
        "transfer.onboarding",
        "transfer.receive.title",
        "transfer.receive.message",
        "transfer.progress.title",
        "transfer.stage.sending",
        "transfer.stage.handover",
        "transfer.stage.importing",
        "transfer.done.title",
        "transfer.done.message",
        "transfer.done.noHistory",
        "transfer.continue",
        "transfer.expired",
        "transfer.newQr",
        "transfer.network",
        "transfer.failed",
        "transfer.retry",
        "transfer.settings.row",
        "transfer.send.message",
        "transfer.scan",
        "transfer.confirm.title",
        "transfer.confirm.message",
        "transfer.confirm.action",
        "transfer.sent.title",
        "transfer.sent.message",
        "transfer.erase",
        "transfer.erased",
        "transfer.wrongQr",
        "transfer.send.expired",
        "transfer.keyInUse",
        "transfer.phoneOnly",
        "transfer.scanAgain",
        "chat.mention.suggestions",
        "chats.mention.badge",
        "chat.schedule.sendLater",
        "chat.schedule.title",
        "chat.schedule.hint",
        "chat.schedule.todayAt",
        "chat.schedule.tomorrowAt",
        "chat.schedule.pick",
        "chat.schedule.confirm",
        "chat.schedule.badTime",
        "chat.scheduled.bar",
        "chat.scheduled.title",
        "chat.scheduled.at",
        "chat.scheduled.sendNow",
        "chat.scheduled.changeTime",
        "chat.scheduled.delete",
        "chat.scheduled.already",
        "chat.attach.poll",
        "chat.poll.createTitle",
        "chat.poll.question",
        "chat.poll.questionHint",
        "chat.poll.options",
        "chat.poll.optionHint",
        "chat.poll.addOption",
        "chat.poll.multi",
        "chat.poll.anon",
        "chat.poll.anonHint",
        "chat.poll.send",
        "chat.poll.kindPublic",
        "chat.poll.kindAnon",
        "chat.poll.noVotes",
        "chat.poll.vote",
        "chat.poll.retract",
        "chat.poll.close",
        "chat.poll.closeConfirm",
        "chat.poll.closed",
        "chat.poll.votersTitle",
        "chat.shopping.title",
        "chat.shopping.empty",
        "chat.shopping.hint",
        "chat.shopping.prompt",
        "chat.shopping.add",
        "chat.shopping.need",
        "chat.shopping.bought",
        "chat.shopping.check",
        "chat.shopping.uncheck",
        "chat.shopping.remove",
        "chat.shopping.sending",
        "chat.shopping.pending",
        "chat.shopping.limit",
        "chat.shopping.timer",
        "chat.albums.title",
        "chat.albums.empty",
        "chat.albums.timer",
        "chat.albums.create",
        "chat.albums.name",
        "chat.albums.nameHint",
        "chat.albums.nameExample",
        "chat.albums.remove",
        "chat.albums.removeMessage",
        "chat.albums.back",
        "chat.albums.rename",
        "chat.albums.add",
        "chat.albums.addHint",
        "chat.albums.addCount",
        "chat.albums.drop",
        "chat.albums.dropHint",
        "chat.albums.dropCount",
        "chat.albums.photosEmpty",
        "chat.albums.noPhotos",
        "chat.albums.photo",
        "chat.albums.photoDownload",
        "chat.albums.photoMissing",
        "chat.albums.share",
        "chat.albums.shareHint",
        "chat.calendar.title",
        "chat.calendar.empty",
        "chat.calendar.upcoming",
        "chat.calendar.past",
        "chat.calendar.add",
        "chat.calendar.edit",
        "chat.calendar.event",
        "chat.calendar.birthday",
        "chat.calendar.eventHint",
        "chat.calendar.birthdayHint",
        "chat.calendar.date",
        "chat.calendar.time",
        "chat.calendar.zone",
        "chat.calendar.leap",
        "chat.calendar.turns",
        "chat.calendar.reminder",
        "chat.calendar.reminderNone",
        "chat.calendar.reminderStart",
        "chat.calendar.reminderHour",
        "chat.calendar.reminderDay",
        "chat.calendar.birthdayStart",
        "chat.calendar.birthdayDay",
        "chat.calendar.reminderHint",
        "chat.calendar.reminderOff",
        "chat.calendar.remove",
        "chat.calendar.share",
        "chat.calendar.shareHint",
        "chat.calendar.timer",
        "chat.calendar.birthdayOf",
        "chat.calendar.private",
        "chat.calendar.day",
        "chat.calendar.month",
        "chat.calendar.birthYear",
        "chat.calendar.noYear",
        "chat.calendar.now",
        "chat.calendar.inHour",
        "chat.calendar.tomorrow",
        "chat.arrival.home",
        "chat.arrival.arrived",
        "chat.arrival.arrivedFemale",
        "chat.arrival.send",
        "chat.arrival.waiting",
        "chat.arrival.readGroup",
        "chat.sticker.button",
        "chat.sticker.recent",
        "chat.sticker.ownTitle",
        "chat.sticker.ownAdd",
        "chat.sticker.ownEmpty",
        "chat.sticker.ownKeep",
        "chat.sticker.ownAdded",
        "chat.sticker.ownFailed",
        "chat.sticker.ownRemove",
        "chat.sticker.ownRemoveText",
        "chat.sticker.ownEditor",
        "chat.sticker.ownHint",
        "chat.sticker.ownZoom",
        "chat.sticker.ownShape",
        "chat.sticker.ownShapeSquare",
        "chat.sticker.ownShapeCircle",
        "chat.sticker.ownShapeFull",
        "chat.sticker.ownEmoji",
        "channels.kind",
        "channels.create.title",
        "channels.create.name",
        "channels.subscriber.one",
        "channels.subscriber.few",
        "channels.subscriber.many",
        "channels.list.subtitle",
        "channels.waitingKey",
        "channels.post.locked",
        "channels.post.deleted",
        "channels.post.edited",
        "channels.post.pinned",
        "channels.post.empty",
        "channels.post.author",
        "channels.post.attachment",
        "channels.photo.attach",
        "channels.photo.title",
        "channels.photo.error",
        "channels.post.views",
        "channels.post.prompt",
        "channels.comment.title",
        "channels.comment.count",
        "channels.comment.empty",
        "channels.comment.prompt",
        "channels.comment.turnOn",
        "channels.comment.turnOff",
        "channels.error.commentsOff",
        "channels.error.needsUpdate",
        "channels.error.forbidden",
        "channels.actions",
        "channels.reaction.menu",
        "channels.reaction.count",
        "channels.delete.confirm",
        "channels.join.title",
        "channels.join.join",
        "channels.join.open",
        "channels.info.title",
        "channels.action.addSubscribers",
        "channels.action.invite",
        "channels.info.subscribers",
        "channels.info.keyNote",
        "channels.confirm.leaveTitle",
        "channels.confirm.leaveMessage",
        "channels.confirm.deleteTitle",
        "channels.confirm.deleteMessage",
        "channels.action.leave",
        "channels.action.delete",
        "channels.role.subscriber",
        "channels.member.unknown",
        "simple.mode",
        "simple.hint",
        "simple.favorites",
        "simple.choose",
        "simple.all",
        "simple.empty",
        "simple.none",
        "simple.open",
        "simple.unread",
        "simple.callName",
        "simple.arrivalHint",
        "chat.arrival.title",
        "chat.arrival.to",
        "chat.arrival.hint",
        "chat.arrival.localTime",
        "chat.location.title",
        "chat.location.messagePoint",
        "chat.location.messageLive",
        "chat.location.live",
        "chat.location.until",
        "chat.location.ended",
        "chat.location.updated",
        "chat.location.accuracy",
        "chat.location.show",
        "chat.location.stop",
        "chat.location.banner",
        "chat.location.send",
        "chat.location.liveHeader",
        "chat.location.liveHint",
        "chat.location.start",
        "chat.location.minutes15",
        "chat.location.hour1",
        "chat.location.hours8",
        "chat.location.searching",
        "chat.location.denied",
        "chat.location.disabled",
        "chat.location.approximate",
        "chat.location.failed",
        "chat.location.openMaps",
        "chat.location.showAll",
        "chat.location.me",
        "sos.title",
        "sos.open",
        "sos.openHint",
        "sos.button",
        "sos.buttonHint",
        "sos.live",
        "sos.liveHint",
        "sos.hold",
        "sos.send",
        "sos.to",
        "sos.services",
        "sos.edit",
        "sos.empty",
        "sos.noContacts",
        "sos.place",
        "sos.placeHint",
        "sos.placeDenied",
        "sos.sound",
        "sos.countdown",
        "sos.nothingSent",
        "sos.stateSending",
        "sos.stateSent",
        "sos.statePartial",
        "sos.stateOffline",
        "sos.stateFailed",
        "sos.offlineHint",
        "sos.safe",
        "sos.ended",
        "sos.endedHint",
        "sos.running",
        "sos.placeSearching",
        "sos.placeAdded",
        "sos.placeLive",
        "sos.placeMissing",
        "sos.statusSending",
        "sos.statusWaiting",
        "sos.statusFailed",
        "sos.statusSent",
        "sos.statusDelivered",
        "sos.statusRead",
        "sos.statusGone",
        "sos.textOn",
        "sos.textOff",
        "sos.cardOn",
        "sos.cardOff",
        "sos.cardEnded",
        "push.sos.on",
        "push.sos.off",
        "recovery.auto.title",
        "recovery.auto.message",
        "recovery.auto.action",
        "recovery.auto.actionNamed",
        "recovery.auto.skip",
        "recovery.auto.stale",
        "recovery.auto.done",
        "recovery.auto.finish",
        "recovery.auto.on",
        "recovery.auto.off",
    ]

    /// Ключи с формами множественного числа (`Localizable.stringsdict`).
    static let pluralKeys: [String] = ["chat.albums.count", "chat.poll.votes", "groups.memberCount"]

    /// Аудио: маршруты, устройства, ошибки звука.
    enum Audio {
        /// «Микрофон %@» — AudioRouting (en: «%@ microphone»)
        static func portBuiltInMic(_ arg1: String) -> String { Localizer.format("audio.port.builtInMic", arg1) }
        /// «Разговорный динамик %@» — AudioRouting (en: «%@ earpiece»)
        static func portBuiltInReceiver(_ arg1: String) -> String { Localizer.format("audio.port.builtInReceiver", arg1) }
        /// «Динамик %@» — AudioRouting (en: «%@ speaker»)
        static func portBuiltInSpeaker(_ arg1: String) -> String { Localizer.format("audio.port.builtInSpeaker", arg1) }
        /// «Проводные наушники» — AudioRouting (en: «Wired headphones»)
        static var portHeadphones: String { Localizer.string("audio.port.headphones") }
        /// «Микрофон проводной гарнитуры» — AudioRouting (en: «Wired headset microphone»)
        static var portHeadsetMic: String { Localizer.string("audio.port.headsetMic") }
    }

    /// Сервер Inly: ошибки запросов.
    enum Backend {
        /// «Сервер Inly ответил в неожиданном формате. Попробуйте ещё раз позже.» — BackendSessionClient+ClientError (en: «The Inly server answered in an unexpected format. Please try again later.»)
        static var errorBadResponse: String { Localizer.string("backend.error.badResponse") }
        /// «Сервер Inly не узнал это устройство. Попробуйте ещё раз; если не помогает — переустановите приложение.» — BackendSessionClient+ClientError (en: «The Inly server did not recognise this device. Try again; if that does not help, reinst…»)
        static var errorDeviceNotRecognized: String { Localizer.string("backend.error.deviceNotRecognized") }
        /// «Сервер Inly ответил ошибкой. Попробуйте ещё раз позже.» — BackendSessionClient+ClientError (en: «The Inly server returned an error. Please try again later.»)
        static var errorHttp: String { Localizer.string("backend.error.http") }
        /// «Backend не принял токен. Проверьте токен в настройках и APP_TOKEN на сервере (или переустановите приложение).» — BackendSessionClient+ClientError (en: «The backend rejected the token. Check the token in Settings and APP_TOKEN on the server…»)
        static var errorUnauthorizedDebug: String { Localizer.string("backend.error.unauthorizedDebug") }
        /// «Сервер Inly недоступен. Проверьте интернет и попробуйте снова.» — BackendSessionClient (en: «The Inly server can't be reached. Check your internet connection and try again.»)
        static var errorUnreachable: String { Localizer.string("backend.error.unreachable") }
    }

    /// Копия переписки в iCloud (C-0065, ADR-070).
    enum Backup {
        /// Копия не сохранилась (en: «The backup wasn't saved. We'll try again later»)
        static var failed: String { Localizer.string("backup.failed") }
        /// Подвал раздела: что и куда сохраняется (C-0065) (en: «Chats are saved daily to a hidden Inly folder in your iCloud, encrypted. Only your retu…»)
        static var footer: String { Localizer.string("backup.footer") }
        /// «Копия переписки» — заголовок раздела Настроек (en: «Chat backup»)
        static var header: String { Localizer.string("backup.header") }
        /// Время последней копии (%@ — дата и время) (en: «Last backup: %@»)
        static func last(_ arg1: String) -> String { Localizer.format("backup.last", arg1) }
        /// Фото и файлы в копии (en: «Photos and files»)
        static var media: String { Localizer.string("backup.media") }
        /// Копии ещё не было (en: «No backup yet»)
        static var never: String { Localizer.string("backup.never") }
        /// iCloud выключен — копию не записать (en: «iCloud is off — turn on iCloud Drive in iPhone Settings»)
        static var noAccess: String { Localizer.string("backup.noAccess") }
        /// Резервной фразы нет — копию не открыть (en: «Create a recovery phrase first — the backup opens only with it»)
        static var noPhrase: String { Localizer.string("backup.noPhrase") }
        /// «Создать копию сейчас» (en: «Back up now»)
        static var now: String { Localizer.string("backup.now") }
        /// Сколько сообщений вернулось (%lld — число сообщений) (en: «Chats are back: %lld messages»)
        static func restoreDone(_ arg1: Int) -> String { Localizer.format("backup.restore.done", arg1) }
        /// Копию переписки открыть не удалось (en: «Couldn't open the chat backup»)
        static var restoreFailed: String { Localizer.string("backup.restore.failed") }
        /// iCloud выключен — переписку не вернуть (en: «iCloud is off — chats can't be brought back»)
        static var restoreNoAccess: String { Localizer.string("backup.restore.noAccess") }
        /// Копии переписки в iCloud нет (en: «No chat backup in iCloud»)
        static var restoreNotFound: String { Localizer.string("backup.restore.notFound") }
        /// Идёт возврат переписки из копии после восстановления (en: «Bringing back your chats from the backup…»)
        static var restoreRunning: String { Localizer.string("backup.restore.running") }
        /// Копия создаётся прямо сейчас (en: «Backing up…»)
        static var running: String { Localizer.string("backup.running") }
        /// Переключатель раздела «Копия переписки» (en: «Back up chats»)
        static var toggle: String { Localizer.string("backup.toggle") }
        /// Видео среди вложений (en: «Videos»)
        static var video: String { Localizer.string("backup.video") }
    }

    /// Звонок «Общения»: лист набора, ожидание, звонок, завершение (2.0).
    enum Call {
        /// Звонок: пустой чат с гостем (en: «Write to the other person — they see messages on the call page»)
        static var chatEmpty: String { Localizer.string("call.chat.empty") }
        /// Звонок: чат закрыт — звонок завершён (en: «The call has ended — the chat is closed»)
        static var chatEnded: String { Localizer.string("call.chat.ended") }
        /// Звонок: реплика не отправлена (прочее) (en: «Not sent»)
        static var chatNotSent: String { Localizer.string("call.chat.notSent") }
        /// Звонок: реплика не отправлена — собеседник не на связи (en: «Not sent — the other person isn't connected»)
        static var chatPeerOffline: String { Localizer.string("call.chat.peerOffline") }
        /// Звонок: заголовок листа чата с гостем (en: «Chat»)
        static var chatTitle: String { Localizer.string("call.chat.title") }
        /// Звонок: чат только с гостем в браузере (en: «Chat works only with someone who joined from the link in a browser»)
        static var chatUnavailable: String { Localizer.string("call.chat.unavailable") }
        /// Кнопка «Звук» — выбор, куда идёт звук звонка (SovaAudioRouteButton) (en: «Audio»)
        static var controlAudio: String { Localizer.string("call.control.audio") }
        /// Звонок: кнопка «Чат» с гостем по ссылке (en: «Chat»)
        static var controlChat: String { Localizer.string("call.control.chat") }
        /// Звонок: кнопка «Чат» с числом непрочитанных; аргумент — число (en: «Chat (%lld)»)
        static func controlChatUnread(_ arg1: Int) -> String { Localizer.format("call.control.chatUnread", arg1) }
        /// Кнопка «Завершить» (en: «End»)
        static var controlEnd: String { Localizer.string("call.control.end") }
        /// Кнопка «Свернуть» звонок в плашку (подпись для VoiceOver) (en: «Minimize call»)
        static var controlMinimize: String { Localizer.string("call.control.minimize") }
        /// Кнопка «Звук выкл.» (en: «Mute»)
        static var controlMute: String { Localizer.string("call.control.mute") }
        /// Звонок: кнопка «Видео» на панели — включить или выключить свою камеру (en: «Video»)
        static var controlVideo: String { Localizer.string("call.control.video") }
        /// Звонок завершён, можно перезвонить (en: «The call ended. You can call again.»)
        static var endedBalanceEmpty: String { Localizer.string("call.ended.balanceEmpty") }
        /// Кнопка «Заблокировать» гостя по ссылке (на 24 ч) (en: «Block for 24 hours»)
        static var endedBlockGuest: String { Localizer.string("call.ended.blockGuest") }
        /// Причина: занято (en: «They're on another call»)
        static var endedBusy: String { Localizer.string("call.ended.busy") }
        /// Причина: отклонил (en: «The other person declined»)
        static var endedDeclined: String { Localizer.string("call.ended.declined") }
        /// Длительность звонка; аргумент — время (en: «Duration: %@»)
        static func endedDuration(_ arg1: String) -> String { Localizer.format("call.ended.duration", arg1) }
        /// Причина: обрыв связи (en: «The connection dropped»)
        static var endedLostConnection: String { Localizer.string("call.ended.lostConnection") }
        /// Причина: технический предел длительности (en: «The call reached its time limit — you can call again»)
        static var endedMaxDuration: String { Localizer.string("call.ended.maxDuration") }
        /// Причина: не отвечает (en: «No answer»)
        static var endedNoAnswer: String { Localizer.string("call.ended.noAnswer") }
        /// Кнопка «Перезвонить» (en: «Call again»)
        static var endedRecall: String { Localizer.string("call.ended.recall") }
        /// Кнопка «Перезвонить по той же ссылке» (en: «Call again by the same link»)
        static var endedRecallLink: String { Localizer.string("call.ended.recallLink") }
        /// Причина: сервер перезапускается (en: «The service restarted — please call again»)
        static var endedServerShutdown: String { Localizer.string("call.ended.serverShutdown") }
        /// Звонок завершён — CallEndedView (en: «Call ended»)
        static var endedTitle: String { Localizer.string("call.ended.title") }
        /// Причина: не дозвониться (блок не называется) (en: «Couldn't reach them. If they changed phones or reinstalled Inly, ask for a new QR code.»)
        static var endedUnreachable: String { Localizer.string("call.ended.unreachable") }
        /// Причина: не открыл ссылку (en: «They haven't opened the link yet. It works for another hour.»)
        static var endedWaitTimeout: String { Localizer.string("call.ended.waitTimeout") }
        /// Ошибка при начале звонка (en: «Couldn’t start the call. Try again later.»)
        static var failureBalance: String { Localizer.string("call.failure.balance") }
        /// Ошибка: звонок уже завершён (en: «This call has already ended»)
        static var failureCallEnded: String { Localizer.string("call.failure.callEnded") }
        /// Текст (en: «You're already on a call — end it first»).
        static var failureCallerBusy: String { Localizer.string("call.failure.callerBusy") }
        /// Ошибка: звонки выключены (en: «Calls are temporarily unavailable»)
        static var failureCallsOff: String { Localizer.string("call.failure.callsOff") }
        /// Ошибка: прочее (en: «Something went wrong. Please try again.»)
        static var failureGeneric: String { Localizer.string("call.failure.generic") }
        /// Ошибка: ссылка не действует (en: «This call link no longer works — ask for a new one»)
        static var failureLinkExpired: String { Localizer.string("call.failure.linkExpired") }
        /// Ошибка: нет связи с сервером (en: «No connection to Inly. Check your internet connection.»)
        static var failureNetwork: String { Localizer.string("call.failure.network") }
        /// Ошибка: сервер на пределе ёмкости (en: «Busy right now — try again in a minute»)
        static var failureServerBusy: String { Localizer.string("call.failure.serverBusy") }
        /// Ошибка: слишком много звонков подряд (en: «Too many calls in a row — try again later»)
        static var failureTooManyCalls: String { Localizer.string("call.failure.tooManyCalls") }
        /// Кнопка баннера «На удержании»: снять звонок с удержания (12.10) — CallActiveView (en: «Resume»)
        static var holdResume: String { Localizer.string("call.holdResume") }
        /// Входящий: кнопка «Ответить» (en: «Answer»)
        static var incomingAnswer: String { Localizer.string("call.incoming.answer") }
        /// Входящий: кнопка «Отклонить» (en: «Decline»)
        static var incomingDecline: String { Localizer.string("call.incoming.decline") }
        /// Входящий: подпись без перевода (en: «Inly call»)
        static var incomingPlain: String { Localizer.string("call.incoming.plain") }
        /// Экран входящего без CallKit: заголовок (en: «Incoming call»)
        static var incomingTitle: String { Localizer.string("call.incoming.title") }
        /// Имя входящего, если контакта нет на этом iPhone (системный экран звонка) (en: «Inly»)
        static var incomingUnknownName: String { Localizer.string("call.incoming.unknownName") }
        /// Звонок: входящий видеозвонок без CallKit — подпись над кнопками (en: «Incoming video call»)
        static var incomingVideoTitle: String { Localizer.string("call.incoming.videoTitle") }
        /// Нет разрешения на микрофон — исходящий не создаётся (en: «Allow the microphone in Settings → Inly to make calls»)
        static var micDenied: String { Localizer.string("call.mic.denied") }
        /// Уведомление: входящий не принят — нет доступа к микрофону (en: «Allow the microphone in Settings → Inly to answer calls»)
        static var micDeniedAnswer: String { Localizer.string("call.mic.deniedAnswer") }
        /// Заголовок того же уведомления (en: «Missed call in Inly»)
        static var micDeniedTitle: String { Localizer.string("call.mic.deniedTitle") }
        /// Кнопка «Открыть Настройки» (en: «Open Settings»)
        static var micOpenSettings: String { Localizer.string("call.mic.openSettings") }
        /// Плашка свёрнутого звонка: вернуться к звонку (en: «Return to call»)
        static var miniBarReturn: String { Localizer.string("call.miniBar.return") }
        /// Имя собеседника по ссылке, пока он не известен (en: «Link guest»)
        static var peerGuest: String { Localizer.string("call.peer.guest") }
        /// Заголовок меню выбора звука (en: «Play audio through»)
        static var routeMenuTitle: String { Localizer.string("call.route.menuTitle") }
        /// Звук: разговорный динамик у уха (en: «Phone»)
        static var routePhone: String { Localizer.string("call.route.phone") }
        /// Звук: громкая связь (en: «Speaker»)
        static var routeSpeaker: String { Localizer.string("call.route.speaker") }
        /// Звук: проводные наушники (en: «Headphones»)
        static var routeWired: String { Localizer.string("call.route.wired") }
        /// Главная кнопка листа контакту (en: «Call»)
        static var setupCall: String { Localizer.string("call.setup.call") }
        /// Галочка: показывать имя в превью ссылки (en: «Show my name in the link preview»)
        static var setupPreviewName: String { Localizer.string("call.setup.previewName") }
        /// Главная кнопка листа по ссылке (en: «Send link»)
        static var setupSendLink: String { Localizer.string("call.setup.sendLink") }
        /// Заголовок листа набора контакту; аргумент — имя (en: «Call %@»)
        static func setupTitleContact(_ arg1: String) -> String { Localizer.format("call.setup.titleContact", arg1) }
        /// Заголовок листа набора по ссылке — CallSetupSheet (en: «Call by link»)
        static var setupTitleLink: String { Localizer.string("call.setup.titleLink") }
        /// Лист набора: главная кнопка видеозвонка контакту (en: «Video call»)
        static var setupVideoCall: String { Localizer.string("call.setup.videoCall") }
        /// Звонок: соединяемся (en: «Connecting…»)
        static var stateConnecting: String { Localizer.string("call.state.connecting") }
        /// Статус: я на удержании (входящий сотовый) (en: «On hold»)
        static var stateOnHold: String { Localizer.string("call.state.onHold") }
        /// Собеседник поставил звонок на удержание (en: «The other person put the call on hold»)
        static var statePeerOnHold: String { Localizer.string("call.state.peerOnHold") }
        /// Звонок: связь восстанавливается (en: «Reconnecting…»)
        static var stateReconnecting: String { Localizer.string("call.state.reconnecting") }
        /// Звонок контакту: звоним (en: «Ringing…»)
        static var stateRinging: String { Localizer.string("call.state.ringing") }
        /// Субтитры: моя реплика (en: «You»)
        static var subtitleMe: String { Localizer.string("call.subtitle.me") }
        /// Субтитры: реплика собеседника (без имени) (en: «Them»)
        static var subtitlePeer: String { Localizer.string("call.subtitle.peer") }
        /// Звонок: камера запрещена в Настройках — видео не включить (en: «Allow the camera in Settings → Inly to turn on video»)
        static var videoCameraDenied: String { Localizer.string("call.video.cameraDenied") }
        /// Звонок: собеседник включил камеру, кадров ещё нет (en: «Connecting video…»)
        static var videoConnecting: String { Localizer.string("call.video.connecting") }
        /// Звонок: кнопка на своём превью в углу — сменить камеру (VoiceOver) (en: «Flip camera»)
        static var videoFlipCamera: String { Localizer.string("call.video.flipCamera") }
        /// Звонок: кнопка баннера «камера запрещена» — открыть Настройки (en: «Open Settings»)
        static var videoOpenSettings: String { Localizer.string("call.video.openSettings") }
        /// VoiceOver: QR-код ссылки-звонка (en: «QR code of the call link»)
        static var waitingQrLabel: String { Localizer.string("call.waiting.qrLabel") }
        /// Кнопка «Отправить ссылку ещё раз» (en: «Send the link again»)
        static var waitingShareAgain: String { Localizer.string("call.waiting.shareAgain") }
        /// Ожидание: подсказка (en: «The call starts as soon as they open the link. Or show them this QR code.»)
        static var waitingSubtitle: String { Localizer.string("call.waiting.subtitle") }
        /// Ожидание собеседника по ссылке — CallWaitingView (en: «Waiting for the other person…»)
        static var waitingTitle: String { Localizer.string("call.waiting.title") }
        /// Предупреждение о скором завершении звонка (en: «The call will end soon.»)
        static var warningBalance: String { Localizer.string("call.warning.balance") }
        /// Предупреждение: скоро технический предел звонка (en: «The call will end soon — you can call again»)
        static var warningEndsSoon: String { Localizer.string("call.warning.endsSoon") }
    }

    /// Каналы.
    enum Channels {
        /// Текст (en: «Add subscribers»).
        static var actionAddSubscribers: String { Localizer.string("channels.action.addSubscribers") }
        /// Текст (en: «Delete channel»).
        static var actionDelete: String { Localizer.string("channels.action.delete") }
        /// Текст (en: «Channel link»).
        static var actionInvite: String { Localizer.string("channels.action.invite") }
        /// Текст (en: «Unsubscribe from channel»).
        static var actionLeave: String { Localizer.string("channels.action.leave") }
        /// Текст (en: «Channel actions»).
        static var actions: String { Localizer.string("channels.actions") }
        /// Текст (en: «Comments (%d)»).
        static func commentCount(_ arg1: Int) -> String { Localizer.format("channels.comment.count", arg1) }
        /// Текст (en: «No comments yet»).
        static var commentEmpty: String { Localizer.string("channels.comment.empty") }
        /// Текст (en: «Write a comment»).
        static var commentPrompt: String { Localizer.string("channels.comment.prompt") }
        /// Текст (en: «Comments»).
        static var commentTitle: String { Localizer.string("channels.comment.title") }
        /// Текст (en: «Disable comments»).
        static var commentTurnOff: String { Localizer.string("channels.comment.turnOff") }
        /// Текст (en: «Enable comments»).
        static var commentTurnOn: String { Localizer.string("channels.comment.turnOn") }
        /// Текст (en: «The channel and its posts disappear for every subscriber.»).
        static var confirmDeleteMessage: String { Localizer.string("channels.confirm.deleteMessage") }
        /// Текст (en: «Delete the channel?»).
        static var confirmDeleteTitle: String { Localizer.string("channels.confirm.deleteTitle") }
        /// Текст (en: «You won't get new posts from this channel.»).
        static var confirmLeaveMessage: String { Localizer.string("channels.confirm.leaveMessage") }
        /// Текст (en: «Unsubscribe from the channel?»).
        static var confirmLeaveTitle: String { Localizer.string("channels.confirm.leaveTitle") }
        /// Текст (en: «Channel name»).
        static var createName: String { Localizer.string("channels.create.name") }
        /// Текст (en: «New channel»).
        static var createTitle: String { Localizer.string("channels.create.title") }
        /// Текст (en: «Delete this post?»).
        static var deleteConfirm: String { Localizer.string("channels.delete.confirm") }
        /// Текст (en: «Comments are disabled»).
        static var errorCommentsOff: String { Localizer.string("channels.error.commentsOff") }
        /// Текст (en: «You don’t have permission to do this in the channel»).
        static var errorForbidden: String { Localizer.string("channels.error.forbidden") }
        /// Текст (en: «Update Inly on the participating phones to use channels»).
        static var errorNeedsUpdate: String { Localizer.string("channels.error.needsUpdate") }
        /// Текст (en: «Channel posts are encrypted with the channel's shared key; the key changes when a subsc…»).
        static var infoKeyNote: String { Localizer.string("channels.info.keyNote") }
        /// Текст (en: «Subscribers»).
        static var infoSubscribers: String { Localizer.string("channels.info.subscribers") }
        /// Текст (en: «Channel info»).
        static var infoTitle: String { Localizer.string("channels.info.title") }
        /// Текст (en: «Subscribe»).
        static var joinJoin: String { Localizer.string("channels.join.join") }
        /// Текст (en: «Open channel»).
        static var joinOpen: String { Localizer.string("channels.join.open") }
        /// Текст (en: «Subscribe to channel»).
        static var joinTitle: String { Localizer.string("channels.join.title") }
        /// Текст (en: «Channel»).
        static var kind: String { Localizer.string("channels.kind") }
        /// Текст (en: «Channel · %@»).
        static func listSubtitle(_ arg1: String) -> String { Localizer.format("channels.list.subtitle", arg1) }
        /// Текст (en: «Subscriber»).
        static var memberUnknown: String { Localizer.string("channels.member.unknown") }
        /// Текст (en: «Attach photo»).
        static var photoAttach: String { Localizer.string("channels.photo.attach") }
        /// Текст (en: «Couldn’t load the photo»).
        static var photoError: String { Localizer.string("channels.photo.error") }
        /// Текст (en: «Photo»).
        static var photoTitle: String { Localizer.string("channels.photo.title") }
        /// Текст (en: «Attachment»).
        static var postAttachment: String { Localizer.string("channels.post.attachment") }
        /// Текст (en: «Author»).
        static var postAuthor: String { Localizer.string("channels.post.author") }
        /// Текст (en: «Post deleted»).
        static var postDeleted: String { Localizer.string("channels.post.deleted") }
        /// Текст (en: «Edited»).
        static var postEdited: String { Localizer.string("channels.post.edited") }
        /// Текст (en: «No posts yet»).
        static var postEmpty: String { Localizer.string("channels.post.empty") }
        /// Текст (en: «Waiting for the key»).
        static var postLocked: String { Localizer.string("channels.post.locked") }
        /// Текст (en: «Pinned»).
        static var postPinned: String { Localizer.string("channels.post.pinned") }
        /// Текст (en: «Write a post»).
        static var postPrompt: String { Localizer.string("channels.post.prompt") }
        /// Текст (en: «Views: %d»).
        static func postViews(_ arg1: Int) -> String { Localizer.format("channels.post.views", arg1) }
        /// Текст (en: «%@ · %d»).
        static func reactionCount(_ arg1: String, _ arg2: Int) -> String { Localizer.format("channels.reaction.count", arg1, arg2) }
        /// Текст (en: «React»).
        static var reactionMenu: String { Localizer.string("channels.reaction.menu") }
        /// Текст (en: «Subscriber»).
        static var roleSubscriber: String { Localizer.string("channels.role.subscriber") }
        /// Текст (en: «%d subscribers»).
        static func subscriberFew(_ arg1: Int) -> String { Localizer.format("channels.subscriber.few", arg1) }
        /// Текст (en: «%d subscribers»).
        static func subscriberMany(_ arg1: Int) -> String { Localizer.format("channels.subscriber.many", arg1) }
        /// Текст (en: «%d subscriber»).
        static func subscriberOne(_ arg1: Int) -> String { Localizer.format("channels.subscriber.one", arg1) }
        /// Текст (en: «Waiting for the channel author to share the key»).
        static var waitingKey: String { Localizer.string("channels.waitingKey") }
    }

    /// Раздел chat.
    enum Chat {
        /// Чат: изменить / удалить не удалось (en: «Didn't work — check the connection and try again»)
        static var actionFailed: String { Localizer.string("chat.action.failed") }
        /// Текст (en: «Add photos»).
        static var albumsAdd: String { Localizer.string("chat.albums.add") }
        /// Текст (en: «Add: %d»).
        static func albumsAddCount(_ arg1: Int) -> String { Localizer.format("chat.albums.addCount", arg1) }
        /// Текст (en: «Select photos from this chat.»).
        static var albumsAddHint: String { Localizer.string("chat.albums.addHint") }
        /// Текст (en: «All albums»).
        static var albumsBack: String { Localizer.string("chat.albums.back") }
        /// Множественное число (Localizable.stringsdict).
        static func albumsCount(_ count: Int) -> String { Localizer.plural("chat.albums.count", count) }
        /// Текст (en: «New album»).
        static var albumsCreate: String { Localizer.string("chat.albums.create") }
        /// Текст (en: «Remove photos»).
        static var albumsDrop: String { Localizer.string("chat.albums.drop") }
        /// Текст (en: «Remove: %d»).
        static func albumsDropCount(_ arg1: Int) -> String { Localizer.format("chat.albums.dropCount", arg1) }
        /// Текст (en: «Photos leave the album for everyone but stay in the chat.»).
        static var albumsDropHint: String { Localizer.string("chat.albums.dropHint") }
        /// Текст (en: «Create the first album and collect photos from this chat. Everyone in the group can edi…»).
        static var albumsEmpty: String { Localizer.string("chat.albums.empty") }
        /// Текст (en: «Album name»).
        static var albumsName: String { Localizer.string("chat.albums.name") }
        /// Текст (en: «Summer 2026»).
        static var albumsNameExample: String { Localizer.string("chat.albums.nameExample") }
        /// Текст (en: «Everyone in the group will see it.»).
        static var albumsNameHint: String { Localizer.string("chat.albums.nameHint") }
        /// Текст (en: «There are no photos in this chat to add. Disappearing photos can’t be used.»).
        static var albumsNoPhotos: String { Localizer.string("chat.albums.noPhotos") }
        /// Текст (en: «Photo %d»).
        static func albumsPhoto(_ arg1: Int) -> String { Localizer.format("chat.albums.photo", arg1) }
        /// Текст (en: «Photo %d, tap to download»).
        static func albumsPhotoDownload(_ arg1: Int) -> String { Localizer.format("chat.albums.photoDownload", arg1) }
        /// Текст (en: «Photo %d is not available on this device»).
        static func albumsPhotoMissing(_ arg1: Int) -> String { Localizer.format("chat.albums.photoMissing", arg1) }
        /// Текст (en: «No photos in this album yet.»).
        static var albumsPhotosEmpty: String { Localizer.string("chat.albums.photosEmpty") }
        /// Текст (en: «Delete album for everyone?»).
        static var albumsRemove: String { Localizer.string("chat.albums.remove") }
        /// Текст (en: «“%@”. Photos stay in the chat.»).
        static func albumsRemoveMessage(_ arg1: String) -> String { Localizer.format("chat.albums.removeMessage", arg1) }
        /// Текст (en: «Rename»).
        static var albumsRename: String { Localizer.string("chat.albums.rename") }
        /// Текст (en: «Show to new members»).
        static var albumsShare: String { Localizer.string("chat.albums.share") }
        /// Текст (en: «New members can’t see earlier album photos.»).
        static var albumsShareHint: String { Localizer.string("chat.albums.shareHint") }
        /// Текст (en: «The message timer doesn’t delete albums, but disappearing photos can’t be added.»).
        static var albumsTimer: String { Localizer.string("chat.albums.timer") }
        /// Календарь группы (C-0115) (en: «Albums»)
        static var albumsTitle: String { Localizer.string("chat.albums.title") }
        /// Текст (en: «I’ve arrived»).
        static var arrivalArrived: String { Localizer.string("chat.arrival.arrived") }
        /// Текст (en: «I’ve arrived»).
        static var arrivalArrivedFemale: String { Localizer.string("chat.arrival.arrivedFemale") }
        /// Текст (en: «Tap a message and it will be sent right away.»).
        static var arrivalHint: String { Localizer.string("chat.arrival.hint") }
        /// Текст (en: «I’m home»).
        static var arrivalHome: String { Localizer.string("chat.arrival.home") }
        /// Текст (en: «%@, sender’s local time»).
        static func arrivalLocalTime(_ arg1: String) -> String { Localizer.format("chat.arrival.localTime", arg1) }
        /// Текст (en: «Read receipts received»).
        static var arrivalReadGroup: String { Localizer.string("chat.arrival.readGroup") }
        /// Текст (en: «Send “%@”»).
        static func arrivalSend(_ arg1: String) -> String { Localizer.format("chat.arrival.send", arg1) }
        /// Карточки отметок и геопозиция (C-0121, C-0118) (en: «Let them know»)
        static var arrivalTitle: String { Localizer.string("chat.arrival.title") }
        /// Текст (en: «To: %@»).
        static func arrivalTo(_ arg1: String) -> String { Localizer.format("chat.arrival.to", arg1) }
        /// Текст (en: «Waiting for a connection · Tap to retry»).
        static var arrivalWaiting: String { Localizer.string("chat.arrival.waiting") }
        /// Меню скрепки: камера (en: «Camera»)
        static var attachCamera: String { Localizer.string("chat.attach.camera") }
        /// Нет доступа к камере для вложения в чат (ERR-0241) (en: «Allow the camera in Settings → Inly to take photos and videos for chats»)
        static var attachCameraDenied: String { Localizer.string("chat.attach.cameraDenied") }
        /// Лист отправки: подсказка поля подписи (en: «Add a caption»)
        static var attachCaptionPrompt: String { Localizer.string("chat.attach.captionPrompt") }
        /// Меню скрепки и вид вложения: документ (en: «Document»)
        static var attachDocument: String { Localizer.string("chat.attach.document") }
        /// Вложение: скачать (en: «Download»)
        static var attachDownload: String { Localizer.string("chat.attach.download") }
        /// Отказ: файл не подготовить (повреждён или формат неизвестен) (en: «Couldn't prepare the file»)
        static var attachFailurePrepare: String { Localizer.string("chat.attach.failurePrepare") }
        /// Отказ: суточный предел файлов (en: «Too many files today — try again tomorrow»)
        static var attachFailureQuota: String { Localizer.string("chat.attach.failureQuota") }
        /// Отказ: файл больше предела сервера (%lld — мегабайты) (en: «Files up to %lld MB can be sent»)
        static func attachFailureTooLarge(_ arg1: Int) -> String { Localizer.format("chat.attach.failureTooLarge", arg1) }
        /// Отказ: тип файла не подходит (en: «This file can't be sent»)
        static var attachFailureType: String { Localizer.string("chat.attach.failureType") }
        /// Вложение: файла уже нет ни на телефоне, ни на сервере (en: «File unavailable»)
        static var attachGone: String { Localizer.string("chat.attach.gone") }
        /// Лист отправки фото и видео: HD-качество (en: «HD quality»)
        static var attachHd: String { Localizer.string("chat.attach.hd") }
        /// Вид вложения в превью чата и цитате: фото (en: «Photo»)
        static var attachKindPhoto: String { Localizer.string("chat.attach.kindPhoto") }
        /// Вид вложения: видео (en: «Video»)
        static var attachKindVideo: String { Localizer.string("chat.attach.kindVideo") }
        /// Вид вложения: голосовое сообщение (en: «Voice message»)
        static var attachKindVoice: String { Localizer.string("chat.attach.kindVoice") }
        /// «Прикрепить» — скрепка композера (VoiceOver), Ф9b (en: «Attach»)
        static var attachMenu: String { Localizer.string("chat.attach.menu") }
        /// Вложение: открыть (подсказка VoiceOver) (en: «Open»)
        static var attachOpen: String { Localizer.string("chat.attach.open") }
        /// Кнопка подсказки «нет доступа к камере»: страница Inly в Настройках iPhone (ERR-0241) (en: «Open Settings»)
        static var attachOpenSettings: String { Localizer.string("chat.attach.openSettings") }
        /// Меню скрепки: фото и видео из галереи (en: «Photos and videos»)
        static var attachPhotos: String { Localizer.string("chat.attach.photos") }
        /// Опросы в группах (C-0070) (en: «Poll»)
        static var attachPoll: String { Localizer.string("chat.attach.poll") }
        /// Текст (en: «Add event»).
        static var calendarAdd: String { Localizer.string("chat.calendar.add") }
        /// Текст (en: «Birth year»).
        static var calendarBirthYear: String { Localizer.string("chat.calendar.birthYear") }
        /// Текст (en: «Birthday»).
        static var calendarBirthday: String { Localizer.string("chat.calendar.birthday") }
        /// Текст (en: «The day before at 9:00»).
        static var calendarBirthdayDay: String { Localizer.string("chat.calendar.birthdayDay") }
        /// Текст (en: «Whose birthday?»).
        static var calendarBirthdayHint: String { Localizer.string("chat.calendar.birthdayHint") }
        /// Текст (en: «Birthday: %@»).
        static func calendarBirthdayOf(_ arg1: String) -> String { Localizer.format("chat.calendar.birthdayOf", arg1) }
        /// Текст (en: «On the day at 9:00»).
        static var calendarBirthdayStart: String { Localizer.string("chat.calendar.birthdayStart") }
        /// Текст (en: «Date»).
        static var calendarDate: String { Localizer.string("chat.calendar.date") }
        /// Текст (en: «Day»).
        static var calendarDay: String { Localizer.string("chat.calendar.day") }
        /// Текст (en: «Edit event»).
        static var calendarEdit: String { Localizer.string("chat.calendar.edit") }
        /// Текст (en: «Add the first event. Everyone in the group can edit the calendar.»).
        static var calendarEmpty: String { Localizer.string("chat.calendar.empty") }
        /// Текст (en: «Event»).
        static var calendarEvent: String { Localizer.string("chat.calendar.event") }
        /// Текст (en: «What’s planned?»).
        static var calendarEventHint: String { Localizer.string("chat.calendar.eventHint") }
        /// Текст (en: «In 1 hour»).
        static var calendarInHour: String { Localizer.string("chat.calendar.inHour") }
        /// Текст (en: «In non-leap years, it’s celebrated on February 28.»).
        static var calendarLeap: String { Localizer.string("chat.calendar.leap") }
        /// Текст (en: «Month»).
        static var calendarMonth: String { Localizer.string("chat.calendar.month") }
        /// Текст (en: «Not specified»).
        static var calendarNoYear: String { Localizer.string("chat.calendar.noYear") }
        /// Текст (en: «Starting now»).
        static var calendarNow: String { Localizer.string("chat.calendar.now") }
        /// Текст (en: «Past»).
        static var calendarPast: String { Localizer.string("chat.calendar.past") }
        /// Текст (en: «Event reminder»).
        static var calendarPrivate: String { Localizer.string("chat.calendar.private") }
        /// Текст (en: «Remind on this device»).
        static var calendarReminder: String { Localizer.string("chat.calendar.reminder") }
        /// Текст (en: «1 day before»).
        static var calendarReminderDay: String { Localizer.string("chat.calendar.reminderDay") }
        /// Текст (en: «Only you get this reminder. It may arrive a little late. If someone changes the event, …»).
        static var calendarReminderHint: String { Localizer.string("chat.calendar.reminderHint") }
        /// Текст (en: «1 hour before»).
        static var calendarReminderHour: String { Localizer.string("chat.calendar.reminderHour") }
        /// Текст (en: «Don’t remind»).
        static var calendarReminderNone: String { Localizer.string("chat.calendar.reminderNone") }
        /// Текст (en: «Notifications for Inly are turned off in device settings.»).
        static var calendarReminderOff: String { Localizer.string("chat.calendar.reminderOff") }
        /// Текст (en: «At start time»).
        static var calendarReminderStart: String { Localizer.string("chat.calendar.reminderStart") }
        /// Текст (en: «Delete for everyone?»).
        static var calendarRemove: String { Localizer.string("chat.calendar.remove") }
        /// Текст (en: «Send to new members»).
        static var calendarShare: String { Localizer.string("chat.calendar.share") }
        /// Текст (en: «New members can’t see earlier events yet.»).
        static var calendarShareHint: String { Localizer.string("chat.calendar.shareHint") }
        /// Текст (en: «Time»).
        static var calendarTime: String { Localizer.string("chat.calendar.time") }
        /// Текст (en: «The message timer doesn’t delete events.»).
        static var calendarTimer: String { Localizer.string("chat.calendar.timer") }
        /// Текст (en: «Calendar»).
        static var calendarTitle: String { Localizer.string("chat.calendar.title") }
        /// Текст (en: «Tomorrow»).
        static var calendarTomorrow: String { Localizer.string("chat.calendar.tomorrow") }
        /// Текст (en: «Turns %lld»).
        static func calendarTurns(_ arg1: Int) -> String { Localizer.format("chat.calendar.turns", arg1) }
        /// Текст (en: «Upcoming»).
        static var calendarUpcoming: String { Localizer.string("chat.calendar.upcoming") }
        /// Текст (en: «Your time zone: %@. Others see the event in their own time.»).
        static func calendarZone(_ arg1: String) -> String { Localizer.format("chat.calendar.zone", arg1) }
        /// Чат: вместо композера — контакт в блоке (en: «You blocked this contact. Unblock them in Info to write.»)
        static var composerBlocked: String { Localizer.string("chat.composer.blocked") }
        /// Чат: полоска над композером — изменение сообщения (en: «Editing message»)
        static var composerEditing: String { Localizer.string("chat.composer.editing") }
        /// Чат: вместо композера — контакт удалил данные (en: «The contact deleted their data — you can't write to them»)
        static var composerPeerDeleted: String { Localizer.string("chat.composer.peerDeleted") }
        /// Чат: подсказка в пустом поле композера (en: «Message»)
        static var composerPlaceholder: String { Localizer.string("chat.composer.placeholder") }
        /// Чат: полоска над композером — ответ; аргумент — имя или «Вы» (en: «Reply to %@»)
        static func composerReplyTo(_ arg1: String) -> String { Localizer.format("chat.composer.replyTo", arg1) }
        /// Чат: VoiceOver кнопки «Отправить» (en: «Send»)
        static var composerSend: String { Localizer.string("chat.composer.send") }
        /// Чат: разделитель дня — сегодня (en: «Today»)
        static var dayToday: String { Localizer.string("chat.day.today") }
        /// Чат: разделитель дня — вчера (en: «Yesterday»)
        static var dayYesterday: String { Localizer.string("chat.day.yesterday") }
        /// Чат: удалить у всех (en: «Delete for everyone»)
        static var deleteForEveryone: String { Localizer.string("chat.delete.forEveryone") }
        /// Чат: удалить у меня (en: «Delete for me»)
        static var deleteForMe: String { Localizer.string("chat.delete.forMe") }
        /// Чат: вопрос удаления сообщения (en: «Delete message?»)
        static var deleteTitle: String { Localizer.string("chat.delete.title") }
        /// Чат: срок исчезающих — 1 день (en: «1 day»)
        static var disappearDay: String { Localizer.string("chat.disappear.day") }
        /// Чат: подпись листа выбора таймера исчезающих (ADR-075: работает только у свежих версий) (en: «New messages in this chat will disappear for everyone after the chosen time. Works if t…»)
        static var disappearHint: String { Localizer.string("chat.disappear.hint") }
        /// Чат: срок исчезающих — 30 дней (en: «30 days»)
        static var disappearMonth: String { Localizer.string("chat.disappear.month") }
        /// Чат: срок исчезающих — выключено (en: «Off»)
        static var disappearOff: String { Localizer.string("chat.disappear.off") }
        /// Чат: строка в ленте — собеседник/участник выключил таймер; аргумент — имя (en: «%1$@ turned off disappearing messages»)
        static func disappearOffPeer(_ arg1: String) -> String { Localizer.format("chat.disappear.offPeer", arg1) }
        /// Чат: строка в ленте — таймер выключен, автор неизвестен (en: «Disappearing messages are off»)
        static var disappearOffUnknown: String { Localizer.string("chat.disappear.offUnknown") }
        /// Чат: строка в ленте — я выключил таймер (en: «You turned off disappearing messages»)
        static var disappearOffYou: String { Localizer.string("chat.disappear.offYou") }
        /// Чат: строка в ленте — собеседник/участник включил таймер; аргументы — имя и срок (en: «%1$@ turned on disappearing messages: %2$@»)
        static func disappearOnPeer(_ arg1: String, _ arg2: String) -> String { Localizer.format("chat.disappear.onPeer", arg1, arg2) }
        /// Чат: строка в ленте — таймер включён, автор неизвестен; аргумент — срок (en: «Disappearing messages: %1$@»)
        static func disappearOnUnknown(_ arg1: String) -> String { Localizer.format("chat.disappear.onUnknown", arg1) }
        /// Чат: строка в ленте — я включил таймер; аргумент — срок (en: «You turned on disappearing messages: %1$@»)
        static func disappearOnYou(_ arg1: String) -> String { Localizer.format("chat.disappear.onYou", arg1) }
        /// Чат (C-0068): пункт меню чата, строка инфо группы и заголовок листа выбора таймера исчезающих (en: «Disappearing messages»)
        static var disappearTitle: String { Localizer.string("chat.disappear.title") }
        /// Чат: срок исчезающих — 7 дней (en: «7 days»)
        static var disappearWeek: String { Localizer.string("chat.disappear.week") }
        /// Чат: пустая лента, когда сообщения включены (en: «No messages yet — write or call, and the history will appear here»)
        static var empty: String { Localizer.string("chat.empty") }
        /// Чат: не отправлено — контакт у меня в блоке (en: «Not sent — unblock this contact to write»)
        static var failureBlocked: String { Localizer.string("chat.failure.blocked") }
        /// Чат: не отправлено — контакт удалил свои данные (en: «Not sent — the contact deleted their data»)
        static var failureDeleted: String { Localizer.string("chat.failure.deleted") }
        /// Чат: сообщения выключены на сервере (en: «Messages are temporarily unavailable»)
        static var failureOff: String { Localizer.string("chat.failure.off") }
        /// Чат: не отправлено — собеседнику нужно обновить приложение (en: «Not sent — the other person needs to update Inly»)
        static var failureOutdated: String { Localizer.string("chat.failure.outdated") }
        /// Чат: не отправлено — модерация (en: «Not sent — the message breaks the rules»)
        static var failureRejected: String { Localizer.string("chat.failure.rejected") }
        /// Чат: под неотправленным — повторить касанием (en: «Not sent — tap to try again»)
        static var failureRetry: String { Localizer.string("chat.failure.retry") }
        /// Чат: слишком длинное сообщение (en: «The message is too long — shorten it»)
        static var failureTooLong: String { Localizer.string("chat.failure.tooLong") }
        /// Чат: слишком много сообщений подряд (en: «Too many messages — try again in a minute»)
        static var failureTooMany: String { Localizer.string("chat.failure.tooMany") }
        /// Чат: лист «Переслать» — других контактов нет (en: «No other contacts yet»)
        static var forwardEmpty: String { Localizer.string("chat.forward.empty") }
        /// Чат: лист «Переслать» — заголовок (en: «Forward to»)
        static var forwardTitle: String { Localizer.string("chat.forward.title") }
        /// Чат: шапка — был(а) в сети; аргумент — дата и время (en: «last seen %@»)
        static func headerLastSeen(_ arg1: String) -> String { Localizer.format("chat.header.lastSeen", arg1) }
        /// Чат: шапка — собеседник в сети (en: «online»)
        static var headerOnline: String { Localizer.string("chat.header.online") }
        /// Чат: шапка и строка чата — собеседник печатает (en: «typing…»)
        static var headerTyping: String { Localizer.string("chat.header.typing") }
        /// Чат: превью ссылки — крестик на плашке над полем ввода (C-0053) (en: «Remove link preview»)
        static var linkPreviewDismiss: String { Localizer.string("chat.linkPreview.dismiss") }
        /// Чат: превью ссылки — плашка над полем ввода, пока страница грузится (C-0053) (en: «Loading preview…»)
        static var linkPreviewLoading: String { Localizer.string("chat.linkPreview.loading") }
        /// Чат: превью ссылки — VoiceOver касания карточки в пузыре: открыть ссылку (C-0053) (en: «Open link»)
        static var linkPreviewOpen: String { Localizer.string("chat.linkPreview.open") }
        /// Чат: свайп — убрать в архив (en: «Archive»)
        static var listArchive: String { Localizer.string("chat.list.archive") }
        /// Список чатов: раздел «Архив» (en: «Archived»)
        static var listArchiveTitle: String { Localizer.string("chat.list.archiveTitle") }
        /// Чат: свайп — удалить чат (en: «Delete»)
        static var listDelete: String { Localizer.string("chat.list.delete") }
        /// Список чатов: кнопка подтверждения «Удалить чат» (en: «Delete chat»)
        static var listDeleteConfirm: String { Localizer.string("chat.list.deleteConfirm") }
        /// Список чатов: пояснение к удалению чата (en: «The contact and the chat history will be removed from this iPhone. If they write again,…»)
        static var listDeleteMessage: String { Localizer.string("chat.list.deleteMessage") }
        /// Список чатов: вопрос «Удалить чат с …?» (en: «Delete chat with %@?»)
        static func listDeleteTitle(_ arg1: String) -> String { Localizer.format("chat.list.deleteTitle", arg1) }
        /// Список чатов: действие не удалось (en: «Couldn’t change the chat. Check the connection and try again.»)
        static var listFailed: String { Localizer.string("chat.list.failed") }
        /// Чат: свайп — без звука (сообщения без уведомлений) (en: «Mute»)
        static var listMute: String { Localizer.string("chat.list.mute") }
        /// Чат: VoiceOver — чат без звука (en: «Muted»)
        static var listMuted: String { Localizer.string("chat.list.muted") }
        /// Список чатов: кнопка «+» (меню «Добавить контакт» / «Позвонить по ссылке») (en: «New chat»)
        static var listNewChat: String { Localizer.string("chat.list.newChat") }
        /// Чат: свайп — закрепить чат вверху списка (en: «Pin»)
        static var listPin: String { Localizer.string("chat.list.pin") }
        /// Список чатов: нельзя закрепить больше N чатов (en: «You can pin up to %d chats»)
        static func listPinLimit(_ arg1: Int) -> String { Localizer.format("chat.list.pinLimit", arg1) }
        /// Чат: VoiceOver — чат закреплён (en: «Pinned»)
        static var listPinned: String { Localizer.string("chat.list.pinned") }
        /// Вкладка и заголовок списка чатов (как в WhatsApp; владелец 15.10) (en: «Chats»)
        static var listTitle: String { Localizer.string("chat.list.title") }
        /// Чат: вернуть из архива в список (en: «Unarchive»)
        static var listUnarchive: String { Localizer.string("chat.list.unarchive") }
        /// Чат: свайп — снова со звуком (en: «Unmute»)
        static var listUnmute: String { Localizer.string("chat.list.unmute") }
        /// Чат: свайп — открепить (en: «Unpin»)
        static var listUnpin: String { Localizer.string("chat.list.unpin") }
        /// Текст (en: «Accurate to about %d m»).
        static func locationAccuracy(_ arg1: Int) -> String { Localizer.format("chat.location.accuracy", arg1) }
        /// Текст (en: «Only an approximate place will be sent: precise location isn’t allowed.»).
        static var locationApproximate: String { Localizer.string("chat.location.approximate") }
        /// Текст (en: «This chat can see where you are until %@»).
        static func locationBanner(_ arg1: String) -> String { Localizer.format("chat.location.banner", arg1) }
        /// Текст (en: «To share a place, allow location access for Inly in Settings.»).
        static var locationDenied: String { Localizer.string("chat.location.denied") }
        /// Текст (en: «Location is turned off on this phone. Turn it on in the phone settings.»).
        static var locationDisabled: String { Localizer.string("chat.location.disabled") }
        /// Текст (en: «Sharing has ended»).
        static var locationEnded: String { Localizer.string("chat.location.ended") }
        /// Текст (en: «Couldn’t send your place. Try again.»).
        static var locationFailed: String { Localizer.string("chat.location.failed") }
        /// Текст (en: «1 hour»).
        static var locationHour1: String { Localizer.string("chat.location.hour1") }
        /// Текст (en: «8 hours»).
        static var locationHours8: String { Localizer.string("chat.location.hours8") }
        /// Текст (en: «Live location»).
        static var locationLive: String { Localizer.string("chat.location.live") }
        /// Текст (en: «Share as you move»).
        static var locationLiveHeader: String { Localizer.string("chat.location.liveHeader") }
        /// Текст (en: «The place updates by itself and sharing stops when the time is up.»).
        static var locationLiveHint: String { Localizer.string("chat.location.liveHint") }
        /// Текст (en: «Me»).
        static var locationMe: String { Localizer.string("chat.location.me") }
        /// Текст (en: «📍 Live location»).
        static var locationMessageLive: String { Localizer.string("chat.location.messageLive") }
        /// Текст (en: «📍 Location»).
        static var locationMessagePoint: String { Localizer.string("chat.location.messagePoint") }
        /// Текст (en: «15 minutes»).
        static var locationMinutes15: String { Localizer.string("chat.location.minutes15") }
        /// Текст (en: «Open in maps app»).
        static var locationOpenMaps: String { Localizer.string("chat.location.openMaps") }
        /// Текст (en: «Finding where you are…»).
        static var locationSearching: String { Localizer.string("chat.location.searching") }
        /// Текст (en: «Send this place»).
        static var locationSend: String { Localizer.string("chat.location.send") }
        /// Текст (en: «Show on map»).
        static var locationShow: String { Localizer.string("chat.location.show") }
        /// Текст (en: «Show everyone»).
        static var locationShowAll: String { Localizer.string("chat.location.showAll") }
        /// Текст (en: «Share for %@»).
        static func locationStart(_ arg1: String) -> String { Localizer.format("chat.location.start", arg1) }
        /// Текст (en: «Stop sharing»).
        static var locationStop: String { Localizer.string("chat.location.stop") }
        /// Текст (en: «Location»).
        static var locationTitle: String { Localizer.string("chat.location.title") }
        /// Текст (en: «Until %@»).
        static func locationUntil(_ arg1: String) -> String { Localizer.format("chat.location.until", arg1) }
        /// Текст (en: «Updated at %@»).
        static func locationUpdated(_ arg1: String) -> String { Localizer.format("chat.location.updated", arg1) }
        /// Чат группы: список участников при наборе «@» в поле ввода (en: «Group members»)
        static var mentionSuggestions: String { Localizer.string("chat.mention.suggestions") }
        /// Чат: меню — копировать (en: «Copy»)
        static var menuCopy: String { Localizer.string("chat.menu.copy") }
        /// Чат: меню — удалить (en: «Delete»)
        static var menuDelete: String { Localizer.string("chat.menu.delete") }
        /// Чат: меню — изменить (en: «Edit»)
        static var menuEdit: String { Localizer.string("chat.menu.edit") }
        /// Чат: меню — переслать (en: «Forward»)
        static var menuForward: String { Localizer.string("chat.menu.forward") }
        /// Чат: VoiceOver меню «Ещё» в шапке (en: «More»)
        static var menuMore: String { Localizer.string("chat.menu.more") }
        /// Чат: меню — реакция (en: «React»)
        static var menuReact: String { Localizer.string("chat.menu.react") }
        /// Чат: меню — ответить (en: «Reply»)
        static var menuReply: String { Localizer.string("chat.menu.reply") }
        /// Чат: меню — пожаловаться на сообщение группы (en: «Report»)
        static var menuReport: String { Localizer.string("chat.menu.report") }
        /// Чат: меню — отправить ещё раз (en: «Send again»)
        static var menuRetry: String { Localizer.string("chat.menu.retry") }
        /// Чат: пузырь удалённого у всех сообщения (en: «This message was deleted»)
        static var messageDeleted: String { Localizer.string("chat.message.deleted") }
        /// Чат: метка пересланного сообщения (en: «Forwarded»)
        static var messageForwarded: String { Localizer.string("chat.message.forwarded") }
        /// Чат: время изменённого сообщения; аргумент — время (en: «%@ · edited»)
        static func messageMetaEdited(_ arg1: String) -> String { Localizer.format("chat.message.metaEdited", arg1) }
        /// Чат: вместо текста, если конверт сообщения не расшифровался (SealedMessagesBackend) (en: «🔒 Couldn't decrypt this message»)
        static var messageUnreadable: String { Localizer.string("chat.message.unreadable") }
        /// Чат: цитата ответа на исчезнувшее сообщение (C-0068) (en: «Message disappeared»)
        static var messageVanished: String { Localizer.string("chat.message.vanished") }
        /// Чат: разделитель перед первым непрочитанным (en: «New messages»)
        static var newMessages: String { Localizer.string("chat.newMessages") }
        /// Чат: кнопка плашки и заголовок листа со всеми закреплёнными (C-0056) (en: «Pinned messages»)
        static var pinnedAll: String { Localizer.string("chat.pinned.all") }
        /// Чат: плашка закрепа, когда закреплённых несколько; аргументы — номер текущего и сколько всего (C-0056) (en: «Pinned %1$lld of %2$lld»)
        static func pinnedPosition(_ arg1: Int, _ arg2: Int) -> String { Localizer.format("chat.pinned.position", arg1, arg2) }
        /// Чат: плашка закреплённого сообщения под шапкой (en: «Pinned message»)
        static var pinnedTitle: String { Localizer.string("chat.pinned.title") }
        /// Чат: лист закреплённых — снять все закрепы чата (C-0056) (en: «Unpin all»)
        static var pinnedUnpinAll: String { Localizer.string("chat.pinned.unpinAll") }
        /// Текст (en: «Add option»).
        static var pollAddOption: String { Localizer.string("chat.poll.addOption") }
        /// Текст (en: «Anonymous poll»).
        static var pollAnon: String { Localizer.string("chat.poll.anon") }
        /// Текст (en: «No one will see who voted for what»).
        static var pollAnonHint: String { Localizer.string("chat.poll.anonHint") }
        /// Текст (en: «Stop poll»).
        static var pollClose: String { Localizer.string("chat.poll.close") }
        /// Текст (en: «Stop the poll? No one will be able to vote anymore.»).
        static var pollCloseConfirm: String { Localizer.string("chat.poll.closeConfirm") }
        /// Текст (en: «Poll closed»).
        static var pollClosed: String { Localizer.string("chat.poll.closed") }
        /// Текст (en: «New poll»).
        static var pollCreateTitle: String { Localizer.string("chat.poll.createTitle") }
        /// Текст (en: «Anonymous poll»).
        static var pollKindAnon: String { Localizer.string("chat.poll.kindAnon") }
        /// Текст (en: «Poll»).
        static var pollKindPublic: String { Localizer.string("chat.poll.kindPublic") }
        /// Текст (en: «Multiple answers»).
        static var pollMulti: String { Localizer.string("chat.poll.multi") }
        /// Текст (en: «No votes yet»).
        static var pollNoVotes: String { Localizer.string("chat.poll.noVotes") }
        /// Текст (en: «Option %lld»).
        static func pollOptionHint(_ arg1: Int) -> String { Localizer.format("chat.poll.optionHint", arg1) }
        /// Текст (en: «Options»).
        static var pollOptions: String { Localizer.string("chat.poll.options") }
        /// Текст (en: «Question»).
        static var pollQuestion: String { Localizer.string("chat.poll.question") }
        /// Текст (en: «Ask a question»).
        static var pollQuestionHint: String { Localizer.string("chat.poll.questionHint") }
        /// Текст (en: «Retract vote»).
        static var pollRetract: String { Localizer.string("chat.poll.retract") }
        /// Текст (en: «Create poll»).
        static var pollSend: String { Localizer.string("chat.poll.send") }
        /// Текст (en: «Vote»).
        static var pollVote: String { Localizer.string("chat.poll.vote") }
        /// Текст (en: «Votes»).
        static var pollVotersTitle: String { Localizer.string("chat.poll.votersTitle") }
        /// Множественное число (Localizable.stringsdict).
        static func pollVotes(_ count: Int) -> String { Localizer.plural("chat.poll.votes", count) }
        /// Текст (en: «Draft: %@»).
        static func previewDraft(_ arg1: String) -> String { Localizer.format("chat.preview.draft", arg1) }
        /// Текст (en: «Sticker %@»).
        static func previewSticker(_ arg1: String) -> String { Localizer.format("chat.preview.sticker", arg1) }
        /// Список чатов: превью своего сообщения; аргумент — начало текста (en: «You: %@»)
        static func previewYou(_ arg1: String) -> String { Localizer.format("chat.preview.you", arg1) }
        /// Текст (en: «Pick a time from one minute to 30 days ahead.»).
        static var scheduleBadTime: String { Localizer.string("chat.schedule.badTime") }
        /// Текст (en: «Schedule»).
        static var scheduleConfirm: String { Localizer.string("chat.schedule.confirm") }
        /// Текст (en: «The message will be sent at the chosen time, even if your phone is off.»).
        static var scheduleHint: String { Localizer.string("chat.schedule.hint") }
        /// Текст (en: «Pick date and time»).
        static var schedulePick: String { Localizer.string("chat.schedule.pick") }
        /// Отложенные сообщения (C-0069, ADR-076); ru — на «ты» (ERR-0111) (en: «Send later»)
        static var scheduleSendLater: String { Localizer.string("chat.schedule.sendLater") }
        /// Текст (en: «When to send?»).
        static var scheduleTitle: String { Localizer.string("chat.schedule.title") }
        /// Текст (en: «Today at %@»).
        static func scheduleTodayAt(_ arg1: String) -> String { Localizer.format("chat.schedule.todayAt", arg1) }
        /// Текст (en: «Tomorrow at %@»).
        static func scheduleTomorrowAt(_ arg1: String) -> String { Localizer.format("chat.schedule.tomorrowAt", arg1) }
        /// Текст (en: «The message has already been sent.»).
        static var scheduledAlready: String { Localizer.string("chat.scheduled.already") }
        /// Текст (en: «Sends %@»).
        static func scheduledAt(_ arg1: String) -> String { Localizer.format("chat.scheduled.at", arg1) }
        /// Текст (en: «Scheduled: %d»).
        static func scheduledBar(_ arg1: Int) -> String { Localizer.format("chat.scheduled.bar", arg1) }
        /// Текст (en: «Change time»).
        static var scheduledChangeTime: String { Localizer.string("chat.scheduled.changeTime") }
        /// Текст (en: «Delete»).
        static var scheduledDelete: String { Localizer.string("chat.scheduled.delete") }
        /// Текст (en: «Send now»).
        static var scheduledSendNow: String { Localizer.string("chat.scheduled.sendNow") }
        /// Текст (en: «Scheduled messages»).
        static var scheduledTitle: String { Localizer.string("chat.scheduled.title") }
        /// Чат: меню шапки — поиск по сообщениям (en: «Search»)
        static var searchAction: String { Localizer.string("chat.search.action") }
        /// Чат: поиск ничего не нашёл (en: «Nothing found»)
        static var searchEmpty: String { Localizer.string("chat.search.empty") }
        /// Чат: поле поиска по сообщениям (en: «Search in chat»)
        static var searchPrompt: String { Localizer.string("chat.search.prompt") }
        /// Текст (en: «Add item»).
        static var shoppingAdd: String { Localizer.string("chat.shopping.add") }
        /// Текст (en: «Bought»).
        static var shoppingBought: String { Localizer.string("chat.shopping.bought") }
        /// Текст (en: «Mark as bought»).
        static var shoppingCheck: String { Localizer.string("chat.shopping.check") }
        /// Текст (en: «What do we need?»).
        static var shoppingEmpty: String { Localizer.string("chat.shopping.empty") }
        /// Текст (en: «Everyone in this group can add items and check them off.»).
        static var shoppingHint: String { Localizer.string("chat.shopping.hint") }
        /// Текст (en: «Use up to %lld characters.»).
        static func shoppingLimit(_ arg1: Int) -> String { Localizer.format("chat.shopping.limit", arg1) }
        /// Текст (en: «To buy»).
        static var shoppingNeed: String { Localizer.string("chat.shopping.need") }
        /// Текст (en: «Some changes haven’t synced yet.»).
        static var shoppingPending: String { Localizer.string("chat.shopping.pending") }
        /// Текст (en: «Milk, 2 L»).
        static var shoppingPrompt: String { Localizer.string("chat.shopping.prompt") }
        /// Текст (en: «Remove “%@” for everyone?»).
        static func shoppingRemove(_ arg1: String) -> String { Localizer.format("chat.shopping.remove", arg1) }
        /// Текст (en: «Syncing…»).
        static var shoppingSending: String { Localizer.string("chat.shopping.sending") }
        /// Текст (en: «The chat timer doesn’t apply to this list.»).
        static var shoppingTimer: String { Localizer.string("chat.shopping.timer") }
        /// Общий список покупок группы (C-0112) (en: «Shopping list»)
        static var shoppingTitle: String { Localizer.string("chat.shopping.title") }
        /// Текст (en: «Move back to the list»).
        static var shoppingUncheck: String { Localizer.string("chat.shopping.uncheck") }
        /// Чат: VoiceOver — доставлено (en: «Delivered»)
        static var statusDelivered: String { Localizer.string("chat.status.delivered") }
        /// Чат: VoiceOver — не отправлено (en: «Not sent»)
        static var statusFailed: String { Localizer.string("chat.status.failed") }
        /// Чат: VoiceOver — прочитано (en: «Read»)
        static var statusRead: String { Localizer.string("chat.status.read") }
        /// Чат: VoiceOver — сообщение отправляется (en: «Sending»)
        static var statusSending: String { Localizer.string("chat.status.sending") }
        /// Чат: VoiceOver — отправлено (en: «Sent»)
        static var statusSent: String { Localizer.string("chat.status.sent") }
        /// Текст (en: «Stickers»).
        static var stickerButton: String { Localizer.string("chat.sticker.button") }
        /// Текст (en: «Add a sticker»).
        static var stickerOwnAdd: String { Localizer.string("chat.sticker.ownAdd") }
        /// Текст (en: «Added to your stickers»).
        static var stickerOwnAdded: String { Localizer.string("chat.sticker.ownAdded") }
        /// Текст (en: «New sticker»).
        static var stickerOwnEditor: String { Localizer.string("chat.sticker.ownEditor") }
        /// Текст (en: «Emoji for this sticker»).
        static var stickerOwnEmoji: String { Localizer.string("chat.sticker.ownEmoji") }
        /// Текст (en: «Turn any photo into a sticker. Tap plus and pick one.»).
        static var stickerOwnEmpty: String { Localizer.string("chat.sticker.ownEmpty") }
        /// Текст (en: «Could not save this sticker»).
        static var stickerOwnFailed: String { Localizer.string("chat.sticker.ownFailed") }
        /// Текст (en: «Drag the photo and pinch to zoom»).
        static var stickerOwnHint: String { Localizer.string("chat.sticker.ownHint") }
        /// Текст (en: «Add to my stickers»).
        static var stickerOwnKeep: String { Localizer.string("chat.sticker.ownKeep") }
        /// Текст (en: «Delete sticker»).
        static var stickerOwnRemove: String { Localizer.string("chat.sticker.ownRemove") }
        /// Текст (en: «It disappears from your stickers. Messages you already sent stay as they are.»).
        static var stickerOwnRemoveText: String { Localizer.string("chat.sticker.ownRemoveText") }
        /// Текст (en: «Shape»).
        static var stickerOwnShape: String { Localizer.string("chat.sticker.ownShape") }
        /// Текст (en: «Circle»).
        static var stickerOwnShapeCircle: String { Localizer.string("chat.sticker.ownShapeCircle") }
        /// Текст (en: «Whole»).
        static var stickerOwnShapeFull: String { Localizer.string("chat.sticker.ownShapeFull") }
        /// Текст (en: «Square»).
        static var stickerOwnShapeSquare: String { Localizer.string("chat.sticker.ownShapeSquare") }
        /// Текст (en: «My stickers»).
        static var stickerOwnTitle: String { Localizer.string("chat.sticker.ownTitle") }
        /// Текст (en: «Zoom»).
        static var stickerOwnZoom: String { Localizer.string("chat.sticker.ownZoom") }
        /// Текст (en: «Recent»).
        static var stickerRecent: String { Localizer.string("chat.sticker.recent") }
        /// Текст (en: «Inly needs access to the camera and microphone to record a video message»).
        static var videoNoteCameraDenied: String { Localizer.string("chat.videoNote.cameraDenied") }
        /// Текст (en: «Switch camera»).
        static var videoNoteFlipCamera: String { Localizer.string("chat.videoNote.flipCamera") }
        /// Текст (en: «Video message»).
        static var videoNoteLabel: String { Localizer.string("chat.videoNote.label") }
        /// Текст (en: «Pause video message»).
        static var videoNotePause: String { Localizer.string("chat.videoNote.pause") }
        /// Текст (en: «Play video message»).
        static var videoNotePlay: String { Localizer.string("chat.videoNote.play") }
        /// Текст (en: «Hold to record a video message»).
        static var videoNoteRecord: String { Localizer.string("chat.videoNote.record") }
        /// Текст (en: «Tap to switch to video message»).
        static var videoNoteSwitchToVideo: String { Localizer.string("chat.videoNote.switchToVideo") }
        /// Текст (en: «Tap to switch to voice message»).
        static var videoNoteSwitchToVoice: String { Localizer.string("chat.videoNote.switchToVoice") }
        /// Во время разговора или звонка голосовое не записать и не прослушать (en: «Voice messages can't be recorded or played during a conversation or call»)
        static var voiceBusy: String { Localizer.string("chat.voice.busy") }
        /// Запись голосового: замок — без удержания (VoiceOver) (en: «Record hands-free»)
        static var voiceLock: String { Localizer.string("chat.voice.lock") }
        /// Нет доступа к микрофону для голосового (en: «Allow the microphone in Settings to record voice messages»)
        static var voiceMicDenied: String { Localizer.string("chat.voice.micDenied") }
        /// Голосовое: пауза (VoiceOver) (en: «Pause»)
        static var voicePause: String { Localizer.string("chat.voice.pause") }
        /// Голосовое: слушать (VoiceOver) (en: «Play»)
        static var voicePlay: String { Localizer.string("chat.voice.play") }
        /// Микрофон композера: подпись VoiceOver и подсказка короткого касания (en: «Hold to record a voice message»)
        static var voiceRecord: String { Localizer.string("chat.voice.record") }
        /// Запись голосового: влево — отмена (en: «Slide to cancel»)
        static var voiceSlideCancel: String { Localizer.string("chat.voice.slideCancel") }
        /// Голосовое: скорость (%@ — число, «1,5») (en: «%@×»)
        static func voiceSpeed(_ arg1: String) -> String { Localizer.format("chat.voice.speed", arg1) }
        /// Чат: «Вы» в цитате ответа и полоске «Ответ …» (en: «You»)
        static var you: String { Localizer.string("chat.you") }
    }

    /// список чатов (C-0052).
    enum Chats {
        /// Список чатов: значок «@» — в группе меня упомянули в непрочитанном (en: «Mention»)
        static var mentionBadge: String { Localizer.string("chats.mention.badge") }
    }

    /// Общее: кнопки, статусы, подписи, повторяющиеся на разных экранах.
    enum Common {
        /// «Отмена» — SettingsMyDataSection (en: «Cancel»)
        static var actionCancel: String { Localizer.string("common.action.cancel") }
        /// «Очистить» — ConversationNotesCard, ConversationTranscriptCard (en: «Clear»)
        static var actionClear: String { Localizer.string("common.action.clear") }
        /// «Закрыть» — PaywallScreen, CarPlayAlertAction+Display (en: «Close»)
        static var actionClose: String { Localizer.string("common.action.close") }
        /// «Удалить» — SettingsMyDataSection (en: «Delete»)
        static var actionDelete: String { Localizer.string("common.action.delete") }
        /// «Готово» — SettingsScreen (en: «Done»)
        static var actionDone: String { Localizer.string("common.action.done") }
        /// «Далее» — OnboardingViewModel (en: «Next»)
        static var actionNext: String { Localizer.string("common.action.next") }
        /// «Нет подключения к интернету.» — BackendSessionClient, DirectOpenAISessionClient, RealtimeSession (en: «No internet connection.»)
        static var errorNoInternet: String { Localizer.string("common.error.noInternet") }
        /// «Конфиденциальность» — ConsentViewModel, PaywallScreen, SettingsPrivacySection (en: «Privacy»)
        static var linkPrivacy: String { Localizer.string("common.link.privacy") }
        /// «Настройки» — ConversationHeader, SettingsScreen, TranslatorHeaderView, TranslatorViewModel (en: «Settings»)
        static var screenSettings: String { Localizer.string("common.screen.settings") }
    }

    /// Вкладка «Общение»: список, пустое состояние, недавние (2.0).
    enum Communication {
        /// Кнопка «Добавить контакт» (en: «Add a contact»)
        static var actionAddContact: String { Localizer.string("communication.action.addContact") }
        /// Кнопка «Позвонить по ссылке» — CommunicationEmptyView, CommunicationActionsView (en: «Call by link»)
        static var actionCallByLink: String { Localizer.string("communication.action.callByLink") }
        /// Кнопка «Повторить» в карточке ошибки (en: «Try again»)
        static var actionRetry: String { Localizer.string("communication.action.retry") }
        /// Лента контакта: входящий звонок (en: «Incoming call»)
        static var chatCallIncoming: String { Localizer.string("communication.chat.callIncoming") }
        /// VoiceOver: кнопка звонка в шапке экрана контакта (en: «Call»)
        static var chatCallLabel: String { Localizer.string("communication.chat.callLabel") }
        /// Лента контакта: исходящий звонок (en: «Outgoing call»)
        static var chatCallOutgoing: String { Localizer.string("communication.chat.callOutgoing") }
        /// Экран контакта: история пуста (en: «No calls yet — make a call and the history will appear here»)
        static var chatEmpty: String { Localizer.string("communication.chat.empty") }
        /// Экран контакта: кнопка «Инфо» (карточка контакта) (en: «Info»)
        static var chatInfo: String { Localizer.string("communication.chat.info") }
        /// Чат контакта: кнопка «Видеозвонок» в шапке (VoiceOver) (en: «Video call»)
        static var chatVideoLabel: String { Localizer.string("communication.chat.videoLabel") }
        /// Подпись контакта: заблокирован (en: «Blocked»)
        static var contactBlocked: String { Localizer.string("communication.contact.blocked") }
        /// Подпись контакта: собеседник удалил свои данные (en: «Deleted their data»)
        static var contactDeleted: String { Localizer.string("communication.contact.deleted") }
        /// Подпись контакта: давно не в сети (> 14 дней) — подсказка про новый QR (en: «Not online for a while — ask for a new QR code»)
        static var contactSeenLongAgo: String { Localizer.string("communication.contact.seenLongAgo") }
        /// Подпись контакта: был в сети недавно (en: «Online recently»)
        static var contactSeenRecently: String { Localizer.string("communication.contact.seenRecently") }
        /// Контакт без метки (en: «Inly contact»)
        static var contactUnnamed: String { Localizer.string("communication.contact.unnamed") }
        /// Пустое состояние: подзаголовок (en: «Add your people with a link or QR code»)
        static var emptySubtitle: String { Localizer.string("communication.empty.subtitle") }
        /// Пустое состояние вкладки: заголовок — CommunicationEmptyView (en: «Your chats will appear here»)
        static var emptyTitle: String { Localizer.string("communication.empty.title") }
        /// Карточка: список не загрузился (en: «Couldn't load your contacts.»)
        static var loadFailed: String { Localizer.string("communication.loadFailed") }
        /// Ошибка: нет права на контакты — ContactDetailViewModel (en: «No access to contacts — allow it in phone settings»)
        static var phoneContactsDenied: String { Localizer.string("communication.phoneContacts.denied") }
        /// Пункт выбора: добавить к выбранному контакту телефона (en: «Add to existing contact»)
        static var phoneContactsExisting: String { Localizer.string("communication.phoneContacts.existing") }
        /// Ошибка: запись в Контакты не удалась — ContactDetailViewModel (en: «Couldn't save to contacts»)
        static var phoneContactsFailed: String { Localizer.string("communication.phoneContacts.failed") }
        /// Пункт выбора: записать новым контактом телефона (en: «New contact»)
        static var phoneContactsNew: String { Localizer.string("communication.phoneContacts.new") }
        /// Строка карточки контакта «Сохранить в контакты» (C-0018) — ContactDetailSheet (en: «Save to contacts»)
        static var phoneContactsSave: String { Localizer.string("communication.phoneContacts.save") }
        /// Строка «Убрать из контактов телефона»: контакт уже записан — ContactDetailSheet (en: «Remove from phone contacts»)
        static var phoneContactsUnlink: String { Localizer.string("communication.phoneContacts.unlink") }
        /// «Вам не смогут дозвониться — разрешите уведомления Inly» — Предупреждение вкладки «Чаты»: iOS запретила уведомления и VoIP нет — входящий не дойдёт — CommunicationScreen.reachabilityBanner (en: «People can't reach you — allow notifications for Inly»)
        static var readinessUnreachable: String { Localizer.string("communication.readiness.unreachable") }
        /// Недавние: подпись «дата · длительность»; аргументы — дата и длительность (en: «%1$@ · %2$@»)
        static func recentDetail(_ arg1: String, _ arg2: String) -> String { Localizer.format("communication.recent.detail", arg1, arg2) }
        /// Недавние: входящий; аргумент — имя (en: «From %@»)
        static func recentIncoming(_ arg1: String) -> String { Localizer.format("communication.recent.incoming", arg1) }
        /// Недавние: не дозвонились (en: «No answer»)
        static var recentNotAnswered: String { Localizer.string("communication.recent.notAnswered") }
        /// Недавние: исходящий контакту; аргумент — имя (en: «To %@»)
        static func recentOutgoing(_ arg1: String) -> String { Localizer.format("communication.recent.outgoing", arg1) }
        /// Недавние: исходящий по ссылке (en: «Call by link»)
        static var recentOutgoingLink: String { Localizer.string("communication.recent.outgoingLink") }
        /// Поле поиска по чатам и сообщениям (en: «Search chats and messages»)
        static var searchPrompt: String { Localizer.string("communication.search.prompt") }
        /// Заголовок секции «Контакты» (en: «Contacts»)
        static var sectionContacts: String { Localizer.string("communication.section.contacts") }
        /// Заголовок секции «Сообщения» в поиске (C-0045) (en: «Messages»)
        static var sectionMessages: String { Localizer.string("communication.section.messages") }
        /// Конфиденциальность: «был(а) в сети» и «в сети» (en: «Last seen & online»)
        static var settingsLastSeen: String { Localizer.string("communication.settings.lastSeen") }
        /// Конфиденциальность: пояснение — взаимно (en: «If you turn this off, others won’t see when you were online, and you won’t see theirs.»)
        static var settingsLastSeenFooter: String { Localizer.string("communication.settings.lastSeenFooter") }
        /// Настройки → Общение: фото профиля (en: «Profile photo»)
        static var settingsPhoto: String { Localizer.string("communication.settings.photo") }
        /// Фото профиля: выбрать из галереи (en: «Choose photo»)
        static var settingsPhotoChoose: String { Localizer.string("communication.settings.photoChoose") }
        /// Фото профиля: не сохранилось (en: «Couldn’t save the photo. Check the connection and try again.»)
        static var settingsPhotoFailed: String { Localizer.string("communication.settings.photoFailed") }
        /// Фото профиля: кто видит (en: «Your contacts see your photo, and so does the person you call by link if “Show my name”…»)
        static var settingsPhotoFooter: String { Localizer.string("communication.settings.photoFooter") }
        /// Фото профиля: удалить (en: «Remove photo»)
        static var settingsPhotoRemove: String { Localizer.string("communication.settings.photoRemove") }
        /// Настройки → Общение: переход «Конфиденциальность в чатах» (en: «Chat privacy»)
        static var settingsPrivacy: String { Localizer.string("communication.settings.privacy") }
        /// Конфиденциальность: настройки не загрузились или не сохранились (en: «Settings are unavailable — check the connection and try again.»)
        static var settingsPrivacyFailed: String { Localizer.string("communication.settings.privacyFailed") }
        /// Конфиденциальность: отчёты о прочтении (en: «Read receipts»)
        static var settingsReadReceipts: String { Localizer.string("communication.settings.readReceipts") }
        /// Конфиденциальность: пояснение к отчётам — взаимно (en: «If you turn this off, others won’t see that you read their messages, and you won’t see …»)
        static var settingsReadReceiptsFooter: String { Localizer.string("communication.settings.readReceiptsFooter") }
        /// Настройки → Общение: начинать звонок на громкой связи (en: «Start calls on speaker»)
        static var settingsStartOnSpeaker: String { Localizer.string("communication.settings.startOnSpeaker") }
        /// Пояснение к переключателю (en: «Without headphones a call starts at your ear, like a regular phone call. Turn this on t…»)
        static var settingsStartOnSpeakerFooter: String { Localizer.string("communication.settings.startOnSpeakerFooter") }
        /// Подпись вкладки «Общение» и заголовок экрана — AppTab+Display, CommunicationScreen (en: «Chats»)
        static var tabTitle: String { Localizer.string("communication.tabTitle") }
        /// Карточка: звонки выключены на сервере (features.calls = false) (en: «Calls are temporarily unavailable. Please try again later.»)
        static var unavailable: String { Localizer.string("communication.unavailable") }
    }

    /// Контакт: «Как записать?», карточка, блок, «Заблокированные» (2.0).
    enum Contact {
        /// Контакт добавлен (en: «Contact added»)
        static var added: String { Localizer.string("contact.added") }
        /// Пусто (en: «No one is blocked»)
        static var blockedEmpty: String { Localizer.string("contact.blocked.empty") }
        /// Гость по ссылке (en: «Link guest»)
        static var blockedGuest: String { Localizer.string("contact.blocked.guest") }
        /// Подпись гостя; аргумент — дата блока (en: «%@ · blocked for 24 hours»)
        static func blockedGuestDetail(_ arg1: String) -> String { Localizer.format("contact.blocked.guestDetail", arg1) }
        /// Экран «Заблокированные» — BlockedContactsScreen (en: «Blocked»)
        static var blockedTitle: String { Localizer.string("contact.blocked.title") }
        /// Кнопка «Заблокировать» (en: «Block»)
        static var detailBlock: String { Localizer.string("contact.detail.block") }
        /// Подтверждение блока (en: «They won't be able to call or message you»)
        static var detailBlockConfirm: String { Localizer.string("contact.detail.blockConfirm") }
        /// Кнопка «Позвонить» (en: «Call»)
        static var detailCall: String { Localizer.string("contact.detail.call") }
        /// Кнопка «Удалить контакт» (en: «Delete contact»)
        static var detailDelete: String { Localizer.string("contact.detail.delete") }
        /// Кнопка «Переименовать» (en: «Rename»)
        static var detailRename: String { Localizer.string("contact.detail.rename") }
        /// Кнопка «Разблокировать» (en: «Unblock»)
        static var detailUnblock: String { Localizer.string("contact.detail.unblock") }
        /// «Медиа и файлы»: пусто (en: «Photos, videos and documents from this chat will appear here»)
        static var mediaEmpty: String { Localizer.string("contact.media.empty") }
        /// «Инфо» контакта: медиа и файлы чата (en: «Media and files»)
        static var mediaTitle: String { Localizer.string("contact.media.title") }
        /// Пояснение: метка только на устройстве (en: «Only you see this name»)
        static var nameFootnote: String { Localizer.string("contact.name.footnote") }
        /// Кнопка «Сохранить» (en: «Save»)
        static var nameSave: String { Localizer.string("contact.name.save") }
        /// Поле «Как записать?» после погашения — ContactNameSheet (en: «Name this contact»)
        static var nameTitle: String { Localizer.string("contact.name.title") }
    }

    /// Демо-данные для скриншотов (только DEBUG).
    enum Demo {
        /// «Давай, в 8?» — ChatPreviewData (мой ответ на моём языке) (en: «Sure, at 8?»)
        static var chatMyLine1: String { Localizer.string("demo.chat.myLine1") }
        /// «Привет! Созвонимся вечером?» — ChatPreviewData (входящее собеседника, переведено на мой язык) (en: «Hi! Shall we call tonight?»)
        static var chatPeerLine1: String { Localizer.string("demo.chat.peerLine1") }
        /// «Отлично, до встречи!» — ChatPreviewData (входящее собеседника, переведено на мой язык) (en: «Perfect, see you later!»)
        static var chatPeerLine2: String { Localizer.string("demo.chat.peerLine2") }
    }

    /// Групповой звонок до 6 человек: экран-сетка, кнопки, отказы (C-0071, ADR-078).
    enum GroupCall {
        /// Плашка под шапкой группы: идёт звонок, меня в нём нет — «Идёт звонок · N» (ChatGroupCallBanner) (en: «Call in progress · %lld»)
        static func banner(_ arg1: Int) -> String { Localizer.format("groupCall.banner", arg1) }
        /// Кнопка «Камера» — включить или выключить свою камеру (en: «Camera»)
        static var camera: String { Localizer.string("groupCall.camera") }
        /// Кнопка звонка в шапке группы и строка ленты: звонок в группе, я в нём был (en: «Group call»)
        static var chatCall: String { Localizer.string("groupCall.chatCall") }
        /// Строка ленты группы: звонили, я не вошёл (en: «Missed group call»)
        static var chatMissed: String { Localizer.string("groupCall.chatMissed") }
        /// Плитка участника до прихода его ключа кадров — GroupCallTileView (en: «Connecting…»)
        static var connectingMember: String { Localizer.string("groupCall.connectingMember") }
        /// Отказ входа: комната не подключилась или другая ошибка сервера (en: «Couldn't connect to the call»)
        static var failed: String { Localizer.string("groupCall.failed") }
        /// Отказ входа: в комнате уже предел участников (409 group_call_full) (en: «The call already has 6 people»)
        static var full: String { Localizer.string("groupCall.full") }
        /// Кнопка плашки — войти в идущий звонок группы (en: «Join»)
        static var join: String { Localizer.string("groupCall.join") }
        /// Красная кнопка «Выйти» — выйти из звонка (en: «Leave»)
        static var leave: String { Localizer.string("groupCall.leave") }
        /// Кнопка «Микрофон» — GroupCallScreen (en: «Microphone»)
        static var mic: String { Localizer.string("groupCall.mic") }
        /// Кнопка «Динамик» — звук в динамик или в трубку (en: «Speaker»)
        static var speaker: String { Localizer.string("groupCall.speaker") }
        /// Кнопка «Сменить камеру» — передняя ↔ задняя, только при включённой камере (en: «Flip camera»)
        static var switchCamera: String { Localizer.string("groupCall.switchCamera") }
        /// Кнопка видеозвонка в шапке группы (en: «Group video call»)
        static var videoCallGroup: String { Localizer.string("groupCall.videoCallGroup") }
    }

    /// Группы: строки в списке чатов, «Новая группа», вступление по ссылке (C-0051, ADR-071).
    enum Groups {
        /// Действие «Добавить участников» (en: «Add members»)
        static var actionAddMembers: String { Localizer.string("groups.action.addMembers") }
        /// Кнопка шага 2 — вернуться к выбору контактов (en: «Back»)
        static var actionBack: String { Localizer.string("groups.action.back") }
        /// Кнопка шага 2 — создать группу (en: «Create»)
        static var actionCreate: String { Localizer.string("groups.action.create") }
        /// Действие «Удалить группу» и подтверждение удаления (en: «Delete group»)
        static var actionDelete: String { Localizer.string("groups.action.delete") }
        /// Действие «Ссылка на группу» — создать ссылку (en: «Group link»)
        static var actionInvite: String { Localizer.string("groups.action.invite") }
        /// Действие «Выйти из группы» и подтверждение выхода (en: «Leave group»)
        static var actionLeave: String { Localizer.string("groups.action.leave") }
        /// Кнопка шага 1 — перейти к названию (en: «Next»)
        static var actionNext: String { Localizer.string("groups.action.next") }
        /// Действие «Переименовать» — название группы (en: «Rename»)
        static var actionRename: String { Localizer.string("groups.action.rename") }
        /// Действие «Отозвать ссылку» (en: «Revoke link»)
        static var actionRevokeInvite: String { Localizer.string("groups.action.revokeInvite") }
        /// Кнопка «Сохранить» в окне названия (en: «Save»)
        static var actionSave: String { Localizer.string("groups.action.save") }
        /// Действие «Поделиться ссылкой» — системный лист (en: «Share link»)
        static var actionShareInvite: String { Localizer.string("groups.action.shareInvite") }
        /// Лист добавления участников: все мои контакты уже в группе (en: «All your contacts are already in the group.»)
        static var addMembersEmpty: String { Localizer.string("groups.addMembers.empty") }
        /// Лист добавления участников: заголовок (en: «Add members»)
        static var addMembersTitle: String { Localizer.string("groups.addMembers.title") }
        /// Чат группы: пустая лента (звонков в группе нет) (en: «No messages yet — write first, and the history will appear here»)
        static var chatEmpty: String { Localizer.string("groups.chat.empty") }
        /// Чат группы: меня удалили или я вышел — подпись в шапке (en: «You are no longer a member»)
        static var chatLeft: String { Localizer.string("groups.chat.left") }
        /// Чат группы: название неизвестно (меня удалили до открытия чата) (en: «Group»)
        static var chatUntitled: String { Localizer.string("groups.chat.untitled") }
        /// Пояснение к удалению группы (en: «The group and its chats disappear for every member.»)
        static var confirmDeleteMessage: String { Localizer.string("groups.confirm.deleteMessage") }
        /// Вопрос «Удалить группу?» (en: «Delete the group?»)
        static var confirmDeleteTitle: String { Localizer.string("groups.confirm.deleteTitle") }
        /// Пояснение к выходу из группы (en: «You'll stop getting messages from this group. The history stays on your phone.»)
        static var confirmLeaveMessage: String { Localizer.string("groups.confirm.leaveMessage") }
        /// Вопрос «Выйти из группы?» (en: «Leave the group?»)
        static var confirmLeaveTitle: String { Localizer.string("groups.confirm.leaveTitle") }
        /// Пояснение к удалению участника (en: «The member won't see the group's messages anymore.»)
        static var confirmRemoveMessage: String { Localizer.string("groups.confirm.removeMessage") }
        /// Вопрос «Удалить участника?» (en: «Remove the member?»)
        static var confirmRemoveTitle: String { Localizer.string("groups.confirm.removeTitle") }
        /// Пояснение к передаче владения (en: «You'll stop being the owner; the new owner manages roles and members.»)
        static var confirmTransferMessage: String { Localizer.string("groups.confirm.transferMessage") }
        /// Вопрос «Передать владение?» (en: «Transfer ownership?»)
        static var confirmTransferTitle: String { Localizer.string("groups.confirm.transferTitle") }
        /// Лист создания, шаг 1: «Кого добавить» — подпись над выбором контактов (en: «Choose who to add»)
        static var createChoose: String { Localizer.string("groups.create.choose") }
        /// Лист создания, шаг 1: нет контактов, которых можно добавить (en: «You have no contacts to add yet.»)
        static var createEmpty: String { Localizer.string("groups.create.empty") }
        /// Лист создания, шаг 2: подпись поля «Название группы» (en: «Group name»)
        static var createName: String { Localizer.string("groups.create.name") }
        /// Лист создания, шаг 2: подсказка под полем названия (en: «1–64 characters»)
        static var createNameHint: String { Localizer.string("groups.create.nameHint") }
        /// «Новая группа» — пункт меню «+» в «Чатах» и заголовок листа создания (en: «New group»)
        static var createTitle: String { Localizer.string("groups.create.title") }
        /// Отказ: не хватает роли (en: «You don't have rights in this group»)
        static var errorForbidden: String { Localizer.string("groups.error.forbidden") }
        /// Отказ: в группе уже 50 участников (en: «No more than 50 members»)
        static var errorFull: String { Localizer.string("groups.error.full") }
        /// Отказ: ссылка неверна или отозвана (en: «This link is not valid»)
        static var errorInviteInvalid: String { Localizer.string("groups.error.inviteInvalid") }
        /// Отказ: нет связи с сервером (en: «No connection to the server.»)
        static var errorNetwork: String { Localizer.string("groups.error.network") }
        /// Отказ: я больше не участник группы (en: «You're no longer a member of this group»)
        static var errorNotFound: String { Localizer.string("groups.error.notFound") }
        /// Иной отказ сервера групп (en: «Something went wrong. Try again»)
        static var errorOther: String { Localizer.string("groups.error.other") }
        /// Отказ: выход владельца без передачи владения (en: «Transfer ownership first»)
        static var errorOwnerMustTransfer: String { Localizer.string("groups.error.ownerMustTransfer") }
        /// Отказ: группы выключены на сервере (en: «Groups are unavailable right now»)
        static var errorUnavailable: String { Localizer.string("groups.error.unavailable") }
        /// Переключатель «Вступление с одобрением» (en: «Join with approval»)
        static var infoJoinApproval: String { Localizer.string("groups.info.joinApproval") }
        /// Раздел «Участники» (en: «Members»)
        static var infoMembers: String { Localizer.string("groups.info.members") }
        /// Переключатель «Без звука» — уведомления по группе (en: «Mute»)
        static var infoMute: String { Localizer.string("groups.info.mute") }
        /// Раздел «Жалобы» (en: «Reports»)
        static var infoReports: String { Localizer.string("groups.info.reports") }
        /// Раздел «Заявки» (en: «Join requests»)
        static var infoRequests: String { Localizer.string("groups.info.requests") }
        /// Лист «Инфо о группе»: заголовок (en: «Group info»)
        static var infoTitle: String { Localizer.string("groups.info.title") }
        /// Кнопка «Вступить» — войти в группу по ссылке (en: «Join»)
        static var joinJoin: String { Localizer.string("groups.join.join") }
        /// Лист вступления: проверяем ссылку (en: «Loading…»)
        static var joinLoading: String { Localizer.string("groups.join.loading") }
        /// Кнопка «Открыть чат» — я уже в группе (en: «Open chat»)
        static var joinOpen: String { Localizer.string("groups.join.open") }
        /// Заявка отправлена и ждёт одобрения админа (en: «Request sent — an admin will answer soon»)
        static var joinPending: String { Localizer.string("groups.join.pending") }
        /// Заголовок листа вступления по ссылке `/g/<код>` (en: «Join group»)
        static var joinTitle: String { Localizer.string("groups.join.title") }
        /// Подпись меню действий участника (для VoiceOver) (en: «Member actions»)
        static var memberActions: String { Localizer.string("groups.member.actions") }
        /// Участник — это я (en: «You»)
        static var memberMe: String { Localizer.string("groups.member.me") }
        /// Пункт меню «Удалить» участника (en: «Remove»)
        static var memberRemove: String { Localizer.string("groups.member.remove") }
        /// Участник, которого нет в моих контактах (en: «Member»)
        static var memberUnknown: String { Localizer.string("groups.member.unknown") }
        /// Множественное число (Localizable.stringsdict).
        static func memberCount(_ count: Int) -> String { Localizer.plural("groups.memberCount", count) }
        /// Причина жалобы: оскорбление (en: «Abuse»)
        static var reasonAbuse: String { Localizer.string("groups.reason.abuse") }
        /// Причина жалобы: другое (en: «Other»)
        static var reasonOther: String { Localizer.string("groups.reason.other") }
        /// Причина жалобы: спам (en: «Spam»)
        static var reasonSpam: String { Localizer.string("groups.reason.spam") }
        /// Окно названия группы: пояснение (en: «1–64 characters»)
        static var renameFootnote: String { Localizer.string("groups.rename.footnote") }
        /// Окно названия группы: заголовок (en: «Group name»)
        static var renameTitle: String { Localizer.string("groups.rename.title") }
        /// Жалоба: удалить сообщение (en: «Delete message»)
        static var reportDelete: String { Localizer.string("groups.report.delete") }
        /// Жалоба: отклонить (en: «Dismiss»)
        static var reportDismiss: String { Localizer.string("groups.report.dismiss") }
        /// Жалоба: удалить участника (en: «Remove member»)
        static var reportRemove: String { Localizer.string("groups.report.remove") }
        /// Жалоба отправлена владельцу и админам группы (en: «Report sent to the group admins»)
        static var reportSent: String { Localizer.string("groups.report.sent") }
        /// Заголовок листа «Пожаловаться» на сообщение группы (en: «Report»)
        static var reportTitle: String { Localizer.string("groups.report.title") }
        /// Жалоба: копию текста расшифровать не удалось (en: «Couldn't decrypt»)
        static var reportUnreadable: String { Localizer.string("groups.report.unreadable") }
        /// Кнопка заявки «Принять» (en: «Approve»)
        static var requestApprove: String { Localizer.string("groups.request.approve") }
        /// Кнопка заявки «Отклонить» (en: «Decline»)
        static var requestDecline: String { Localizer.string("groups.request.decline") }
        /// Заявка без моего контакта (en: «New member»)
        static var requestUnknown: String { Localizer.string("groups.request.unknown") }
        /// Роль «Админ» (en: «Admin»)
        static var roleAdmin: String { Localizer.string("groups.role.admin") }
        /// Пункт меню «Снять админа» (en: «Dismiss admin»)
        static var roleDismissAdmin: String { Localizer.string("groups.role.dismissAdmin") }
        /// Пункт меню «Сделать админом» (en: «Make admin»)
        static var roleMakeAdmin: String { Localizer.string("groups.role.makeAdmin") }
        /// Роль «Владелец» (en: «Owner»)
        static var roleOwner: String { Localizer.string("groups.role.owner") }
        /// Пункт меню «Передать владение» и кнопка подтверждения (en: «Transfer ownership»)
        static var roleTransfer: String { Localizer.string("groups.role.transfer") }
    }

    /// Ссылка «Общения», открытая на iPhone с Inly: ответ на звонок, «Добавить в контакты?» (2.0).
    enum Incoming {
        /// Кнопка «Ответить» (en: «Answer»)
        static var callAnswer: String { Localizer.string("incoming.call.answer") }
        /// Кнопка «Отклонить» (en: «Decline»)
        static var callDecline: String { Localizer.string("incoming.call.decline") }
        /// Звонок по ссылке: заголовок; аргумент — имя звонящего (en: «%@ is calling you via Inly»)
        static func callTitle(_ arg1: String) -> String { Localizer.format("incoming.call.title", arg1) }
        /// Звонок по ссылке без имени (en: «You're being called via Inly»)
        static var callTitleNoName: String { Localizer.string("incoming.call.titleNoName") }
        /// Кнопка «Добавить в контакты» (en: «Add to contacts»)
        static var contactAdd: String { Localizer.string("incoming.contact.add") }
        /// Приглашение: заголовок; аргумент — имя пригласившего (en: «%@ wants to add you on Inly»)
        static func contactTitle(_ arg1: String) -> String { Localizer.format("incoming.contact.title", arg1) }
        /// Приглашение без имени (en: «Add to your Inly contacts?»)
        static var contactTitleNoName: String { Localizer.string("incoming.contact.titleNoName") }
        /// Ссылка не работает — IncomingLinkSheet, отказ (en: «This link doesn't work»)
        static var failedTitle: String { Localizer.string("incoming.failedTitle") }
        /// Проверяем ссылку — IncomingLinkSheet (en: «Checking the link…»)
        static var loading: String { Localizer.string("incoming.loading") }
    }

    /// Приглашение в контакты: «Мой QR», сканер, ручной код, текст для отправки (2.0).
    enum Invite {
        /// Ошибка: приглашение не действует (en: «This invite no longer works — ask for a new one»)
        static var errorExpired: String { Localizer.string("invite.error.expired") }
        /// Ошибка: код не найден (en: «Code not found — check it and try again»)
        static var errorNotFound: String { Localizer.string("invite.error.notFound") }
        /// Ошибка: своё приглашение (en: «This is your own invitation»)
        static var errorOwn: String { Localizer.string("invite.error.own") }
        /// Ошибка: контакт не добавить (блок не называется) (en: «Couldn't add this contact»)
        static var errorUnreachable: String { Localizer.string("invite.error.unreachable") }
        /// Пояснение под вопросом подтверждения (en: «The link and the QR code will stop working.»)
        static var listConfirmMessage: String { Localizer.string("invite.list.confirmMessage") }
        /// Вопрос подтверждения отзыва (en: «Revoke this invitation?»)
        static var listConfirmTitle: String { Localizer.string("invite.list.confirmTitle") }
        /// Пустой список (en: «No active invitations»)
        static var listEmpty: String { Localizer.string("invite.list.empty") }
        /// Срок действия кода; аргумент — дата «13 окт., 14:32» (en: «Valid until %@»)
        static func listExpires(_ arg1: String) -> String { Localizer.format("invite.list.expires", arg1) }
        /// Кнопка «Мои приглашения» на вкладке «Мой QR» (en: «My invitations»)
        static var listOpen: String { Localizer.string("invite.list.open") }
        /// Текст (en: «My permanent link · revoke to get a new one»).
        static var listPersonal: String { Localizer.string("invite.list.personal") }
        /// Кнопка повтора после ошибки загрузки (en: «Try again»)
        static var listRetry: String { Localizer.string("invite.list.retry") }
        /// Кнопка «Отозвать» в строке и в подтверждении (en: «Revoke»)
        static var listRevoke: String { Localizer.string("invite.list.revoke") }
        /// Заголовок списка «Мои приглашения» — InviteListView (en: «My invitations»)
        static var listTitle: String { Localizer.string("invite.list.title") }
        /// Код приглашения для ручного ввода; аргумент — код XXXX-XXXX (en: «Code: %@»)
        static func myQRCode(_ arg1: String) -> String { Localizer.format("invite.myQR.code", arg1) }
        /// Подсказка под QR (en: «Have the other person point the camera at this code»)
        static var myQRHint: String { Localizer.string("invite.myQR.hint") }
        /// VoiceOver: QR-код приглашения (en: «QR code of your invitation»)
        static var myQRLabel: String { Localizer.string("invite.myQR.label") }
        /// Создаётся код (en: «Creating your code…»)
        static var myQRLoading: String { Localizer.string("invite.myQR.loading") }
        /// Кнопка после ввода имени (en: «Continue»)
        static var nameContinue: String { Localizer.string("invite.name.continue") }
        /// Пояснение под полем имени (en: «The other person will see this name»)
        static var nameFootnote: String { Localizer.string("invite.name.footnote") }
        /// Подсказка поля имени и запасное имя (en: «Inly user»)
        static var namePrompt: String { Localizer.string("invite.name.prompt") }
        /// Поле «Как вас называть?» (en: «Your name»)
        static var nameTitle: String { Localizer.string("invite.name.title") }
        /// Кнопка «Добавить» по коду (en: «Add»)
        static var scanAdd: String { Localizer.string("invite.scan.add") }
        /// Нет разрешения на камеру (en: «Allow the camera in Settings → Inly to scan QR codes — or enter the code below»)
        static var scanCameraDenied: String { Localizer.string("invite.scan.cameraDenied") }
        /// Подсказка в пустом поле ручного кода (формат кода; переводить не нужно) (en: «XXXX-XXXX»)
        static var scanCodePlaceholder: String { Localizer.string("invite.scan.codePlaceholder") }
        /// Подсказка сканера (en: «Point the camera at the other person's QR code»)
        static var scanHint: String { Localizer.string("invite.scan.hint") }
        /// Отсканирован не код Inly (en: «This doesn't look like an Inly code»)
        static var scanInvalid: String { Localizer.string("invite.scan.invalid") }
        /// Поле ручного ввода кода (en: «Invite code»)
        static var scanManualTitle: String { Localizer.string("invite.scan.manualTitle") }
        /// «Мой QR»: выбрать контакт iPhone и отправить ему приглашение в «Сообщениях» (en: «Send to a contact»)
        static var sendToContact: String { Localizer.string("invite.sendToContact") }
        /// Текст ссылки-звонка на языке получателя; аргумент — ссылка (en: «Join my call in Inly — no app needed: %@»)
        static func shareCallText(_ arg1: String) -> String { Localizer.format("invite.share.callText", arg1) }
        /// Текст приглашения в контакты на языке получателя; аргумент — ссылка (en: «Add me in Inly: %@»)
        static func shareContactText(_ arg1: String) -> String { Localizer.format("invite.share.contactText", arg1) }
        /// Кнопка «Поделиться ссылкой» (en: «Share link»)
        static var shareLink: String { Localizer.string("invite.shareLink") }
        /// Вкладка листа «Мой QR» (en: «My QR»)
        static var tabMyQR: String { Localizer.string("invite.tab.myQR") }
        /// Вкладка листа «Сканировать» (en: «Scan»)
        static var tabScan: String { Localizer.string("invite.tab.scan") }
        /// Подсказка: контакты привязаны к iPhone (en: «Contacts belong to your account: “Move to a new phone” or your recovery phrase takes th…»)
        static var tiedToPhone: String { Localizer.string("invite.tiedToPhone") }
        /// Заголовок листа «Добавить контакт» — InviteSheet (en: «Add a contact»)
        static var title: String { Localizer.string("invite.title") }
    }

    /// Настройки → «Связанные устройства» (C-0040, ADR-055).
    enum LinkedDevices {
        /// Отказ камеры в листе со сканером — LinkedDevicesScreen (en: «Camera access is needed.»)
        static var cameraDenied: String { Localizer.string("linkedDevices.cameraDenied") }
        /// Привязанный компьютер без имени — LinkedDevicesViewModel (en: «Computer»)
        static var computer: String { Localizer.string("linkedDevices.computer") }
        /// Отказ: код привязки устарел — LinkedDevicesViewModel (en: «The code has expired. Refresh the QR code on your computer.»)
        static var errorCodeExpired: String { Localizer.string("linkedDevices.errorCodeExpired") }
        /// Отказ: привязано 4 устройства — LinkedDevicesViewModel (en: «You can link at most 4 devices.»)
        static var errorTooMany: String { Localizer.string("linkedDevices.errorTooMany") }
        /// Пояснение под списком устройств — LinkedDevicesScreen (en: «Up to 4 devices can be linked to your account.»)
        static var footer: String { Localizer.string("linkedDevices.footer") }
        /// Когда устройство было в сети; аргумент — дата — LinkedDevicesViewModel (en: «Last seen %@»)
        static func lastSeen(_ arg1: String) -> String { Localizer.format("linkedDevices.lastSeen", arg1) }
        /// Кнопка под списком и заголовок листа со сканером — LinkedDevicesScreen (en: «Link a device»)
        static var link: String { Localizer.string("linkedDevices.link") }
        /// Когда устройство привязано; аргумент — дата — LinkedDevicesViewModel (en: «Linked %@»)
        static func linkedAt(_ arg1: String) -> String { Localizer.format("linkedDevices.linkedAt", arg1) }
        /// Кнопка при отказе камеры — LinkedDevicesScreen (en: «Open settings»)
        static var openSettings: String { Localizer.string("linkedDevices.openSettings") }
        /// Платформа привязанного телефона: Android — LinkedDevicesViewModel (en: «Android»)
        static var platformAndroid: String { Localizer.string("linkedDevices.platformAndroid") }
        /// Платформа привязанного телефона: iPhone — LinkedDevicesViewModel (en: «iPhone»)
        static var platformIos: String { Localizer.string("linkedDevices.platformIos") }
        /// Подсказка под окном сканера — LinkedDevicesScreen (en: «Open Inly on your computer and point your phone camera at the QR code.»)
        static var scanHint: String { Localizer.string("linkedDevices.scanHint") }
        /// Это устройство в списке — LinkedDevicesScreen (en: «This phone»)
        static var thisPhone: String { Localizer.string("linkedDevices.thisPhone") }
        /// Заголовок экрана и пункт Настроек — LinkedDevicesScreen, SettingsCommunicationSection (en: «Linked devices»)
        static var title: String { Localizer.string("linkedDevices.title") }
        /// Кнопка у привязанного устройства — LinkedDevicesScreen (en: «Unlink»)
        static var unlink: String { Localizer.string("linkedDevices.unlink") }
        /// Пояснение под вопросом об отвязке — LinkedDevicesScreen (en: «It will be signed out of Inly and its messages will be erased.»)
        static var unlinkConfirm: String { Localizer.string("linkedDevices.unlinkConfirm") }
        /// Вопрос об отвязке; аргумент — имя устройства — LinkedDevicesScreen (en: «Unlink %@?»)
        static func unlinkConfirmTitle(_ arg1: String) -> String { Localizer.format("linkedDevices.unlinkConfirmTitle", arg1) }
    }

    /// Раздел lock.
    enum Lock {
        /// Текст (en: «Use Face ID or Touch ID»).
        static var actionBiometric: String { Localizer.string("lock.action.biometric") }
        /// Текст (en: «Delete digit»).
        static var actionDelete: String { Localizer.string("lock.action.delete") }
        /// Текст (en: «Forgot passcode?»).
        static var actionForgot: String { Localizer.string("lock.action.forgot") }
        /// Текст (en: «Unlock Inly»).
        static var biometricReason: String { Localizer.string("lock.biometric.reason") }
        /// Текст (en: «Passcodes don't match»).
        static var errorMismatch: String { Localizer.string("lock.error.mismatch") }
        /// Текст (en: «Too many attempts. Try again in %lld s»).
        static func errorPaused(_ arg1: Int) -> String { Localizer.format("lock.error.paused", arg1) }
        /// Текст (en: «Wrong passcode. Attempts left: %lld»).
        static func errorWrong(_ arg1: Int) -> String { Localizer.format("lock.error.wrong", arg1) }
        /// Текст (en: «The passcode can't be reset. Delete and reinstall Inly — chat history on this phone wil…»).
        static var forgotMessage: String { Localizer.string("lock.forgot.message") }
        /// Текст (en: «Enter current passcode»).
        static var titleCurrent: String { Localizer.string("lock.title.current") }
        /// Блокировка кодом (C-0047) (en: «Enter passcode»)
        static var titleEnter: String { Localizer.string("lock.title.enter") }
        /// Текст (en: «Create a passcode»).
        static var titleNew: String { Localizer.string("lock.title.new") }
        /// Текст (en: «Repeat the passcode»).
        static var titleRepeat: String { Localizer.string("lock.title.repeat") }
    }

    /// Онбординг (первый запуск).
    enum Onboarding {
        /// «Пропустить» — OnboardingTopBar, OnboardingViewModel (en: «Skip»)
        static var actionSkip: String { Localizer.string("onboarding.action.skip") }
        /// «Начать» — OnboardingViewModel (en: «Start»)
        static var actionStart: String { Localizer.string("onboarding.action.start") }
        /// «Аккаунт создаётся сам при первом запуске. Добавляйте своих по ссылке или QR-коду.» — OnboardingPage+Display (en: «Your account is made on first launch. Add your people with a link or a QR code.»)
        static var inviteText: String { Localizer.string("onboarding.invite.text") }
        /// «Без номера и почты» — OnboardingPage+Display (en: «No phone, no email»)
        static var inviteTitle: String { Localizer.string("onboarding.invite.title") }
        /// «Семья, друзья и коллеги в одном месте. Пишите и звоните, где бы вы ни были.» — OnboardingPage+Display (en: «Family, friends and teammates in one place. Write and call wherever you are.»)
        static var peopleText: String { Localizer.string("onboarding.people.text") }
        /// «Свои — рядом» — OnboardingPage+Display (en: «Your people, close»)
        static var peopleTitle: String { Localizer.string("onboarding.people.title") }
        /// «История хранится на ваших устройствах. Сервер держит сообщение только до доставки.» — OnboardingPage+Display (en: «History lives on your devices. The server keeps a message only until it is delivered.»)
        static var privacyText: String { Localizer.string("onboarding.privacy.text") }
        /// «Переписка — у вас» — OnboardingPage+Display (en: «Chats stay with you»)
        static var privacyTitle: String { Localizer.string("onboarding.privacy.title") }
        /// «Видеть и слышать своих в хорошем качестве. Обычный звонок, только ближе.» — OnboardingPage+Display (en: «Hear and see your people in good quality. A normal call, only closer.»)
        static var videoText: String { Localizer.string("onboarding.video.text") }
        /// «Голос и видео» — OnboardingPage+Display (en: «Voice and video»)
        static var videoTitle: String { Localizer.string("onboarding.video.title") }
    }

    /// Сообщение об ошибке в предпросмотре.
    enum Paywall {
        /// Описание ошибки в предпросмотре SettingsMyDataSection (en: «Check your internet connection and try again.»)
        static var errorUnavailable: String { Localizer.string("paywall.error.unavailable") }
    }

    /// Раздел push.
    enum Push {
        /// Пуш входящего звонка без CallKit (сервер, loc-key; ERR-0207, 12.10) — call-push.mjs (en: «Someone is calling you in Inly — open the app to answer.»)
        static var callIncoming: String { Localizer.string("push.call.incoming") }
        /// Пуш звонящему: собеседник открыл ссылку звонка (сервер, loc-key; ERR-0207) — call-push.mjs (en: «The person opened your call link — call them now?»)
        static var callLinkOpened: String { Localizer.string("push.call.linkOpened") }
        /// Пуш пропущенного звонка (сервер, loc-key; ERR-0207) — call-push.mjs (en: «Missed call in Inly.»)
        static var callMissed: String { Localizer.string("push.call.missed") }
        /// Пуш звонящему: собеседник снова на связи (сервер, loc-key; ERR-0207) — call-push.mjs (en: «Your contact is back online — call back?»)
        static var callPeerBack: String { Localizer.string("push.call.peerBack") }
        /// Кнопка «Разрешить» листа уведомлений — PushConsentScreen (en: «Allow»)
        static var consentActionAllow: String { Localizer.string("push.consent.action.allow") }
        /// Кнопка «Не сейчас» листа уведомлений — PushConsentScreen (en: «Not now»)
        static var consentActionLater: String { Localizer.string("push.consent.action.later") }
        /// Текст согласия под пунктами листа уведомлений (явное согласие на советы и новости, Guideline 4.5.4) — PushConsentScreen (en: «By tapping “Allow”, you agree to receive notifications from Inly, including tips and ne…»)
        static var consentFooter: String { Localizer.string("push.consent.footer") }
        /// Навигационный заголовок листа согласия на уведомления — PushConsentScreen (en: «Notifications»)
        static var consentNavigation: String { Localizer.string("push.consent.navigation") }
        /// Пункт листа уведомлений: отложенные звонок и сообщение — PushConsentPoint+Display (en: «New messages and calls reach you even when the screen is off.»)
        static var consentPointActions: String { Localizer.string("push.consent.point.actions") }
        /// Пункт листа уведомлений: новости редко и днём — PushConsentPoint+Display (en: «News from Inly — rarely, in the daytime, at most once a day.»)
        static var consentPointNews: String { Localizer.string("push.consent.point.news") }
        /// Пункт листа уведомлений: советы о возможностях — PushConsentPoint+Display (en: «Tips about calls and messages in Inly.»)
        static var consentPointTips: String { Localizer.string("push.consent.point.tips") }
        /// Заголовок листа согласия на уведомления (26.09, ADR-0018) — PushConsentScreen (en: «Let Inly keep you posted»)
        static var consentTitle: String { Localizer.string("push.consent.title") }
        /// Текст (en: «Someone is calling the group in Inly — open the app to join.»).
        static var group_callIncoming: String { Localizer.string("push.group_call.incoming") }
        /// Текст (en: «Missed group call in Inly.»).
        static var group_callMissed: String { Localizer.string("push.group_call.missed") }
        /// Текст (en: «You were mentioned in a group»).
        static var mentionNew: String { Localizer.string("push.mention.new") }
        /// Пуш сервера «Новое сообщение» (loc-key, без имени и текста) (en: «New message in Inly»)
        static var messageNew: String { Localizer.string("push.message.new") }
        /// Уведомление о сообщении: действие «Ответить» (en: «Reply»)
        static var messageReply: String { Localizer.string("push.message.reply") }
        /// Уведомление о сообщении: подсказка поля ответа (en: «Message»)
        static var messageReplyPlaceholder: String { Localizer.string("push.message.replyPlaceholder") }
        /// Уведомление о сообщении: кнопка поля ответа (en: «Send»)
        static var messageReplySend: String { Localizer.string("push.message.replySend") }
        /// Уведомление об отбое (en: «SOS is over, all clear»)
        static var sosOff: String { Localizer.string("push.sos.off") }
        /// Уведомление о SOS (en: «SOS! Help is needed»)
        static var sosOn: String { Localizer.string("push.sos.on") }
    }

    /// Соединение с моделью (Realtime).
    enum Realtime {
        /// Запасной текст ошибки соединения с моделью, если сервер не прислал описания. (en: «Unknown error. Try again.»)
        static var errorUnknown: String { Localizer.string("realtime.error.unknown") }
    }

    /// Резервная фраза: Настройки, создание, восстановление (C-0050, ADR-069).
    enum Recovery {
        /// Возврат без фразы: кнопка (en: «Return account»)
        static var autoAction: String { Localizer.string("recovery.auto.action") }
        /// Возврат без фразы: кнопка с именем (%@ — имя) (en: «Return: %@»)
        static func autoActionNamed(_ arg1: String) -> String { Localizer.format("recovery.auto.actionNamed", arg1) }
        /// Возврат без фразы: итог (en: «Your contacts and groups are here.»)
        static var autoDone: String { Localizer.string("recovery.auto.done") }
        /// Возврат без фразы: закрыть итог (en: «Done»)
        static var autoFinish: String { Localizer.string("recovery.auto.finish") }
        /// Возврат без фразы: пояснение (en: «We found your account in your iCloud Keychain. You can bring it back with one tap. Inly…»)
        static var autoMessage: String { Localizer.string("recovery.auto.message") }
        /// Настройки: автоматического возврата ещё нет (en: «Automatic return is not set up yet. Open Inly with an internet connection.»)
        static var autoOff: String { Localizer.string("recovery.auto.off") }
        /// Настройки: автоматический возврат включён (en: «Automatic return is on. On a new iPhone with your Apple Account and iCloud Keychain on,…»)
        static var autoOn: String { Localizer.string("recovery.auto.on") }
        /// Возврат без фразы: отказаться (en: «Start fresh»)
        static var autoSkip: String { Localizer.string("recovery.auto.skip") }
        /// Возврат без фразы: ключ больше не подходит (en: «This account was deleted or already returned on another phone.»)
        static var autoStale: String { Localizer.string("recovery.auto.stale") }
        /// Возврат без фразы: заголовок (en: «Welcome back»)
        static var autoTitle: String { Localizer.string("recovery.auto.title") }
        /// «Проверить» — кнопка шага проверки (en: «Check»)
        static var createActionSubmit: String { Localizer.string("recovery.create.action.submit") }
        /// Создание, шаг 3: неверное слово (%lld — номер слова) (en: «Wrong word %lld. Check the word and its number.»)
        static func createCheckError(_ arg1: Int) -> String { Localizer.format("recovery.create.check.error", arg1) }
        /// Включить фразу на сервере не удалось (en: «Couldn't save the phrase. Check your connection.»)
        static var createCheckFailed: String { Localizer.string("recovery.create.check.failed") }
        /// Поле проверки: подсказка в пустом поле (en: «Word»)
        static var createCheckPlaceholder: String { Localizer.string("recovery.create.check.placeholder") }
        /// Создание, шаг 3: пояснение (%@ — номера слов, «3, 7, 9») (en: «Enter words %@ to check you saved the phrase.»)
        static func createCheckText(_ arg1: String) -> String { Localizer.format("recovery.create.check.text", arg1) }
        /// Создание, шаг 3: заголовок проверки (en: «Check yourself»)
        static var createCheckTitle: String { Localizer.string("recovery.create.check.title") }
        /// Создание, шаг 4: пояснение (en: «Keep the 12 words safe — the phrase brings your account back on a new phone.»)
        static var createDoneText: String { Localizer.string("recovery.create.done.text") }
        /// Создание, шаг 4: заголовок «Готово» (en: «The phrase is created»)
        static var createDoneTitle: String { Localizer.string("recovery.create.done.title") }
        /// Создание, шаг 1: пояснение (en: «12 words bring your account back on a new phone — and your chats too, if backup is on. …»)
        static var createIntroText: String { Localizer.string("recovery.create.intro.text") }
        /// Создание, шаг 1: заголовок (en: «Save 12 words»)
        static var createIntroTitle: String { Localizer.string("recovery.create.intro.title") }
        /// Заголовок потока создания фразы (en: «Recovery phrase»)
        static var createTitle: String { Localizer.string("recovery.create.title") }
        /// Создание, шаг 2: пояснение (en: «Write them down in order on paper, or take a screenshot and keep it somewhere safe.»)
        static var createWordsText: String { Localizer.string("recovery.create.words.text") }
        /// Создание, шаг 2: заголовок со словами (en: «Your 12 words»)
        static var createWordsTitle: String { Localizer.string("recovery.create.words.title") }
        /// «У меня есть резервная фраза» — кнопка на последней странице онбординга (C-0050, Ф4b) (en: «I have a recovery phrase»)
        static var onboardingRestore: String { Localizer.string("recovery.onboarding.restore") }
        /// «Позже» — кнопка после восстановления (en: «Later»)
        static var restoreActionLater: String { Localizer.string("recovery.restore.action.later") }
        /// «Записать новую» — кнопка после восстановления (en: «Write a new one»)
        static var restoreActionNewPhrase: String { Localizer.string("recovery.restore.action.newPhrase") }
        /// «Восстановить» — главная кнопка (en: «Restore»)
        static var restoreActionRestore: String { Localizer.string("recovery.restore.action.restore") }
        /// Восстановление удалось: пояснение (en: «The old phrase no longer works — write down a new one.»)
        static var restoreDoneText: String { Localizer.string("recovery.restore.done.text") }
        /// Восстановление удалось: заголовок (en: «Account restored»)
        static var restoreDoneTitle: String { Localizer.string("recovery.restore.done.title") }
        /// Контрольная сумма не сходится (en: «Check the words and their order»)
        static var restoreErrorChecksum: String { Localizer.string("recovery.restore.error.checksum") }
        /// Введено не 12 слов (en: «Enter all 12 words»)
        static var restoreErrorCount: String { Localizer.string("recovery.restore.error.count") }
        /// Сервер: фраза не подходит или уже использована (en: «This phrase doesn't fit or has already been used»)
        static var restoreErrorInvalid: String { Localizer.string("recovery.restore.error.invalid") }
        /// Сеть или прочий отказ (en: «No connection»)
        static var restoreErrorNetwork: String { Localizer.string("recovery.restore.error.network") }
        /// Сервер: слишком много попыток (en: «Too many attempts, try again in an hour»)
        static var restoreErrorRateLimited: String { Localizer.string("recovery.restore.error.rateLimited") }
        /// Слова нет в словаре (%lld — номер слова) (en: «Check word %lld — it's not in the list»)
        static func restoreErrorWord(_ arg1: Int) -> String { Localizer.format("recovery.restore.error.word", arg1) }
        /// Восстановление: пояснение над полями (en: «Paste your recovery phrase or type its 12 words with spaces.»)
        static var restoreIntro: String { Localizer.string("recovery.restore.intro") }
        /// Подсказка в пустом поле восстановления (en: «12 words»)
        static var restorePlaceholder: String { Localizer.string("recovery.restore.placeholder") }
        /// Заголовок экрана восстановления (en: «Restore by phrase»)
        static var restoreTitle: String { Localizer.string("recovery.restore.title") }
        /// Подпись поля восстановления (%lld — номер слова) (en: «Word %lld»)
        static func restoreWord(_ arg1: Int) -> String { Localizer.format("recovery.restore.word", arg1) }
        /// «Создать фразу» — кнопка, когда фразы нет (en: «Create phrase»)
        static var settingsActionCreate: String { Localizer.string("recovery.settings.action.create") }
        /// «Выключить» — кнопка, когда фраза есть (en: «Turn off»)
        static var settingsActionDisable: String { Localizer.string("recovery.settings.action.disable") }
        /// «Создать новую» — кнопка, когда фраза есть (en: «Create a new phrase»)
        static var settingsActionRecreate: String { Localizer.string("recovery.settings.action.recreate") }
        /// Выключить не удалось (en: «Couldn't turn off the phrase. Check your connection.»)
        static var settingsDisableFailed: String { Localizer.string("recovery.settings.disable.failed") }
        /// Подтверждение «Выключить»: пояснение (en: «You won't be able to restore your account with these words.»)
        static var settingsDisableMessage: String { Localizer.string("recovery.settings.disable.message") }
        /// Подтверждение «Выключить»: заголовок (en: «Turn off the recovery phrase?»)
        static var settingsDisableTitle: String { Localizer.string("recovery.settings.disable.title") }
        /// Состояние фразы не загрузилось (en: «Couldn't load the recovery phrase. Check your connection.»)
        static var settingsFailed: String { Localizer.string("recovery.settings.failed") }
        /// Подвал раздела: что даёт фраза (C-0050) (en: «A recovery phrase is only needed to switch between iPhone and Android without your old …»)
        static var settingsFooter: String { Localizer.string("recovery.settings.footer") }
        /// «Резервная фраза» — заголовок раздела Настроек, SettingsRecoverySection (en: «Account return»)
        static var settingsHeader: String { Localizer.string("recovery.settings.header") }
        /// «Создана 3 дек. 2026» — состояние раздела, дата уже отформатирована (en: «Created %@»)
        static func settingsStatusCreated(_ arg1: String) -> String { Localizer.format("recovery.settings.status.created", arg1) }
        /// «Не создана» — состояние раздела (en: «No recovery phrase»)
        static var settingsStatusNone: String { Localizer.string("recovery.settings.status.none") }
    }

    /// Экран «Настройки».
    enum Settings {
        /// «Тёмная» — AppAppearance+Display (en: «Dark»)
        static var appearanceDarkTitle: String { Localizer.string("settings.appearance.dark.title") }
        /// «Оформление» — заголовок раздела темы, SettingsAppearanceSection (en: «Appearance»)
        static var appearanceHeader: String { Localizer.string("settings.appearance.header") }
        /// «Светлая» — AppAppearance+Display (en: «Light»)
        static var appearanceLightTitle: String { Localizer.string("settings.appearance.light.title") }
        /// «Тема» — подпись выбора темы, SettingsAppearanceSection (en: «Theme»)
        static var appearancePicker: String { Localizer.string("settings.appearance.picker") }
        /// «Системная» — тема как в системе iPhone, AppAppearance+Display (en: «System»)
        static var appearanceSystemTitle: String { Localizer.string("settings.appearance.system.title") }
        /// Автоматическая регистрация устройства и хранение токена (DEBUG) — DeveloperAppTokenSection (en: «Leave this field blank to let Inly register the device automatically. The token is stor…»)
        static var backendAppTokenFooter: String { Localizer.string("settings.backend.appToken.footer") }
        /// «Токен приложения» — DeveloperAppTokenSection (en: «App token»)
        static var backendAppTokenHeader: String { Localizer.string("settings.backend.appToken.header") }
        /// «APP_TOKEN с сервера» — DeveloperAppTokenSection (en: «APP_TOKEN from the server»)
        static var backendAppTokenPlaceholder: String { Localizer.string("settings.backend.appToken.placeholder") }
        /// «Адрес сервера Inly. Обычно менять не нужно — только для проверки на своём сервере.» — DeveloperBackendURLSection, SettingsViewModel+Developer (en: «The Inly server address. You normally don’t need to change it — only for testing on you…»)
        static var backendUrlFooter: String { Localizer.string("settings.backend.url.footer") }
        /// «Адрес backend» — DeveloperBackendURLSection (en: «Backend address»)
        static var backendUrlHeader: String { Localizer.string("settings.backend.url.header") }
        /// «Адрес должен начинаться с https:// и содержать имя сервера.» — DeveloperBackendURLSection, SettingsViewModel+Developer (en: «The address must start with https:// and contain a server name.»)
        static var backendUrlInvalid: String { Localizer.string("settings.backend.url.invalid") }
        /// Подсказка в поле адреса сервера (DEBUG): пример адреса — DeveloperBackendURLSection (en: «https://api.example.com»)
        static var backendUrlPlaceholder: String { Localizer.string("settings.backend.url.placeholder") }
        /// «Звонки» — Заголовок раздела Настроек: настройки звонков — SettingsCommunicationSection (en: «Calls»)
        static var callsHeader: String { Localizer.string("settings.calls.header") }
        /// Переустановка после удаления аккаунта — SettingsMyDataSection (en: «Your chat history is still on this device. To create a new account, delete the Inly app…»)
        static var dataAfterDeletion: String { Localizer.string("settings.data.afterDeletion") }
        /// «Удалить аккаунт» — SettingsDeleteState+Display (en: «Delete account»)
        static var dataDelete: String { Localizer.string("settings.data.delete") }
        /// Последствия удаления данных аккаунта — SettingsMyDataSection (en: «Your account, contacts, invitations and profile photo will be permanently deleted from …»)
        static var dataDeleteConfirmMessage: String { Localizer.string("settings.data.deleteConfirm.message") }
        /// «Удалить аккаунт Inly?» — SettingsMyDataSection (en: «Delete your Inly account?»)
        static var dataDeleteConfirmTitle: String { Localizer.string("settings.data.deleteConfirm.title") }
        /// «Не удалось: %@» — SettingsDeleteState+Display (en: «Failed: %@»)
        static func dataDeleteFailed(_ arg1: String) -> String { Localizer.format("settings.data.deleteFailed", arg1) }
        /// «Аккаунт удалён» — SettingsDeleteState+Display (en: «Account deleted»)
        static var dataDeleted: String { Localizer.string("settings.data.deleted") }
        /// «Удаляю…» — SettingsDeleteState+Display (en: «Deleting…»)
        static var dataDeleting: String { Localizer.string("settings.data.deleting") }
        /// Переписка на устройстве сохраняется — SettingsMyDataSection (en: «Deleting your account is permanent. Your chat history will stay on this device.»)
        static var dataFooter: String { Localizer.string("settings.data.footer") }
        /// «Мои данные» — SettingsMyDataSection (en: «My data»)
        static var dataHeader: String { Localizer.string("settings.data.header") }
        /// Нет подтверждения удаления аккаунта — SettingsViewModel (en: «Deletion unconfirmed. Tap to retry.»)
        static var dataUnconfirmed: String { Localizer.string("settings.data.unconfirmed") }
        /// «Подсказки» — SettingsHelpSection (en: «Tips»)
        static var helpHeader: String { Localizer.string("settings.help.header") }
        /// «Как пользоваться приложением» — SettingsHelpSection (en: «How to use the app»)
        static var helpOnboarding: String { Localizer.string("settings.help.onboarding") }
        /// «Оценить Inly в App Store» — SettingsHelpSection (en: «Rate Inly on the App Store»)
        static var helpRateApp: String { Localizer.string("settings.help.rateApp") }
        /// Настройки → «Конфиденциальность в чатах»: переключатель превью ссылок (C-0053) (en: «Link previews»)
        static var linkPreviews: String { Localizer.string("settings.linkPreviews") }
        /// Пояснение под переключателем: ссылку открывает сам телефон, сайт видит IP (C-0053, ADR-073) (en: «Your phone opens the link itself to build a preview: the site sees your IP address, Inl…»)
        static var linkPreviewsHint: String { Localizer.string("settings.linkPreviews.hint") }
        /// Текст (en: «Auto-lock»).
        static var lockAutoLock: String { Localizer.string("settings.lock.autoLock") }
        /// Текст (en: «Face ID or Touch ID»).
        static var lockBiometric: String { Localizer.string("settings.lock.biometric") }
        /// Текст (en: «Change passcode»).
        static var lockChange: String { Localizer.string("settings.lock.change") }
        /// Текст (en: «Inly asks for the passcode at launch and after being hidden longer than the auto-lock t…»).
        static var lockFooter: String { Localizer.string("settings.lock.footer") }
        /// Текст (en: «App lock»).
        static var lockHeader: String { Localizer.string("settings.lock.header") }
        /// Текст (en: «Passcode»).
        static var lockPasscode: String { Localizer.string("settings.lock.passcode") }
        /// Текст (en: «After 1 hour»).
        static var lockTimeout1h: String { Localizer.string("settings.lock.timeout.1h") }
        /// Текст (en: «After 1 minute»).
        static var lockTimeout1m: String { Localizer.string("settings.lock.timeout.1m") }
        /// Текст (en: «After 5 minutes»).
        static var lockTimeout5m: String { Localizer.string("settings.lock.timeout.5m") }
        /// Текст (en: «Immediately»).
        static var lockTimeoutImmediate: String { Localizer.string("settings.lock.timeout.immediate") }
        /// «Сообщения» — Заголовок раздела Настроек: перевод входящих, конфиденциальность, хранилище — SettingsCommunicationSection (en: «Messages»)
        static var messagesHeader: String { Localizer.string("settings.messages.header") }
        /// Кнопка раздела «Уведомления»: системный запрос, если iOS ещё не спрашивала — SettingsNotificationsSection (en: «Turn on notifications»)
        static var notificationsEnable: String { Localizer.string("settings.notifications.enable") }
        /// Пояснение раздела «Уведомления», когда iOS разрешает показ — SettingsViewModel (en: «Tips and news come rarely, in the daytime, at most once a day. New messages and calls a…»)
        static var notificationsFooter: String { Localizer.string("settings.notifications.footer") }
        /// Пояснение раздела «Уведомления», когда показ запрещён в настройках iOS — SettingsViewModel (en: «Notifications for Inly are turned off in the iPhone Settings.»)
        static var notificationsFooterDenied: String { Localizer.string("settings.notifications.footerDenied") }
        /// Заголовок раздела «Уведомления» в Настройках (26.09) — SettingsNotificationsSection (en: «Notifications»)
        static var notificationsHeader: String { Localizer.string("settings.notifications.header") }
        /// Кнопка раздела «Уведомления»: открыть настройки iOS — SettingsNotificationsSection (en: «Open iPhone Settings»)
        static var notificationsOpenSystemSettings: String { Localizer.string("settings.notifications.openSystemSettings") }
        /// Выключатель «Советы и новости» в Настройках — SettingsNotificationsSection (en: «Tips and news»)
        static var notificationsTips: String { Localizer.string("settings.notifications.tips") }
        /// «Политика конфиденциальности» — SettingsPrivacySection (en: «Privacy policy»)
        static var privacyPolicyLink: String { Localizer.string("settings.privacy.policyLink") }
        /// «Профиль» — Заголовок раздела Настроек: фото и имя — SettingsCommunicationSection (en: «Profile»)
        static var profileHeader: String { Localizer.string("settings.profile.header") }
        /// Текст (en: «Bold text»).
        static var readingBold: String { Localizer.string("settings.reading.bold") }
        /// Текст (en: «High contrast»).
        static var readingContrast: String { Localizer.string("settings.reading.contrast") }
        /// Текст (en: «Darker text, clear borders, no background pattern»).
        static var readingContrastHint: String { Localizer.string("settings.reading.contrastHint") }
        /// Текст (en: «Hi! Will you be home for dinner?»).
        static var readingSample: String { Localizer.string("settings.reading.sample") }
        /// Текст (en: «Text size»).
        static var readingSize: String { Localizer.string("settings.reading.size") }
        /// Текст (en: «Extra large»).
        static var readingSizeHuge: String { Localizer.string("settings.reading.sizeHuge") }
        /// Текст (en: «Large»).
        static var readingSizeLarge: String { Localizer.string("settings.reading.sizeLarge") }
        /// Текст (en: «As on phone»).
        static var readingSizeSystem: String { Localizer.string("settings.reading.sizeSystem") }
        /// Настройки (DEBUG): состояние «настроено». (en: «Done»)
        static var stateConfigured: String { Localizer.string("settings.state.configured") }
        /// «Не заполнено» — DeveloperStateSection, SettingsViewModel+Developer (en: «Not set»)
        static var stateNotConfigured: String { Localizer.string("settings.state.notConfigured") }
        /// «Состояние» — DeveloperStateSection (en: «Status»)
        static var stateTitle: String { Localizer.string("settings.state.title") }
        /// Правило автозагрузки: всегда (en: «Wi‑Fi and cellular»)
        static var storageAlways: String { Localizer.string("settings.storage.always") }
        /// Заголовок: автозагрузка вложений (en: «Auto-download»)
        static var storageAutoDownload: String { Localizer.string("settings.storage.autoDownload") }
        /// Кнопка: удалить файлы вложений с телефона (en: «Delete files»)
        static var storageClear: String { Localizer.string("settings.storage.clear") }
        /// Вопрос перед удалением файлов (en: «Delete all photos, videos and documents from chats on this iPhone? Messages stay; files…»)
        static var storageClearConfirm: String { Localizer.string("settings.storage.clearConfirm") }
        /// Автозагрузка: документы (en: «Documents»)
        static var storageDocuments: String { Localizer.string("settings.storage.documents") }
        /// Пояснение под автозагрузкой (en: «Voice messages are always downloaded. Files stay only on your phones — the server delet…»)
        static var storageFooter: String { Localizer.string("settings.storage.footer") }
        /// Правило автозагрузки: никогда (en: «Never»)
        static var storageNever: String { Localizer.string("settings.storage.never") }
        /// Автозагрузка: фото (en: «Photos»)
        static var storagePhotos: String { Localizer.string("settings.storage.photos") }
        /// Настройки → «Данные и хранилище» (Ф9b) (en: «Data and storage»)
        static var storageTitle: String { Localizer.string("settings.storage.title") }
        /// Размер файлов вложений на телефоне (en: «Files on this iPhone»)
        static var storageUsed: String { Localizer.string("settings.storage.used") }
        /// Автозагрузка: видео (en: «Videos»)
        static var storageVideos: String { Localizer.string("settings.storage.videos") }
        /// Правило автозагрузки: только Wi‑Fi (en: «Wi‑Fi only»)
        static var storageWifi: String { Localizer.string("settings.storage.wifi") }
    }

    /// Раздел simple.
    enum Simple {
        /// Текст (en: «All chats»).
        static var all: String { Localizer.string("simple.all") }
        /// Текст (en: «Opens the list of phrases.»).
        static var arrivalHint: String { Localizer.string("simple.arrivalHint") }
        /// Текст (en: «Call %@»).
        static func callName(_ arg1: String) -> String { Localizer.format("simple.callName", arg1) }
        /// Текст (en: «Choose favorites»).
        static var choose: String { Localizer.string("simple.choose") }
        /// Текст (en: «Choose people and groups to show here.»).
        static var empty: String { Localizer.string("simple.empty") }
        /// Текст (en: «Favorites»).
        static var favorites: String { Localizer.string("simple.favorites") }
        /// Текст (en: «Choose favorites in Chats. Tap Call on a large card to start an audio call.»).
        static var hint: String { Localizer.string("simple.hint") }
        /// Простой режим на устройстве (C-0114) (en: «Simple mode»)
        static var mode: String { Localizer.string("simple.mode") }
        /// Текст (en: «No chats available yet.»).
        static var none: String { Localizer.string("simple.none") }
        /// Текст (en: «Open chat»).
        static var `open`: String { Localizer.string("simple.open") }
        /// Текст (en: «Unread: %lld»).
        static func unread(_ arg1: Int) -> String { Localizer.format("simple.unread", arg1) }
    }

    /// SOS близким (C-0117).
    enum Sos {
        /// Выключатель кнопки SOS в «Чатах» (en: «SOS button in Chats»)
        static var button: String { Localizer.string("sos.button") }
        /// Пояснение выключателя (en: «Turn it off to remove the button from the main screen. SOS stays here in Settings.»)
        static var buttonHint: String { Localizer.string("sos.buttonHint") }
        /// Подпись отменённого SOS (en: «No longer needed»)
        static var cardEnded: String { Localizer.string("sos.cardEnded") }
        /// Карточка отбоя (en: «All clear, I’m OK»)
        static var cardOff: String { Localizer.string("sos.cardOff") }
        /// Карточка SOS (en: «I need help»)
        static var cardOn: String { Localizer.string("sos.cardOn") }
        /// Отсчёт (en: «Sending in %d»)
        static func countdown(_ arg1: Int) -> String { Localizer.format("sos.countdown", arg1) }
        /// Кнопка настройки (en: «Who gets the SOS»)
        static var edit: String { Localizer.string("sos.edit") }
        /// Никто не выбран (en: «Choose who gets your SOS, up to %d people.»)
        static func empty(_ arg1: Int) -> String { Localizer.format("sos.empty", arg1) }
        /// После отбоя (en: «All clear»)
        static var ended: String { Localizer.string("sos.ended") }
        /// После отбоя (en: «Letting them know you are OK.»)
        static var endedHint: String { Localizer.string("sos.endedHint") }
        /// Кнопка удержания (en: «Hold for 2 seconds»)
        static var hold: String { Localizer.string("sos.hold") }
        /// Выключатель трансляции при SOS (en: «Share live location right away»)
        static var live: String { Localizer.string("sos.live") }
        /// Пояснение трансляции (en: «The people you chose see where you are until you tap “I’m OK”, for up to 8 hours. The S…»)
        static var liveHint: String { Localizer.string("sos.liveHint") }
        /// Контактов нет (en: «Add a contact first.»)
        static var noContacts: String { Localizer.string("sos.noContacts") }
        /// Во время отсчёта (en: «Nothing has been sent yet.»)
        static var nothingSent: String { Localizer.string("sos.nothingSent") }
        /// Совет без сети (en: «Keep Inly open: it will send as soon as there is a connection. If you can, make a phone…»)
        static var offlineHint: String { Localizer.string("sos.offlineHint") }
        /// Строка в Настройках (en: «SOS to loved ones»)
        static var `open`: String { Localizer.string("sos.open") }
        /// Пояснение строки в Настройках (en: «Hold a button and the people you chose get a loud message.»)
        static var openHint: String { Localizer.string("sos.openHint") }
        /// Переключатель точки (en: «Add my location»)
        static var place: String { Localizer.string("sos.place") }
        /// Точка (en: «Location added after the SOS»)
        static var placeAdded: String { Localizer.string("sos.placeAdded") }
        /// Нет разрешения (en: «Inly has no access to your location. The SOS will go without it.»)
        static var placeDenied: String { Localizer.string("sos.placeDenied") }
        /// Пояснение точки (en: «It goes in a separate message right after the SOS. The SOS is sent even without it.»)
        static var placeHint: String { Localizer.string("sos.placeHint") }
        /// Идёт трансляция (en: «Live location is on»)
        static var placeLive: String { Localizer.string("sos.placeLive") }
        /// Точка (en: «Location not found, the SOS went without it»)
        static var placeMissing: String { Localizer.string("sos.placeMissing") }
        /// Точка (en: «Finding your location»)
        static var placeSearching: String { Localizer.string("sos.placeSearching") }
        /// Кнопка, пока SOS не отменён (en: «SOS is active»)
        static var running: String { Localizer.string("sos.running") }
        /// Отбой (en: «I’m OK»)
        static var safe: String { Localizer.string("sos.safe") }
        /// Кнопка для программы чтения с экрана (en: «Send SOS»)
        static var send: String { Localizer.string("sos.send") }
        /// Inly не вызывает службы (en: «Inly does not call emergency services. If a life is in danger, call 112 or your local n…»)
        static var services: String { Localizer.string("sos.services") }
        /// Как звучит у близких (en: «On Android the alarm sounds even in silent mode. On iPhone silent mode mutes it, so agr…»)
        static var sound: String { Localizer.string("sos.sound") }
        /// Не ушло никому (en: «The SOS has not been sent»)
        static var stateFailed: String { Localizer.string("sos.stateFailed") }
        /// Нет сети (en: «No connection. The SOS has not been sent»)
        static var stateOffline: String { Localizer.string("sos.stateOffline") }
        /// Ушло не всем (en: «Not everyone has been sent the SOS»)
        static var statePartial: String { Localizer.string("sos.statePartial") }
        /// Уходит (en: «Sending the SOS»)
        static var stateSending: String { Localizer.string("sos.stateSending") }
        /// Ушло всем (en: «SOS sent»)
        static var stateSent: String { Localizer.string("sos.stateSent") }
        /// Доставка (en: «Delivered»)
        static var statusDelivered: String { Localizer.string("sos.statusDelivered") }
        /// Доставка (en: «Not sent»)
        static var statusFailed: String { Localizer.string("sos.statusFailed") }
        /// Доставка (en: «Message deleted»)
        static var statusGone: String { Localizer.string("sos.statusGone") }
        /// Доставка (en: «Read»)
        static var statusRead: String { Localizer.string("sos.statusRead") }
        /// Доставка (en: «Sending»)
        static var statusSending: String { Localizer.string("sos.statusSending") }
        /// Доставка (en: «Sent, not delivered yet»)
        static var statusSent: String { Localizer.string("sos.statusSent") }
        /// Доставка (en: «Waiting for connection»)
        static var statusWaiting: String { Localizer.string("sos.statusWaiting") }
        /// Запасной текст отбоя (en: «SOS is over. I’m OK»)
        static var textOff: String { Localizer.string("sos.textOff") }
        /// Запасной текст SOS (en: «🆘 SOS. I need help»)
        static var textOn: String { Localizer.string("sos.textOn") }
        /// Заголовок экрана и крупная кнопка (en: «SOS»)
        static var title: String { Localizer.string("sos.title") }
        /// Кому уйдёт (en: «Will be sent to: %@»)
        static func to(_ arg1: String) -> String { Localizer.format("sos.to", arg1) }
    }

    /// Перенос на новый телефон по QR (C-0065, ADR-070).
    enum Transfer {
        /// «Перенести» — ответ на вопрос (en: «Move»)
        static var confirmAction: String { Localizer.string("transfer.confirm.action") }
        /// Вопрос перед переносом: пояснение (en: «After moving, Inly on this phone will stop working and its data can be erased.»)
        static var confirmMessage: String { Localizer.string("transfer.confirm.message") }
        /// Вопрос перед переносом: заголовок (en: «Move your account to the new phone?»)
        static var confirmTitle: String { Localizer.string("transfer.confirm.title") }
        /// «Продолжить» — закрыть перенос (en: «Continue»)
        static var `continue`: String { Localizer.string("transfer.continue") }
        /// Новый телефон: учётная запись и переписка на месте (en: «Your account and chats are on this phone.»)
        static var doneMessage: String { Localizer.string("transfer.done.message") }
        /// Новый телефон: учётная запись на месте, переписка не пришла (en: «Your account is on this phone, but the chats didn't arrive.»)
        static var doneNoHistory: String { Localizer.string("transfer.done.noHistory") }
        /// Новый телефон: заголовок «Готово» (en: «Done»)
        static var doneTitle: String { Localizer.string("transfer.done.title") }
        /// «Стереть данные на этом телефоне» (en: «Erase data on this phone»)
        static var erase: String { Localizer.string("transfer.erase") }
        /// Данные стёрты (en: «Data erased. Close the app.»)
        static var erased: String { Localizer.string("transfer.erased") }
        /// Код устарел (en: «The code has expired.»)
        static var expired: String { Localizer.string("transfer.expired") }
        /// Перенос не удался (en: «Moving failed.»)
        static var failed: String { Localizer.string("transfer.failed") }
        /// Новый телефон уже вошёл в другую учётную запись (en: «That phone is already signed in to another account.»)
        static var keyInUse: String { Localizer.string("transfer.keyInUse") }
        /// Нет связи с сервером (en: «No connection to the server.»)
        static var network: String { Localizer.string("transfer.network") }
        /// «Показать новый код» после просроченного QR (en: «Show a new code»)
        static var newQr: String { Localizer.string("transfer.newQr") }
        /// «Перенести с другого телефона» — кнопка последней страницы онбординга (en: «Move from another phone»)
        static var onboarding: String { Localizer.string("transfer.onboarding") }
        /// Переносить можно только с телефона (en: «You can only move from a phone.»)
        static var phoneOnly: String { Localizer.string("transfer.phoneOnly") }
        /// Заголовок хода переноса (en: «Moving…»)
        static var progressTitle: String { Localizer.string("transfer.progress.title") }
        /// Новый телефон: пояснение над QR (en: «On your old phone open Inly → Settings → Move to a new phone and scan this code.»)
        static var receiveMessage: String { Localizer.string("transfer.receive.message") }
        /// Новый телефон: заголовок экрана с QR (en: «Move to this phone»)
        static var receiveTitle: String { Localizer.string("transfer.receive.title") }
        /// «Повторить» после отказа (en: «Try again»)
        static var retry: String { Localizer.string("transfer.retry") }
        /// «Сканировать код» (en: «Scan code»)
        static var scan: String { Localizer.string("transfer.scan") }
        /// «Сканировать снова» после отказа (en: «Scan again»)
        static var scanAgain: String { Localizer.string("transfer.scanAgain") }
        /// Код устарел — показать новый на новом телефоне (en: «The code has expired — show a new one on the new phone.»)
        static var sendExpired: String { Localizer.string("transfer.send.expired") }
        /// Старый телефон: пояснение, что будет с учётной записью (en: «On the new phone install Inly, tap “Move from another phone” and scan the code it shows…»)
        static var sendMessage: String { Localizer.string("transfer.send.message") }
        /// Старый телефон: учётная запись теперь на новом телефоне (en: «Your account now lives on the new phone.»)
        static var sentMessage: String { Localizer.string("transfer.sent.message") }
        /// Старый телефон: заголовок «Перенесено» (en: «Moved»)
        static var sentTitle: String { Localizer.string("transfer.sent.title") }
        /// Строка Настроек: перенос на новый телефон (en: «Move to a new phone»)
        static var settingsRow: String { Localizer.string("transfer.settings.row") }
        /// Этап: перенос учётной записи (en: «Moving your account»)
        static var stageHandover: String { Localizer.string("transfer.stage.handover") }
        /// Этап: сохранение переписки на новом телефоне (en: «Saving chats on this phone»)
        static var stageImporting: String { Localizer.string("transfer.stage.importing") }
        /// Этап: старый телефон отправляет переписку (en: «Old phone is sending your chats»)
        static var stageSending: String { Localizer.string("transfer.stage.sending") }
        /// Это не код переноса (en: «This isn't a transfer code.»)
        static var wrongQr: String { Localizer.string("transfer.wrongQr") }
    }
}
