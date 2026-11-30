/*
 * PhoneContactsHost.kt
 * Inly Android · App · Системные контакты
 *
 * Что делает: собирает намерения строки «Сохранить в контакты» карточки: право на контакты (только по нажатию), выбор
 * существующего контакта системным пикером, запись и снятие связки через PhoneContacts.
 * Зачем: карточка в :features не знает ни прав, ни ContactsContract (C-0018, ADR-042).
 * Связи: ContactSheetsFactory (передаёт в ContactScreen), PhoneContacts.
 */

package chat.inly.messenger.app.contacts

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.core.R
import chat.inly.messenger.features.communication.contact.PhoneContactActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Право на контакты: чтение (касание действия, выбор) и запись. */
private val PERMISSIONS = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)

/** Что делать после выдачи права. */
private enum class PendingStep { NEW, EXISTING, UNLINK }

/** Намерения строки «Сохранить в контакты» для контакта Inly [contactId] с именем [name]. */
@Composable
fun rememberPhoneContactActions(contactId: String, name: String): PhoneContactActions {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as InlyApplication).container }
    val phone = container.phoneContacts
    val scope = rememberCoroutineScope()
    var saved by remember(contactId) { mutableStateOf(phone.isSaved(contactId)) }
    var pending by remember { mutableStateOf<PendingStep?>(null) }

    fun run(block: () -> Unit) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching(block).isSuccess }
            saved = phone.isSaved(contactId)
            container.phoneBook.refresh()
            if (!ok) Toast.makeText(context, R.string.contact_phone_failed, Toast.LENGTH_SHORT).show()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri: Uri? ->
        uri?.let { run { phone.save(contactId, name, joinWith = it) } }
    }

    val perform: (PendingStep) -> Unit = { step ->
        when (step) {
            PendingStep.NEW -> run { phone.save(contactId, name) }
            PendingStep.EXISTING -> picker.launch(null)
            PendingStep.UNLINK -> run { phone.remove(contactId) }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val step = pending
        pending = null
        if (step != null && result.values.all { it }) {
            perform(step)
        } else {
            Toast.makeText(context, R.string.contact_phone_denied, Toast.LENGTH_LONG).show()
        }
    }

    val request: (PendingStep) -> Unit = { step ->
        val granted = PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) {
            perform(step)
        } else {
            pending = step
            permission.launch(PERMISSIONS)
        }
    }

    return PhoneContactActions(
        isSaved = saved,
        onSaveNew = { request(PendingStep.NEW) },
        onSaveToExisting = { request(PendingStep.EXISTING) },
        onUnlink = { request(PendingStep.UNLINK) },
    )
}
