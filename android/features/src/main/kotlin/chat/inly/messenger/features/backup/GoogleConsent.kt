/*
 * GoogleConsent.kt
 * Inly Android · Копия переписки · Типы окна Google
 *
 * Что делает: называет два типа Android, которыми копия переписки обменивается с окном выбора аккаунта Google:
 * ожидающее окно (`PendingIntent`) и ответ окна (`Intent`).
 * Зачем: `ChatBackup` (:services) уже типизирован ими, а ViewModel по правилу R9 не импортирует Android
 * (scripts/lint.py) — псевдонимы держат нужные сигнатуры без импорта платформы в ViewModel.
 * Связи: BackupSettingsViewModel, RecoveryRestoreViewModel, BackupSettingsSection, RecoveryRestoreScreen; в ядре —
 * ChatBackup.
 */

package chat.inly.messenger.features.backup

/** Ожидающее окно Google: экран показывает его через `StartIntentSenderForResult`. */
public typealias GoogleWindow = android.app.PendingIntent

/** Ответ окна Google: выбранный аккаунт или отказ. */
public typealias GoogleConsent = android.content.Intent
