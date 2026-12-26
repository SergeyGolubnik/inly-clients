/*
 * InlyRobot.kt
 * Inly Android · App · Тесты на устройстве · UI-пульт
 *
 * Что делает: «пульт» для UI-тестов на эмуляторе: запускает приложение со stub-сервером и флагами, находит
 * элементы по тексту из ресурсов (язык устройства не важен), нажимает вкладки, листает экран и ждёт появления.
 * Зачем: аналог DeviceRemoteRunner и GlassesVoiceUITests на iOS; каждый тест сам открывает нужную вкладку и
 * не полагается на стартовую (ADR-0045 iOS) — вкладка и онбординг не должны влиять на результат.
 * Связи: UiAutomator; тексты — :core R.string; флаги — LaunchOption; вкладки — AppTab (app/navigation).
 */

package chat.inly.messenger.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.annotation.StringRes
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import chat.inly.messenger.core.contracts.LaunchOption
import java.util.regex.Pattern

/** Пульт приложения для UI-тестов. */
class InlyRobot {
    /** Устройство под управлением. */
    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** Контекст приложения: тексты берутся его ресурсами. */
    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * Запускает главный экран заново с флагами [options] (stub-сервер включён всегда — боевой сервер не нужен).
     * Тест работает в процессе приложения (`am instrument` перезапускает его), а флаги читаются один раз на процесс:
     * действуют флаги первого запуска класса, поэтому разные наборы флагов — в разных классах, и каждый класс
     * гоняет `scripts/ui-tests.sh` отдельным запуском.
     */
    fun launch(vararg options: LaunchOption) {
        // Интент запуска с флагами.
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(LaunchOption.STUB_BACKEND.key, true)
        options.forEach { intent.putExtra(it.key, true) }
        context.startActivity(intent)
        device.wait(Until.hasObject(By.pkg(context.packageName).depth(0)), LAUNCH_TIMEOUT_MS)
    }

    /** Открывает ссылку [uri] в приложении (приглашение, звонок по ссылке). */
    fun openLink(uri: String) {
        device.executeShellCommand("am start -a android.intent.action.VIEW -d $uri ${context.packageName}")
    }

    /** Текст из ресурса [id] с подстановками [args]. */
    fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /** Селектор точного текста [text] без учёта регистра: заголовки разделов Настроек показываются заглавными. */
    fun textSelector(text: String): BySelector = By.text(Pattern.compile(Pattern.quote(text), Pattern.CASE_INSENSITIVE))

    /** Элемент с точным текстом [text]; `null` — нет на экране. */
    fun find(text: String): UiObject2? = device.findObject(textSelector(text))

    /** Центр по вертикали элемента с текстом [text] над панелью вкладок; `null` — нет на экране. */
    fun centerY(text: String): Int? = retrying {
        device.findObjects(textSelector(text))
            .map { it.visibleCenter.y }
            .filter { it < device.displayHeight * TAB_BAR_FRACTION }
            .minOrNull()
    }

