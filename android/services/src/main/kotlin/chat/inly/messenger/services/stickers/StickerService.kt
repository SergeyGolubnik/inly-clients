/*
 * StickerService.kt
 * Inly Android · Services · Стикеры
 *
 * Что делает: StickerStore на файлах: базовый набор из ресурсов приложения ([base]), загруженные — в
 *   `<dir>/<pack>/<v>/` (manifest.json + <i>.webp), недавние — `<dir>/recent.json`, «Мои» — `<dir>/my/` (OwnStickers).
 * Зачем: стикеры показываются без сети; новый набор приходит с сервера один раз и целиком (ADR-079).
 * Связи: StickerBackend; Android — assets `stickers/inly/`, десктоп — ресурсы jar; без Android API (ERR-0122).
 */

package chat.inly.messenger.services.stickers

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.e2e.StickerDto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Манифест набора (`manifest.json`).
 *
 * @property id id набора.
 * @property v версия.
 * @property title название по языкам.
 * @property cover id обложки.
 * @property stickers стикеры `{i, e}`.
 */
@Serializable
internal data class StickerManifestDto(
    val id: String,
    val v: Int,
    val title: Map<String, String> = emptyMap(),
    val cover: String,
    val stickers: List<StickerItemDto>,
) {
    /** Набор; кривой (id, пусто, нет обложки) — `null`. */
    fun model(): StickerPack? {
        val list = stickers.map { ChatSticker(id, it.i, it.e) }.filter { it.isValid }
        val cover = list.firstOrNull { it.id == cover } ?: return null
        return StickerPack(id, v, title, cover, list).takeIf { ChatSticker.ID.matches(id) && v > 0 }
    }
}

/**
 * Стикер в манифесте.
 *
 * @property i id стикера.
 * @property e эмодзи.
 */
@Serializable
internal data class StickerItemDto(val i: String, val e: String)

/**
 * Хранилище наборов.
 *
 * @property base файл базового набора по имени (`manifest.json`, `<i>.webp`); `null` — нет.
 * @property dir папка загруженных наборов и недавних.
 * @property backend сервер наборов.
 * @property scope фон записи недавних.
 * @property io поток файлов и сети.
 * @property now часы, мс (пауза после неудачной загрузки).
 */
