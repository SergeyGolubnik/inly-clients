/*
 * PhoneContacts.kt
 * Inly Android · App · Системные контакты
 *
 * Что делает: «Сохранить в контакты» — RawContact под аккаунтом Inly с действиями «Написать / Позвонить /
 * Видео в Inly», по выбору склеенный с существующим контактом телефона; снятие связки; разбор касания действия.
 * Зачем: собеседник Inly виден в телефонной книге, как у других мессенджеров (C-0018). Связка «контакт Inly ↔
 * RawContact» хранится только на телефоне (ADR-042), на сервер не уходит; право спрашивает экран по кнопке.
 * Связи: InlyAccountServices (аккаунт), res/xml/contacts.xml (MIME), MainActivity (касание действия).
 */

package chat.inly.messenger.app.contacts

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import chat.inly.messenger.core.R

/**
 * Что просят из карточки контакта телефона.
 *
 * @property mime MIME data-строки RawContact (res/xml/contacts.xml).
 */
enum class PhoneContactAction(val mime: String) {
    /** «Написать в Inly». */
    MESSAGE("vnd.android.cursor.item/vnd.chat.inly.message"),

    /** «Позвонить в Inly». */
    CALL("vnd.android.cursor.item/vnd.chat.inly.call"),

    /** «Видео в Inly». */
    VIDEO("vnd.android.cursor.item/vnd.chat.inly.video"),
    ;

    /** Разбор MIME. */
    companion object {
        /** Действие по MIME data-строки; `null` — не наше. */
        fun of(mime: String?): PhoneContactAction? = entries.firstOrNull { it.mime == mime }
    }
}

/**
 * Касание действия Inly в Контактах.
 *
 * @property contactId контакт Inly.
 * @property action что просят.
 */
data class PhoneContactRequest(val contactId: String, val action: PhoneContactAction)

/**
 * Карточка телефонной книги, связанная с контактом Inly.
 *
 * @property name имя в книге.
 * @property photo фото карточки (JPEG/PNG); `null` — нет.
 */
class PhoneBookCard(val name: String, val photo: ByteArray?)

/** Записи Inly в Контактах телефона. Все вызовы, кроме [requestOf], — после выдачи права на контакты. */
class PhoneContacts(private val context: Context) {
    private val links = context.getSharedPreferences(LINKS, Context.MODE_PRIVATE)
    private val resolver get() = context.contentResolver