    /** Ждёт элемент по [selector] до [timeoutMs]; `null` — не появился. */
    fun await(selector: BySelector, timeoutMs: Long = WAIT_MS): UiObject2? {
        // Момент, до которого ждём.
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            device.wait(Until.findObject(selector), POLL_MS)?.let { return it }
            if (System.currentTimeMillis() >= deadline) return null
            // Узлы Compose застревают в кэше: элемент уже на экране, а поиск его не видит (ERR-0399).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            }
        }
    }

    /** Опрашивает [check] до [timeoutMs]; `true` — условие выполнилось. */
    fun awaitTrue(timeoutMs: Long = WAIT_MS, check: () -> Boolean): Boolean {
        // Момент, до которого ждём.
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (check()) return true
            Thread.sleep(POLL_MS)
        }
        return check()
    }

    /** Ждёт текст [text]; `null` — не появился. */
    fun await(text: String, timeoutMs: Long = WAIT_MS): UiObject2? = await(textSelector(text), timeoutMs)

    /** Ждёт, пока текст [text] исчезнет; `true` — исчез. */
    fun awaitGone(text: String, timeoutMs: Long = WAIT_MS): Boolean =
        device.wait(Until.gone(textSelector(text)), timeoutMs)

    /** Выполняет [action], повторяя при `StaleObjectException`: Compose пересобирает узлы между поиском и касанием. */
    fun <T> retrying(action: () -> T): T {
        // Последняя пойманная ошибка устаревшего узла.
        var last: StaleObjectException? = null
        repeat(RETRIES) {
            try {
                return action()
            } catch (e: StaleObjectException) {
                last = e
                Thread.sleep(POLL_MS)
            }
        }
        throw checkNotNull(last)
    }

    /** Нажимает элемент с текстом [text]; ошибка, если его нет. */
    fun tap(text: String) {
        retrying { checkNotNull(await(text)) { "Нет элемента «$text»" }.click() }
        device.waitForIdle()
    }

    /** Нажимает вкладку нижней панели с названием [title]: из совпадений берётся самое нижнее на экране. */
    fun openTab(title: String) {
        checkNotNull(await(title)) { "Нет вкладки «$title»" }
        retrying { device.findObjects(textSelector(title)).maxByOrNull { it.visibleCenter.y }!!.click() }
        device.waitForIdle()
    }

    /**
     * Открывает «Чаты» и, если контакта [name] нет (stub живёт до конца процесса), добавляет его ссылкой-приглашением
     * `inly://c/<код>` — любой код stub превращает в контакт Anna; затем возвращается на вкладку «Чаты».
     */
    fun ensureContact(
        name: String,
        chatsTitle: String,
        addTitle: String,
        saveTitle: String,
        link: String = INVITE_LINK,
    ) {
        openTab(chatsTitle)
        if (awaitRow(name, ABSENT_WAIT_MS) != null) return
        openLink(link)
        tap(addTitle)
        tap(saveTitle)
        // После сохранения экран приглашения закрываем «Назад», пока не покажется панель вкладок.
        var backs = 0
        while (await(chatsTitle, ABSENT_WAIT_MS) == null && backs++ < MAX_BACKS) device.pressBack()
        openTab(chatsTitle)
        checkNotNull(awaitRow(name)) { "Контакт «$name» не появился" }
    }

    /** Селектор строки списка: она читается как «имя, подпись», а без подписи — просто «имя» (ERR-0399). */
    private fun rowSelector(name: String): BySelector =
        By.desc(Pattern.compile(Pattern.quote(name) + "(,.*)?", Pattern.DOTALL))

    /** Ждёт строку списка с именем [name]; `null` — не появилась. */
    fun awaitRow(name: String, timeoutMs: Long = WAIT_MS): UiObject2? = await(rowSelector(name), timeoutMs)

    /** Ждёт, пока строка с именем [name] исчезнет; `true` — исчезла. */
    fun awaitRowGone(name: String, timeoutMs: Long = WAIT_MS): Boolean =
        device.wait(Until.gone(rowSelector(name)), timeoutMs)

    /** Долгое нажатие на строку списка с именем [name]. */
    fun longPressRow(name: String) {
        checkNotNull(awaitRow(name)) { "Нет строки «$name»" }
        // Центр строки списка.
        val point = retrying { checkNotNull(device.findObject(rowSelector(name))).visibleCenter }
        device.swipe(point.x, point.y, point.x, point.y, LONG_PRESS_STEPS)
    }

    /** Листает экран вверх, пока не придёт в начало. */
    fun scrollToTop() {
        repeat(SCROLL_LIMIT) { swipeVertical(TOP_FROM, TOP_TO) }
    }

    /** Смахивает по центру экрана от доли высоты [from] до доли [to] и ждёт покоя. */
    private fun swipeVertical(from: Double, to: Double) {
        device.swipe(
            device.displayWidth / 2,
            (device.displayHeight * from).toInt(),
            device.displayWidth / 2,
            (device.displayHeight * to).toInt(),
            SWIPE_STEPS,
        )
        device.waitForIdle()
    }

    /** Листает экран на страницу вниз ([half] — на полстраницы, чтоб заголовок не пролетел); `false` — конец. */
    fun scrollPage(half: Boolean = false): Boolean {
        // Снимок текстов и границ до смахивания.
        val before = retrying { device.dumpTexts() }
        if (half) swipeVertical(NUDGE_FROM, NUDGE_TO) else swipeVertical(PAGE_FROM, PAGE_TO)
        return before != retrying { device.dumpTexts() }
    }

    /** Чуть прокручивает вниз: вытаскивает из-под панели вкладок то, что идёт сразу за найденным заголовком. */
    fun nudge() {
        swipeVertical(NUDGE_FROM, NUDGE_TO)
    }

    /** Листает вниз, пока не появится элемент по [selector] (не более [maxPages] страниц); `null` — не нашёлся. */
    fun scrollTo(selector: BySelector, maxPages: Int = SCROLL_LIMIT): UiObject2? {
        // Сколько страниц пролистано.
        var pages = 0
        while (device.findObject(selector) == null && pages < maxPages) {
            if (!scrollPage()) break
            pages++
        }
        return device.findObject(selector)
    }

    /** Яркость пикселя [pixel] от 0 до 1 (Rec. 709). */
    private fun lumaOf(pixel: Int): Double =
        (LUMA_R * Color.red(pixel) + LUMA_G * Color.green(pixel) + LUMA_B * Color.blue(pixel)) / MAX_CHANNEL

    /** Средняя яркость экрана от 0 (чёрный) до 1 (белый) по сетке точек — признак светлой или тёмной темы. */
    fun luminance(): Double {
        // Снимок экрана.
        val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        return (1 until GRID).flatMap { column ->
            (1 until GRID).map { row ->
                lumaOf(bitmap.getPixel(bitmap.width * column / GRID, bitmap.height * row / GRID))
            }
        }.average()
    }

    /** Снимок экрана в папку теста (`/sdcard/Download/sova-ui/<имя>.png`) — для разбора и отчёта. */
    fun shot(name: String) {
        device.executeShellCommand("mkdir -p /sdcard/Download/sova-ui")
        device.executeShellCommand("screencap -p /sdcard/Download/sova-ui/$name.png")
    }

    /** Видимые тексты экрана одной строкой — признак «содержимое сдвинулось». */
    private fun UiDevice.dumpTexts(): String =
        findObjects(By.pkg(context.packageName))
            .mapNotNull { node -> runCatching { node.text.orEmpty() + node.visibleBounds }.getOrNull() }
            .joinToString("|")

    /** Константы пульта. */
    private companion object {
        /** Ожидание запуска, мс. */
        const val LAUNCH_TIMEOUT_MS = 15_000L

        /** Ожидание элемента, мс. */
        const val WAIT_MS = 8_000L

        /** Точек сетки по каждой оси. */
        const val GRID = 12

        /** Вес красного канала яркости (Rec. 709). */
        const val LUMA_R = 0.2126

        /** Вес зелёного канала яркости. */
        const val LUMA_G = 0.7152

        /** Вес синего канала яркости. */
        const val LUMA_B = 0.0722

        /** Максимум значения канала. */
        const val MAX_CHANNEL = 255.0

        /** Страница вниз: от доли высоты. */
        const val PAGE_FROM = 0.75

        /** Страница вниз: до доли высоты. */
        const val PAGE_TO = 0.25

        /** Полстраницы вниз: от доли высоты. */
        const val NUDGE_FROM = 0.6

        /** Полстраницы вниз: до доли высоты. */
        const val NUDGE_TO = 0.3

        /** Страница вверх: от доли высоты. */
        const val TOP_FROM = 0.25

        /** Страница вверх: до доли высоты. */
        const val TOP_TO = 0.75

        /** Любой код приглашения stub создаёт контакт Anna. */
        const val INVITE_LINK = "inly://c/ABCD2345"

        /** Сколько ждать контакт в списке до решения «добавить», мс. */
        const val ABSENT_WAIT_MS = 2_000L

        /** Предел нажатий «Назад». */
        const val MAX_BACKS = 4

        /** Доля высоты экрана, выше которой нет панели вкладок. */
        const val TAB_BAR_FRACTION = 0.88

        /** Повторов при устаревшем узле. */
        const val RETRIES = 5

        /** Период опроса, мс. */
        const val POLL_MS = 250L

        /** Шагов жеста «долгое нажатие» (≈ 5 мс на шаг → 0,75 с). */
        const val LONG_PRESS_STEPS = 150

        /** Шагов жеста смахивания. */
        const val SWIPE_STEPS = 20

        /** Сколько раз листать вверх, чтобы наверняка дойти до начала. */
        const val SCROLL_LIMIT = 6
    }
}