@Suppress("TooManyFunctions")
internal class StickerService(
    private val base: (String) -> InputStream?,
    private val dir: File,
    private val backend: StickerBackend,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
    private val now: () -> Long = System::currentTimeMillis,
) : StickerStore {
    private val _packs = MutableStateFlow(load())
    override val packs: StateFlow<List<StickerPack>> = _packs.asStateFlow()

    /** «Мои стикеры»: свои файлы и список. */
    private val mine = OwnStickers(File(dir, OWN_DIR))
    override val own: StateFlow<List<ChatSticker>> = mine.stickers

    private val _recent = MutableStateFlow(readRecent())
    override val recent: StateFlow<List<ChatSticker>> = _recent.asStateFlow()

    /** Картинки, уже прочитанные с диска (последние [CACHE]). */
    private val cache = object : LinkedHashMap<String, ByteArray>(CACHE, LOAD, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean = size > CACHE
    }

    /** Одна загрузка за раз; набор → время последней неудачи. */
    private val loading = Mutex()
    private val failedAt = mutableMapOf<String, Long>()

    override fun image(sticker: ChatSticker): ByteArray? {
        if (sticker.isOwn) return mine.image(sticker.id)
        val pack = _packs.value.firstOrNull { it.id == sticker.pack } ?: return null
        if (pack.stickers.none { it.id == sticker.id }) return null
        val key = "${pack.id}/${pack.v}/${sticker.id}"
        synchronized(cache) { cache[key] }?.let { return it }
        val bytes = runCatching {
            if (pack.id == ChatSticker.BASE_PACK && isBase(pack)) {
                base("${sticker.id}.webp")?.use { it.readBytes() }
            } else {
                File(dir, "${pack.id}/${pack.v}/${sticker.id}.webp").takeIf { it.isFile }?.readBytes()
            }
        }.getOrNull() ?: return null
        synchronized(cache) { cache[key] = bytes }
        return bytes
    }

    override suspend fun ensure(pack: String): Boolean {
        // «Мои» живут только здесь: имя набора занято, на сервере его не ищем.
        if (!ChatSticker.ID.matches(pack) || pack == ChatSticker.OWN_PACK) return false
        if (_packs.value.any { it.id == pack }) return true
        return loading.withLock {
            if (_packs.value.any { it.id == pack }) return@withLock true
            if (failedAt[pack]?.let { now() - it < RETRY_MS } == true) return@withLock false
            val ok = withContext(io) { download(pack) }
            if (ok) _packs.value = load() else failedAt[pack] = now()
            ok
        }
    }

    override fun used(sticker: ChatSticker) {
        keepRecent((listOf(sticker) + _recent.value.filter { it != sticker }).take(RECENT))
    }

    override suspend fun addOwn(image: ByteArray, emoji: String): ChatSticker? =
        withContext(io) { mine.add(image, emoji) }

    override suspend fun removeOwn(id: String) {
        withContext(io) { mine.remove(id) }
        val left = _recent.value.filterNot { it.isOwn && it.id == id }
        if (left.size != _recent.value.size) keepRecent(left)
    }

    /** «Недавние» [list]: в память сразу, на диск в фоне. */
    private fun keepRecent(list: List<ChatSticker>) {
        _recent.value = list
        scope.launch(io) {
            runCatching {
                dir.mkdirs()
                val text = JSON.encodeToString(ListSerializer(StickerDto.serializer()), list.map(StickerDto::of))
                File(dir, RECENT_FILE).writeText(text)
            }
        }
    }

    /** Базовый набор из ресурсов, затем загруженные (самая новая версия каждого). */
    private fun load(): List<StickerPack> {
        val baseManifest = runCatching { base(MANIFEST)?.use { manifest(it.readBytes()) } }.getOrNull()
        val packs = listOfNotNull(baseManifest).toMutableList()
        val names = dir.listFiles()?.filter { it.isDirectory && ChatSticker.ID.matches(it.name) }.orEmpty()
        for (packDir in names.sortedBy { it.name }) {
            if (packDir.name == ChatSticker.OWN_PACK || packs.any { it.id == packDir.name }) continue
            val newest = packDir.listFiles()
                ?.mapNotNull { it.name.toIntOrNull()?.let { v -> v to it } }
                ?.sortedByDescending { it.first }
                ?.firstNotNullOfOrNull { (v, vDir) ->
                    runCatching { manifest(File(vDir, MANIFEST).readBytes()) }.getOrNull()
                        ?.takeIf { it.id == packDir.name && it.v == v }
                }
            newest?.let(packs::add)
        }
        return packs
    }

    /** Базовый набор взят из ресурсов, а не из папки загрузок. */
    private fun isBase(pack: StickerPack): Boolean = !File(dir, "${pack.id}/${pack.v}/$MANIFEST").isFile

    /** Каталог → zip → распаковка во временную папку → `<pack>/<v>`. */
    @Suppress("ReturnCount") // отказ на каждую причину: нет в каталоге, нет архива, архив не принят
    private suspend fun download(pack: String): Boolean {
        val info = (backend.catalog() as? BackendResult.Success)?.value?.firstOrNull { it.id == pack }
        if (info == null || info.v <= 0 || info.size > MAX_ZIP) {
            AppLog.note("стикеры: набора нет в каталоге")
            return false
        }
        val zip = (backend.pack(pack, info.v) as? BackendResult.Success)?.value ?: return false
        val target = File(dir, "$pack/${info.v}")
        val temp = File(dir, "$pack/.tmp-${info.v}")
        temp.deleteRecursively()
        val ok = runCatching { unzip(zip, temp) }.getOrDefault(false) &&
            runCatching { manifest(File(temp, MANIFEST).readBytes()) }.getOrNull()
                ?.let {
                    it.id == pack && it.v == info.v && it.stickers.all { s -> File(temp, "${s.id}.webp").isFile }
                } == true
        if (!ok) {
            temp.deleteRecursively()
            AppLog.note("стикеры: архив набора не принят")
            return false
        }
        target.deleteRecursively()
        return temp.renameTo(target)
    }

    /** Распаковка: только `manifest.json` и `<id>.webp` в корне, всего не больше [MAX_UNZIPPED]. */
    @Suppress("LoopWithTooManyJumpStatements") // конец архива, чужие файлы и превышение размера — свой выход
    private fun unzip(bytes: ByteArray, into: File): Boolean {
        into.mkdirs()
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory || !(name == MANIFEST || FILE.matches(name))) continue
                val data = zip.readBytes()
                total += data.size
                if (total > MAX_UNZIPPED) return false
                File(into, name).writeBytes(data)
            }
        }
        return true
    }

    /** Недавние из файла; нет или битый — пусто. */
    private fun readRecent(): List<ChatSticker> = runCatching {
        JSON.decodeFromString(ListSerializer(StickerDto.serializer()), File(dir, RECENT_FILE).readText())
            .mapNotNull { it.model() }
            .take(RECENT)
    }.getOrDefault(emptyList())

    /** Пределы и имена файлов. */
    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }
        val FILE = Regex("^[a-z0-9-]{1,32}\\.webp$")
        const val MANIFEST = "manifest.json"
        const val RECENT_FILE = "recent.json"
        const val OWN_DIR = ChatSticker.OWN_PACK
        const val RECENT = 16
        const val CACHE = 64
        const val LOAD = 0.75f
        const val RETRY_MS = 60_000L
        const val MAX_ZIP = 8L * 1024 * 1024
        const val MAX_UNZIPPED = 8L * 1024 * 1024

        /** Набор из байтов манифеста. */
        fun manifest(bytes: ByteArray): StickerPack? =
            JSON.decodeFromString(StickerManifestDto.serializer(), bytes.decodeToString()).model()
    }
}