    /**
     * Контакт Inly [contactId] уже записан в телефон этим приложением. Запись могла исчезнуть без нас (удалили в
     * Контактах, система сняла аккаунт): тогда связка забывается. Без права на чтение верим сохранённой связке.
     */
    fun isSaved(contactId: String): Boolean {
        val rawId = links.getLong(contactId, -1L).takeIf { it >= 0 } ?: return false
        val exists = runCatching {
            resolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts._ID),
                "${RawContacts._ID}=? AND ${RawContacts.DELETED}=0", arrayOf("$rawId"), null,
            )?.use { it.count > 0 }
        }.getOrNull() ?: return true
        if (!exists) remove(contactId)
        return exists
    }

    /**
     * Записывает контакт Inly [contactId] под именем [name]; [joinWith] — выбранный пользователем контакт телефона
     * (URI из системного выбора), с которым запись склеивается. Повтор заменяет прежнюю запись.
     */
    fun save(contactId: String, name: String, joinWith: Uri? = null) {
        remove(contactId)
        val account = ensureAccount()
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, account.type)
                .withValue(RawContacts.ACCOUNT_NAME, account.name)
                .withValue(RawContacts.SOURCE_ID, contactId)
                .build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, name)
                .build(),
        )
        LABELS.forEach { (action, label) ->
            ops += ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, action.mime)
                .withValue(Data.DATA1, contactId)
                .withValue(Data.DATA2, context.getString(R.string.contacts_accountAndroid))
                .withValue(Data.DATA3, context.getString(label))
                .build()
        }
        // Google Контакты прячут «Connected apps» у карточки только из записи стороннего аккаунта (ERR-0032):
        // для нового контакта рядом заводим обычную запись телефона с тем же именем и склеиваем их.
        val localIndex = if (joinWith == null) addLocalName(ops, name) else -1
        val results = resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val rawId = results.first().uri?.let(ContentUris::parseId) ?: return
        joinWith?.let { join(rawId, it) }
        val edit = links.edit().putLong(contactId, rawId)
        results.getOrNull(localIndex)?.uri?.let(ContentUris::parseId)?.let { edit.putLong(localKey(contactId), it) }
        edit.apply()
    }

    /** Добавляет в [ops] локальную запись с именем [name] и склейку с записью Inly (индекс 0); индекс записи. */
    private fun addLocalName(ops: ArrayList<ContentProviderOperation>, name: String): Int {
        val index = ops.size
        ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
            .withValue(RawContacts.ACCOUNT_TYPE, null)
            .withValue(RawContacts.ACCOUNT_NAME, null)
            .build()
        ops += ContentProviderOperation.newInsert(Data.CONTENT_URI)
            .withValueBackReference(Data.RAW_CONTACT_ID, index)
            .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
            .withValue(StructuredName.DISPLAY_NAME, name)
            .build()
        ops += ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
            .withValue(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_TOGETHER)
            .withValueBackReference(AggregationExceptions.RAW_CONTACT_ID1, index)
            .withValueBackReference(AggregationExceptions.RAW_CONTACT_ID2, 0)
            .build()
        return index
    }

    /**
     * Снимает связку: запись Inly пропадает из Контактов. Контакт телефона остаётся; созданная нами локальная
     * запись удаляется, только если в ней одно имя.
     */
    fun remove(contactId: String) {
        val rawId = links.getLong(contactId, -1L)
        if (rawId >= 0) {
            val uri = ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId).buildUpon()
                .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build()
            runCatching { resolver.delete(uri, null, null) }
        }
        links.getLong(localKey(contactId), -1L).takeIf { it >= 0 }?.let(::removeLocalIfBare)
        links.edit().remove(contactId).remove(localKey(contactId)).apply()
    }

    /** Удаляет созданную нами локальную запись [rawId], если пользователь ничего в неё не добавил, кроме имени. */
    private fun removeLocalIfBare(rawId: Long) {
        val rows = runCatching {
            resolver.query(
                Data.CONTENT_URI, arrayOf(Data._ID), "${Data.RAW_CONTACT_ID}=?", arrayOf("$rawId"), null,
            )?.use { it.count }
        }.getOrNull() ?: return
        if (rows <= 1) {
            runCatching { resolver.delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), null, null) }
        }
    }

    /**
     * Связанные контакты телефонной книги: id контакта Inly → имя и фото карточки, в которую входит запись Inly
     * (C-0018, ADR-043). Без права на чтение — пусто.
     */
    fun readLinked(): Map<String, PhoneBookCard> {
        val ids = links.all.keys.filterNot { it.endsWith(LOCAL_SUFFIX) }
        return ids.mapNotNull { contactId ->
            val rawId = links.getLong(contactId, -1L).takeIf { it >= 0 } ?: return@mapNotNull null
            runCatching { card(rawId) }.getOrNull()?.let { contactId to it }
        }.toMap()
    }

    /** Имя и фото карточки, в которую входит запись [rawId]; `null` — записи нет. */
    private fun card(rawId: Long): PhoneBookCard? {
        val contactId = resolver.query(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), arrayOf(RawContacts.CONTACT_ID),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: return null
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        val name = resolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val photo = ContactsContract.Contacts.openContactPhotoInputStream(resolver, uri, false)?.use { it.readBytes() }
        return PhoneBookCard(name, photo)
    }

    /** Касание действия Inly в Контактах из [intent]; `null` — интент не наш. */
    fun requestOf(intent: Intent?): PhoneContactRequest? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val uri = intent.data?.takeIf { it.authority == ContactsContract.AUTHORITY } ?: return null
        val row = runCatching {
            resolver.query(uri, arrayOf(Data.MIMETYPE, Data.DATA1), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) to c.getString(1) else null
            }
        }.getOrNull() ?: return null
        val action = PhoneContactAction.of(row.first) ?: return null
        val contactId = row.second?.takeIf { it.isNotBlank() } ?: return null
        return PhoneContactRequest(contactId, action)
    }

    /** Склеивает запись [rawId] с выбранным контактом [contactUri]: Контакты покажут одну карточку. */
    private fun join(rawId: Long, contactUri: Uri) {
        val contactId = runCatching {
            resolver.query(contactUri, arrayOf(ContactsContract.Contacts._ID), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else null
            }
        }.getOrNull() ?: return
        val other = resolver.query(
            RawContacts.CONTENT_URI, arrayOf(RawContacts._ID),
            "${RawContacts.CONTACT_ID}=? AND ${RawContacts._ID}<>?", arrayOf("$contactId", "$rawId"), null,
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: return
        val op = ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
            .withValue(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_TOGETHER)
            .withValue(AggregationExceptions.RAW_CONTACT_ID1, other)
            .withValue(AggregationExceptions.RAW_CONTACT_ID2, rawId)
            .build()
        runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, arrayListOf(op)) }
    }

    /** Аккаунт Inly: заводится при первой записи. */
    private fun ensureAccount(): Account {
        val manager = AccountManager.get(context)
        val account = manager.getAccountsByType(ACCOUNT_TYPE).firstOrNull()
            ?: Account(context.getString(R.string.contacts_accountAndroid), ACCOUNT_TYPE)
                .also { manager.addAccountExplicitly(it, null, null) }
        // Контакты показывают действия только синхронизируемого аккаунта; сам адаптер ничего не делает.
        runCatching {
            ContentResolver.setIsSyncable(account, ContactsContract.AUTHORITY, 1)
            ContentResolver.setSyncAutomatically(account, ContactsContract.AUTHORITY, true)
        }
        return account
    }

    private fun localKey(contactId: String) = "$contactId$LOCAL_SUFFIX"

    private companion object {
        const val LOCAL_SUFFIX = ".local"
        const val ACCOUNT_TYPE = "chat.inly.messenger"
        const val LINKS = "contact_links"
        val LABELS = listOf(
            PhoneContactAction.MESSAGE to R.string.contacts_messageAndroid,
            PhoneContactAction.CALL to R.string.contacts_callAndroid,
            PhoneContactAction.VIDEO to R.string.contacts_videoAndroid,
        )
    }
}
