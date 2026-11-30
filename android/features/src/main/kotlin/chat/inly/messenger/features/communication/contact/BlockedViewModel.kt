/*
 * BlockedViewModel.kt
 * Inly Android · Общение · Контакт · ViewModel
 *
 * Что делает: загружает «Заблокированные» с сервера, подписывает контакты их метками, гостей по ссылке — датой и
 * «блок на 24 ч», снимает блок.
 * Зачем: пользователь может разблокировать контакт (политика UGC Google Play: управление блоком внутри приложения).
 * Связи: пользуется CommunicationService и CommunicationPreferences; показывает BlockedScreen. Аналог на iOS —
 * BlockedContactsViewModel.swift.
 */

package chat.inly.messenger.features.communication.contact

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.model.BlockedRow
import chat.inly.messenger.features.communication.presentation.generalText
import chat.inly.messenger.features.communication.presentation.initialsOf
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.models.communication.BlockKind
import chat.inly.messenger.models.communication.BlockRecord
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationResult
import chat.inly.messenger.services.communication.CommunicationService
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * ViewModel «Заблокированных».
 *
 * @property communication контакты и блоки.
 * @property preferences метки контактов на телефоне.
 * @property locale язык интерфейса: формат даты блока гостя.
 */
public class BlockedViewModel(
    private val communication: CommunicationService,
    private val preferences: CommunicationPreferences,
    private val locale: () -> Locale = Locale::getDefault,
) : ViewModel() {
    /** Блоки сервера и итог загрузки; `null` — ещё не загружены. */
    private val blocks = MutableStateFlow<List<BlockRecord>?>(null)

    /** Текст ошибки последней операции. */
    private val error = MutableStateFlow<UiText?>(null)

    /** Состояние экрана. */
    public val uiState: StateFlow<BlockedUiState> = combine(blocks, preferences.prefs, error) { list, prefs, failure ->
        BlockedUiState(
            rows = list.orEmpty().map { record -> rowOf(record, prefs.names[record.contactId]) }.toImmutableList(),
            isLoaded = list != null,
            error = failure,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BlockedUiState())

    /** Экран появился: блоки загружаются с сервера. */
    public fun onAppear() {
        viewModelScope.launch { load() }
    }

    /** «Разблокировать» блок [blockId]. */
    public fun onUnblock(blockId: String) {
        viewModelScope.launch {
            when (val result = communication.unblock(blockId)) {
                is CommunicationResult.Done -> load()
                is CommunicationResult.Failed -> error.value = result.failure.generalText()
            }
        }
    }

    /** Загружает блоки; отказ остаётся текстом, прежний список не стирается. */
    private suspend fun load() {
        when (val result = communication.blocks()) {
            is CommunicationResult.Done -> {
                blocks.value = result.value
                error.update { null }
            }
            is CommunicationResult.Failed -> error.value = result.failure.generalText()
        }
    }

    /** Строка блока [record]: контакт с меткой [label] или гость с датой. */
    private fun rowOf(record: BlockRecord, label: String?): BlockedRow = when (record.kind) {
        BlockKind.CONTACT -> BlockedRow(record.id, nameOf(label), subtitle = null, initials = initialsOf(label))
        BlockKind.GUEST -> BlockedRow(
            blockId = record.id,
            title = UiText.Res(R.string.contact_blocked_guest),
            subtitle = UiText.Res(R.string.contact_blocked_guestDetail, dateOf(record.createdAt)),
            initials = "",
        )
    }

    /** Дата блока [epochSeconds] коротким форматом языка интерфейса; неизвестная — пустая строка. */
    private fun dateOf(epochSeconds: Long?): String {
        if (epochSeconds == null) return ""
        return DateFormat.getDateInstance(DateFormat.SHORT, locale()).format(Date(epochSeconds * MILLIS_PER_SECOND))
    }

    /** Значения экрана. */
    private companion object {
        /** Сколько держать подписку после ухода с экрана. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Миллисекунд в секунде. */
        const val MILLIS_PER_SECOND = 1_000L
    }
}
