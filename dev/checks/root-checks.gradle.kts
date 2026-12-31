/**
 * Механические правила проекта (AGENTS.md §5–§9) — одна реализация для Windows и Linux.
 *
 * Задача `checkRules` заменила регулярные проверки из `dev/tools/check-rules.ps1`: PowerShell
 * на Linux-машине недоступен, а держать две копии регулярных выражений значит разъехаться
 * в вердикте. Обёртки `dev/tools/check-rules.ps1` и `dev/tools/check-rules.sh` только вызывают
 * эту задачу, `quick-check.*` — её же вместе с ресурсами и компиляцией.
 *
 * Проверяется ровно то, что честно решается статически: hex-`Color` вне `ui/theme` ·
 * `fontSize`/`FontWeight`/`FontFamily` вне `ui/theme` · `MaterialTheme.typography` в экранах ·
 * инлайновый `.dp` · `GlobalScope`/`runBlocking`/`collectAsState()` · `TODO`/`FIXME`/`HACK` ·
 * белый список `domain` (§3: импорт и полное имя) · импорт `ui` из `data` ·
 * `Text("…")` / `Text(text = "…")` / `contentDescription = "…"`-литерал (кроме `·`/`›` и
 * `$`-шаблонов) · строка в `navigate("…")` · `Log.*` / `println` / `printStackTrace` / `System.out|err` ·
 * вызов `.fallbackToDestructiveMigration(` и `DROP TABLE` · `NavigationBar`/`DockedToolbar`/FAB-меню ·
 * XML-разметка в `res/layout*` · публичный `Mutable*Flow` в ViewModel · `stateIn` без
 * `WhileSubscribed(5_000)` ·
 * `LiveData`/`findViewById` · широкий `catch (Exception)` в ViewModel без предшествующего
 * `catch (CancellationException)` с `throw` · файл длиннее 1000 строк · `!!`/`SharingStarted.Eagerly`/
 * `Thread.sleep` · дубль общего UI-юнита (сигнатуры дубли-гейта, фикстуры `dev/checks/fixtures/`) ·
 * схема Room (`VERSION` ↔ `app/schemas` ↔ цепочка миграций) · запрещённый стек в
 * `*.gradle.kts` и `gradle/libs.versions.toml` (Hilt, Retrofit, kotlinx.serialization, Firebase,
 * Navigation 3, `kapt`, `kotlinOptions`).
 * Комментарии не считаются у границ слоёв, `navigate`, Log, destructive-migration и стека;
 * строковый литерал не считается полным именем. Копипаст-аудит — задача `cpdAudit` (PMD CPD).
 * Один файл — `./gradlew checkRules -PrulesPath=<файл>` (хук правки DSH; без самотестов и без
 * схемы Room, кроме `AppDatabase`/`AppMigrations`). Полный прогон дополнительно читает скрипты
 * сборки. `dev/checks/` не читается: здесь лежат сами регулярные выражения. Остальное — ревью по §5–§7.
 *
 * Каждое правило покрыто фикстурой `dev/checks/fixtures/rules/` (задача `checkRulesSelfTest`,
 * входит в `checkRules`): новое правило добавляется в `RuleGate.lineRules` или `fileRules`
 * вместе с фикстурой.
 *
 * Схема Room проверяется по существу: `VERSION` совпадает с последней экспортированной схемой,
 * ряд `app/schemas` непрерывен, на каждый шаг есть `Migration(from, to)` и он в `ALL`, новый
 * столбец упомянут в SQL миграции, а схема текущей версии не расходится с `HEAD` (правка
 * схемы «на месте» вместо новой версии — ошибка). Без git сверка с `HEAD` пропускается,
 * остальные проверки работают.
 */
/**
 * Построчные правила и сверка схемы Room. Объект, а не функции скрипта: задачи, которые
 * зовут функции скрипта, несовместимы с configuration cache. Пути — от корня проекта.
 */
object RuleGate {
    const val SOURCES = "app/src/main/java/"
    const val UI = SOURCES + "ru/procoins/reborn/ui/"
    const val THEME = UI + "theme/"
    const val DOMAIN = SOURCES + "ru/procoins/reborn/domain/"
    const val DATA = SOURCES + "ru/procoins/reborn/data/"
    const val MAX_LINES = 1000

    /** Правило действует на файлы под [scope], кроме файлов под [exclude]. */
    class LineRule(
        val id: String,
        val re: Regex,
        val scope: String,
        val exclude: String? = null,
        val skipComments: Boolean = false,
    )

    private val ic = setOf(RegexOption.IGNORE_CASE)

    val lineRules = listOf(
        // Цвет и кегль живут только в теме.
        LineRule("hex-Color", Regex("""Color\(0x""", ic), SOURCES, THEME),
        LineRule("inline-font", Regex("""fontSize\s*=|FontWeight\(|FontFamily\(""", ic), SOURCES, THEME),
        // Экран берёт слот AppType, а не M3-слот.
        LineRule("MaterialTheme.typography", Regex("""MaterialTheme\.typography\.""", ic), UI, THEME),
        // Размер живёт только в dimens.xml; `0.dp` разрешён.
        LineRule("inline-dp", Regex("""(?<![\w.])(?!0\.dp)\d+(\.\d+)?\.dp\b""", ic), UI),
        // Корутины: без GlobalScope/runBlocking, состояние читается через lifecycle.
        LineRule("coroutines", Regex("""GlobalScope|runBlocking|collectAsState\(""", ic), SOURCES),
        LineRule("todo", Regex("""(?<![A-Za-z])(TODO|FIXME|HACK)(?![A-Za-z])""", ic), SOURCES),
        // В экран не зашит литеральный текст: только строки из strings.xml.
        LineRule(
            "text-literal",
            Regex("Text\\(\\s*(?:text\\s*=\\s*)?\"[^\"\\\$·›]*\"|contentDescription\\s*=\\s*\"[^\"\\\$]*\"", ic),
            UI,
            THEME,
        ),
        LineRule(
            "view-system",
            Regex("""findViewById\(|androidx\.lifecycle\.(MutableLiveData|LiveData)|LiveData<""", ic),
            SOURCES,
        ),
        // Анти-джанк из audit-кита (AGENTS.md §4).
        LineRule("bang-bang", Regex("""\w!!"""), SOURCES),
        LineRule("eagerly", Regex("""SharingStarted\.Eagerly"""), SOURCES),
        LineRule("thread-sleep", Regex("""Thread\.sleep\s*\("""), SOURCES),
        // Строка маршрута, Logcat и снос базы. Комментарий с тем же текстом — не нарушение.
        LineRule("navigate-literal", Regex("""navigate\s*\(\s*["]"""), SOURCES, skipComments = true),
        LineRule(
            "log-output",
            Regex("""\bandroid\.util\.Log\b|\bLog\.(?:wtf|[diewv])\s*\(|\bprintln\s*\(|\.printStackTrace\s*\(|\bSystem\.(?:out|err)\b"""),
            SOURCES,
            skipComments = true,
        ),
        LineRule(
            "destructive-migration",
            Regex("""\.fallbackToDestructiveMigration\s*\(|(?i:\bDROP\s+TABLE\b)"""),
            SOURCES,
            skipComments = true,
        ),
        // Вкладки — плавающий тулбар MainScaffold: без нижней панели, DockedToolbar и FAB-меню (§5).
        LineRule(
            "banned-nav",
            Regex("""\b(?:ShortNavigationBar|NavigationBar|DockedToolbar|FloatingActionButtonMenu)\s*[({]"""),
            SOURCES,
            skipComments = true,
        ),
    )

    /** Правила, которые проверяются не построчно; самотест покрывает их отдельно. */
    val fileRules = listOf(
        "viewmodel-catch", "bloat", "domain-import", "data-imports-ui", "forbidden-stack", "manifest-privacy",
        "mutable-flow-public", "statein-policy", "xml-layout", "ui-imports-data", "mvi-shape",
    )

    /** Член ViewModel с типом `Mutable*Flow` без `private` (§4: наружу — `asStateFlow()`). */
    private val publicMutableFlow = Regex(
        """^\s*(?:(?:public|internal|protected|override|open)\s+)*va[lr]\s+\w+\s*(?::\s*Mutable(?:State|Shared)Flow\b|(?::[^=]*)?=\s*Mutable(?:State|Shared)Flow\s*[<(])""",
    )

    private val stateInCall = Regex("""\bstateIn\s*\(""")
    private val whileSubscribed = Regex("""SharingStarted\.WhileSubscribed\s*\(\s*5_?000\s*\)""")

    /** `stateIn` только с `SharingStarted.WhileSubscribed(5_000)` (§4); аргументы — до парной скобки. */
    private fun stateInHits(rel: String, masked: String, lines: List<String>): List<String> =
        stateInCall.findAll(masked).mapNotNull { match ->
            var depth = 0
            var end = match.range.last
            while (end < masked.length) {
                if (masked[end] == '(') depth++
                if (masked[end] == ')' && --depth == 0) break
                end++
            }
            if (whileSubscribed.containsMatchIn(masked.substring(match.range.first, minOf(end + 1, masked.length)))) {
                null
            } else {
                val line = masked.substring(0, match.range.first).count { it == '\n' } + 1
                "$rel:$line  statein-policy  ${lines[line - 1].trim()}"
            }
        }.toList()

    private val layoutXml = Regex("""^app/src/[^/]+/res/layout[^/]*/.+\.xml$""")

    /** XML-разметка экрана (§5: только Compose). */
    fun isLayoutXml(rel: String): Boolean = layoutXml.matches(rel)

    /** Белый список `domain` (AGENTS.md §3). Сравнение по началу пакета, не по подстроке. */
    private val domainPrefixes = listOf(
        "kotlin.",
        "kotlinx.coroutines.",
        "java.time.",
        "java.security.",
        "java.util.",
        "javax.crypto.",
        "ru.procoins.reborn.domain.",
    )

    private val importName = Regex("""^\s*import\s+(\S+)""")

    /** Полное имя внешнего пакета. Короткий корень (`io`, `org`) не берём: это частые переменные. */
    private val domainFqn = Regex(
        """(?<![.\w])((?:java|javax|android|androidx|kotlin|kotlinx|okhttp3|retrofit2|dagger|ru)(?:\.[A-Za-z_][\w]*)+)""",
    )

    private val dataUiRef = Regex("""(?<![.\w])ru\.procoins\.reborn\.ui\b""")
    /** `ui` получает данные через use case'ы из `AppContainer`, не из `data` напрямую (§3). */
    private val uiDataRef = Regex("""(?<![.\w])ru\.procoins\.reborn\.data\b""")

    /** Стек, который нельзя добавить в каталог и скрипты сборки (AGENTS.md §2). */
    private val forbiddenStack = Regex(
        """\bhilt\b|\bretrofit2?\b|kotlinx(?:\.|-)serialization|plugin\.serialization|\bfirebase\b|google-services|\bnavigation3\b|\bkapt\b|\bkotlinOptions\b""",
        setOf(RegexOption.IGNORE_CASE),
    )

    private fun allowedDomain(name: String): Boolean {
        val head = name.removeSuffix(".*").removeSuffix(";")
        return domainPrefixes.any { prefix -> head == prefix.dropLast(1) || head.startsWith(prefix) }
    }

    /**
     * Прячет комментарии, чтобы запрет не срабатывал на пояснение в KDoc.
     * [blankStrings] — для полных имён: литерал `"java.io.File"` не является ссылкой.
     * В каталоге зависимостей строки не прячем: координата как раз лежит в кавычках.
     * Длина и переводы строк сохраняются, иначе номер строки уедет.
     */
    private fun mask(text: String, hashComments: Boolean, blankStrings: Boolean): String {
        val out = StringBuilder(text.length)
        var i = 0
        val n = text.length
        fun emit(ch: Char, blank: Boolean) {
            out.append(if (blank && ch != '\n') ' ' else ch)
        }
        while (i < n) {
            if (text.startsWith("\"\"\"", i)) {
                emit(text[i], false)
                emit(text[i + 1], false)
                emit(text[i + 2], false)
                i += 3
                while (i < n && !text.startsWith("\"\"\"", i)) {
                    emit(text[i], blankStrings)
                    i++
                }
                if (i < n) {
                    emit(text[i], false)
                    emit(text[i + 1], false)
                    emit(text[i + 2], false)
                    i += 3
                }
                continue
            }
            val c = text[i]
            if (c == '"' || c == '\'') {
                emit(c, false)
                i++
                while (i < n && text[i] != '\n') {
                    if (text[i] == '\\' && i + 1 < n && text[i + 1] != '\n') {
                        emit(text[i], blankStrings)
                        emit(text[i + 1], blankStrings)
                        i += 2
                        continue
                    }
                    val end = text[i] == c
                    emit(text[i], blankStrings && !end)
                    i++
                    if (end) break
                }
                continue
            }
            if (text.startsWith("//", i) || (hashComments && c == '#')) {
                while (i < n && text[i] != '\n') {
                    emit(text[i], true)
                    i++
                }
                continue
            }
            if (text.startsWith("/*", i)) {
                emit(text[i], true)
                emit(text[i + 1], true)
                i += 2
                while (i < n && !text.startsWith("*/", i)) {
                    emit(text[i], true)
                    i++
                }
                if (i < n) {
                    emit(text[i], true)
                    emit(text[i + 1], true)
                    i += 2
                }
                continue
            }
            emit(c, false)
            i++
        }
        if (out.length != n) error("mask changed length: ${out.length} vs $n")
        return out.toString()
    }

    private fun maskedLines(text: String, hashComments: Boolean, blankStrings: Boolean): Pair<List<String>, List<String>> {
        val raw = text.lines()
        val masked = mask(text, hashComments, blankStrings).lines()
        if (raw.size != masked.size) error("mask dropped a line: ${raw.size} vs ${masked.size}")
        return raw to masked
    }

    private fun domainImportHits(rel: String, text: String): List<String> {
        val hits = mutableListOf<String>()
        val (raw, masked) = maskedLines(text, hashComments = false, blankStrings = true)
        raw.forEachIndexed { index, line ->
            val name = importName.find(line)?.groupValues?.get(1) ?: return@forEachIndexed
            if (!allowedDomain(name)) hits += "$rel:${index + 1}  domain-import  ${line.trim()}"
        }
        raw.forEachIndexed { index, line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("package ") || trimmed.startsWith("import ")) return@forEachIndexed
            domainFqn.findAll(masked[index]).forEach { match ->
                val name = match.groupValues[1]
                if (!allowedDomain(name)) hits += "$rel:${index + 1}  domain-import  $name"
            }
        }
        return hits
    }

    /** Ссылка на чужой слой — импорт или полное имя (§3); комментарии и строки не в счёт. */
    private fun layerRefHits(rel: String, text: String, ref: Regex, id: String): List<String> {
        val hits = mutableListOf<String>()
        val (raw, masked) = maskedLines(text, hashComments = false, blankStrings = true)
        masked.forEachIndexed { index, line ->
            if (ref.containsMatchIn(line)) hits += "$rel:${index + 1}  $id  ${raw[index].trim()}"
        }
        return hits
    }

    /** Форма MVI (§4): `Xxx{UiState,UiEvent,UiEffect}` — sealed interface, эффект — `: UiEffect`, у ViewModel есть `handleEvent`. */
    private val mviDecl = Regex("""^\s*((?:\w+\s+)*?)(class|interface|object)\s+(\w+Ui(?:State|Event|Effect))\b(.*)$""")
    private val viewModelClass = Regex("""\bclass\s+\w+[^{]*:\s*ViewModel\s*\(""")

    private fun mviHits(rel: String, masked: List<String>, lines: List<String>): List<String> {
        val hits = mutableListOf<String>()
        masked.forEachIndexed { index, line ->
            val m = mviDecl.find(line) ?: return@forEachIndexed
            val (modifiers, kind, name, rest) = m.destructured
            // Форма входа — исключение §4: поля, отправка и ошибка в одном состоянии.
            if (name == "LoginUiState" && rel == UI + "screens/login/LoginViewModel.kt") return@forEachIndexed
            val sealed = kind == "interface" && Regex("""\bsealed\b""").containsMatchIn(modifiers)
            val effectOk = !name.endsWith("UiEffect") || Regex("""^\s*:[^{]*\bUiEffect\b""").containsMatchIn(rest)
            if (!sealed || !effectOk) hits += "$rel:${index + 1}  mvi-shape  ${lines[index].trim()}"
        }
        if (rel.endsWith("ViewModel.kt")) {
            val joined = masked.joinToString("\n")
            val vm = viewModelClass.find(joined)
            if (vm != null && !joined.contains("fun handleEvent(")) {
                val line = joined.substring(0, vm.range.first).count { it == '\n' } + 1
                hits += "$rel:$line  mvi-shape  ViewModel без fun handleEvent(event) (§4)"
            }
        }
        return hits
    }

    /**
     * Приватность манифеста (AGENTS.md §8, гейт §10): \`allowBackup="false"\` и
     * \`dataExtractionRules="@xml/data_extraction_rules"\` обязательны. XML-комментарии
     * вычищаются: пояснение про \`allowBackup\` в комментарии запретом не считается.
     */
    private val applicationTag = Regex("""(?s)<application\b[^>]*>""")
    private val allowBackup = Regex("android:allowBackup=\"false\"")
    private val extractionRules = Regex("android:dataExtractionRules=\"@xml/data_extraction_rules\"")

    fun manifestHits(rel: String, text: String): List<String> {
        val hits = mutableListOf<String>()
        val source = text.replace(Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL)), "")
        val tag = applicationTag.find(source)
        if (tag == null) {
            hits += "$rel:1  manifest-privacy  нет тега <application>"
            return hits
        }
        val line = source.substring(0, tag.range.first).count { it == '\n' } + 1
        if (!allowBackup.containsMatchIn(tag.value)) {
            hits += "$rel:$line  manifest-privacy  android:allowBackup=\"false\" отсутствует (§8)"
        }
        if (!extractionRules.containsMatchIn(tag.value)) {
            hits += "$rel:$line  manifest-privacy  android:dataExtractionRules=\"@xml/data_extraction_rules\" отсутствует (§8)"
        }
        return hits
    }

    fun isBuildScript(rel: String): Boolean =
        rel == "gradle/libs.versions.toml" ||
            (rel.endsWith(".gradle.kts") && !rel.startsWith("dev/checks/"))

    fun buildScripts(root: File): List<File> {
        val skip = setOf("build", ".gradle", ".git", "node_modules", ".idea")
        val out = ArrayList<File>()
        val toml = root.resolve("gradle/libs.versions.toml")
        if (toml.isFile) out += toml
        root.walkTopDown()
            .onEnter { dir ->
                if (dir.name in skip) return@onEnter false
                dir.relativeTo(root).invariantSeparatorsPath != "dev/checks"
            }
            .filter { it.isFile && it.name.endsWith(".gradle.kts") }
            .forEach { out += it }
        return out.sortedBy { it.relativeTo(root).invariantSeparatorsPath }
    }

    private fun forbiddenStackHits(rel: String, text: String): List<String> {
        val hits = mutableListOf<String>()
        val (raw, masked) = maskedLines(text, hashComments = rel.endsWith(".toml"), blankStrings = false)
        masked.forEachIndexed { index, line ->
            if (forbiddenStack.containsMatchIn(line)) {
                hits += "$rel:${index + 1}  forbidden-stack  ${raw[index].trim()}"
            }
        }
        return hits
    }

    private val guardedCatch = Regex(
        """catch\s*\(\s*(\w+)\s*:\s*CancellationException\s*\)\s*\{\s*(?:(?://[^\n]*\n|/\*.*?\*/)\s*)*throw\s+\1\s*\}\s*catch\s*\(\s*\w+\s*:\s*Exception\s*\)""",
    )
    private val broadCatch = Regex("""catch\s*\(\s*\w+\s*:\s*Exception\s*\)""")

    /** Нарушения одного файла в формате `путь:строка  правило  текст`. */
    fun scan(rel: String, text: String): List<String> {
        if (rel.startsWith("dev/checks/")) return emptyList()
        if (isBuildScript(rel)) return forbiddenStackHits(rel, text)
        if (isLayoutXml(rel)) return listOf("$rel:1  xml-layout  XML-разметка вместо Compose (§5)")

        val hits = mutableListOf<String>()
        val lines = text.lines()
        val commentsMasked = mask(text, hashComments = false, blankStrings = false).lines()
        if (lines.size != commentsMasked.size) error("mask dropped a line in $rel")
        for (rule in lineRules) {
            if (!rel.startsWith(rule.scope)) continue
            if (rule.exclude != null && rel.startsWith(rule.exclude)) continue
            lines.forEachIndexed { index, line ->
                val subject = if (rule.skipComments) commentsMasked[index] else line
                if (rule.re.containsMatchIn(subject)) hits += "$rel:${index + 1}  ${rule.id}  ${line.trim()}"
            }
        }
        if (rel.startsWith(DOMAIN)) hits += domainImportHits(rel, text)
        if (rel.startsWith(DATA)) hits += layerRefHits(rel, text, dataUiRef, "data-imports-ui")
        if (rel.startsWith(UI)) hits += layerRefHits(rel, text, uiDataRef, "ui-imports-data")
        if (rel.startsWith(UI)) hits += mviHits(rel, commentsMasked, lines)
        if (rel.startsWith(SOURCES)) hits += stateInHits(rel, commentsMasked.joinToString("\n"), lines)

        // ViewModel: широкий catch допустим только после проброса отмены (§4).
        if (rel.startsWith(UI) && rel.endsWith("ViewModel.kt")) {
            commentsMasked.forEachIndexed { index, line ->
                if (publicMutableFlow.containsMatchIn(line)) {
                    hits += "$rel:${index + 1}  mutable-flow-public  ${lines[index].trim()}"
                }
            }
            val guarded = guardedCatch.findAll(text).map { it.range }.toList()
            broadCatch.findAll(text).forEach { match ->
                if (guarded.none { match.range.first in it }) {
                    val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                    hits += "$rel:$line  viewmodel-catch  ${lines.getOrElse(line - 1) { "" }.trim()}"
                }
            }
        }

        val count = lines.size - if (text.endsWith("\n")) 1 else 0
        if (count > MAX_LINES) hits += "$rel:$count  bloat  lines: $count of $MAX_LINES"

        // Дубли-гейт (AGENTS.md §5, правило трёх §9): hand-rolled копии общих UI-юнитов.
        if (text.contains("@Composable")) {
            DupGate.dupScan(rel, rel, text).forEach { hit ->
                val cut = hit.indexOf(" - [")
                hits += if (cut < 0) hit else hit.substring(0, cut) + "  dup-ui  " + hit.substring(cut + 3)
            }
        }
        return hits
    }

    /** Идентификатор правила из строки нарушения. */
    fun ruleOf(hit: String): String = hit.substringAfter("  ").substringBefore("  ")

    /** Схема Room: `VERSION` ↔ `app/schemas` ↔ цепочка миграций (§7). */
    fun schema(root: File): List<String> {
        val hits = mutableListOf<String>()
        val database = root.resolve(SOURCES + "ru/procoins/reborn/data/local/db/AppDatabase.kt")
        val schemaDirectory = root.resolve("app/schemas/ru.procoins.reborn.data.local.db.AppDatabase")
        if (!database.isFile) return hits
        val databaseRel = database.relativeTo(root).invariantSeparatorsPath

        val source = database.readText()
        val sourceLines = source.lines()
        val compact = source.filterNot { it.isWhitespace() }
        val anchor = (sourceLines.indexOfFirst { it.contains("const val VERSION") } + 1).coerceAtLeast(1)
        fun report(line: Int, rule: String, text: String) {
            hits += "$databaseRel:$line  $rule  $text"
        }

        val version = sourceLines.firstOrNull { it.contains("const val VERSION") }
            ?.substringAfter("=")
            ?.filter { it.isDigit() }
            ?.toIntOrNull()
        val exported = (schemaDirectory.listFiles() ?: emptyArray())
            .filter { it.extension == "json" }
            .mapNotNull { it.nameWithoutExtension.toIntOrNull() }
            .sorted()

        if (version == null) {
            report(1, "schema-version", "нет const val VERSION = N")
        } else if (exported.maxOrNull() != version) {
            report(anchor, "schema-version", "VERSION = $version, последняя схема — ${exported.maxOrNull() ?: "нет"}")
        }
        if (exported.isNotEmpty() && exported != (1..exported.last()).toList()) {
            report(anchor, "schema-gap", "схемы ${exported.joinToString()} — ряд должен быть непрерывным от 1")
        }

        exported.filter { it > 1 }.forEach { to ->
            val from = to - 1
            val registered = compact.contains("Migration($from,$to)") ||
                compact.contains("Migration($from,$from+1)")
            if (!registered) report(anchor, "schema-migration", "нет Migration($from, $to)")
        }

        sourceLines.filter { it.contains("= object : Migration") }
            .map { line -> line.substringBefore("=").substringAfter("val ").substringBefore(":").trim() }
            .filter { it.isNotEmpty() }
            .forEach { name ->
                if (source.split(name).size - 1 < 2) {
                    report(anchor, "schema-all", "миграция $name не добавлена в AppMigrations.ALL")
                }
            }

        fun columns(file: File): Map<String, Set<String>> {
            val tables = LinkedHashMap<String, MutableSet<String>>()
            var table: String? = null
            file.readText().lines().forEach { raw ->
                val line = raw.filterNot { it == '"' }.trim()
                if (line.startsWith("tableName:")) {
                    val name = line.removePrefix("tableName:").removeSuffix(",").trim()
                    table = name
                    tables.getOrPut(name) { mutableSetOf() }
                } else if (line.startsWith("columnName:")) {
                    val column = line.removePrefix("columnName:").removeSuffix(",").trim()
                    table?.let { tables.getOrPut(it) { mutableSetOf() }.add(column) }
                }
            }
            return tables
        }

        exported.zipWithNext().forEach { (from, to) ->
            val before = schemaDirectory.resolve("$from.json")
            val after = schemaDirectory.resolve("$to.json")
            if (before.isFile && after.isFile) {
                val known = columns(before)
                columns(after).forEach { (table, names) ->
                    (names - known[table].orEmpty()).forEach { column ->
                        if (!source.contains("`$column`")) {
                            report(anchor, "schema-column", "столбец $table.$column из схемы $to не упомянут в миграции $from → $to")
                        }
                    }
                }
            }
        }

        exported.lastOrNull()?.let { newest ->
            val file = schemaDirectory.resolve("$newest.json")
            val committed: String? = runCatching {
                val process = ProcessBuilder("git", "show", "HEAD:" + file.relativeTo(root).invariantSeparatorsPath)
                    .directory(root)
                    .redirectErrorStream(true)
                    .start()
                val content = process.inputStream.bufferedReader().use { it.readText() }
                if (process.waitFor() == 0) content else null
            }.getOrElse { error ->
                println("check-rules: git недоступен, схема v$newest не сверена с HEAD (${error.message})")
                null
            }
            fun compactOf(value: String): String = value.filterNot { it.isWhitespace() }
            if (committed != null && compactOf(committed) != compactOf(file.readText())) {
                report(
                    anchor,
                    "schema-identity",
                    "схема v$newest изменилась без подъёма VERSION: нужна миграция, а не правка схемы на месте",
                )
            }
        }
        return hits
    }
}

// Прогон `./gradlew qualityReport`: гейты пишут строки в build/reports/quality/<задача>.txt и не
// валят сборку — отчёт собирается целиком. Самотесты механики падают как обычно.
val qualityReportRun = gradle.startParameter.taskNames.any { it == "qualityReport" || it.endsWith(":qualityReport") }
val qualityDir: File = layout.buildDirectory.dir("reports/quality").get().asFile

tasks.register("checkRulesSelfTest") {
    group = "verification"
    description = "Самотест правил checkRules: фикстуры dev/checks/fixtures/rules."

    val fixtureDir = layout.projectDirectory.dir("dev/checks/fixtures/rules").asFile
    val schemaDir = layout.projectDirectory.dir("dev/checks/fixtures/schema").asFile
    val signatures = layout.projectDirectory.file("dev/checks/ui-duplication-signatures.json").asFile

    doLast {
        DupGate.load(signatures)
        val fixtures = fixtureDir.listFiles { f -> f.isFile && f.name.endsWith(".kt.txt") }
            ?.sortedBy { it.name } ?: emptyList()
        val failures = mutableListOf<String>()
        val covered = mutableSetOf<String>()
        val pathRe = Regex("""^\s*//\s*path:\s*(\S+)""")
        val expectRe = Regex("""^\s*//\s*expect:\s*([\w.,\- ]+)""")
        for (f in fixtures) {
            val lines = f.readText().lines()
            val path = pathRe.find(lines.getOrElse(0) { "" })?.groupValues?.get(1)
            val expect = expectRe.find(lines.getOrElse(1) { "" })?.groupValues?.get(1)
            if (path == null || expect == null) {
                failures += f.name + ": первые строки — '// path: app/src/main/java/…' и '// expect: <id>[,<id>]' или '// expect: none'"
                continue
            }
            val expected = expect.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != "none" }.sorted()
            // Шапка фикстуры затирается: иначе `// expect: todo` сработал бы как правило todo.
            val body = (listOf("", "") + lines.drop(2)).joinToString("\n")
            val hits = if (path.endsWith("AndroidManifest.xml")) RuleGate.manifestHits(path, body) else RuleGate.scan(path, body)
            val actual = hits.map(RuleGate::ruleOf).sorted()
            covered += actual
            if (expected != actual) {
                failures += f.name + ": expected [" + expected.joinToString(",") + "] got [" + actual.joinToString(",") + "]"
                hits.forEach { failures += "    $it" }
            }
        }

        val big = RuleGate.UI + "Big.kt"
        if (RuleGate.scan(big, "x\n".repeat(RuleGate.MAX_LINES)).any { RuleGate.ruleOf(it) == "bloat" }) {
            failures += "bloat: файл ровно в ${RuleGate.MAX_LINES} строк не должен считаться длинным"
        }
        if (RuleGate.scan(big, "x\n".repeat(RuleGate.MAX_LINES + 1)).none { RuleGate.ruleOf(it) == "bloat" }) {
            failures += "bloat: файл в ${RuleGate.MAX_LINES + 1} строку не пойман"
        } else {
            covered += "bloat"
        }

        if (RulesDoc.warningsGate("включён `allWarningsAsErrors`", "allWarningsAsErrors.set(false)").isEmpty()) {
            failures += "checkRulesDoc: выключенный allWarningsAsErrors не пойман"
        }
        if (RulesDoc.warningsGate("включён `allWarningsAsErrors`", "allWarningsAsErrors.set(true)").isNotEmpty()) {
            failures += "checkRulesDoc: включённый allWarningsAsErrors принят за нарушение"
        }

        // Схема Room (§7): синтетический корень вне репозитория. schema-identity сверяет с git HEAD
        // и здесь не воспроизводится — его ловит полный checkRules на реальном дереве.
        val schemaRules = listOf("schema-version", "schema-gap", "schema-migration", "schema-all", "schema-column")
        val schemaCovered = mutableSetOf<String>()
        val schemasRe = Regex("""^\s*//\s*schemas:\s*(.+)$""")
        val schemaFixtures = schemaDir.listFiles { f -> f.isFile && f.name.endsWith(".kt.txt") }?.sortedBy { it.name }.orEmpty()
        for (f in schemaFixtures) {
            val lines = f.readText().lines()
            val specs = schemasRe.find(lines.getOrElse(0) { "" })?.groupValues?.get(1)?.trim()?.split(Regex("\\s+"))
            val expect = expectRe.find(lines.getOrElse(1) { "" })?.groupValues?.get(1)
            if (specs == null || expect == null) {
                failures += "schema/${f.name}: первые строки — '// schemas: 1=table(col,…) 2=…' и '// expect: <id>[,<id>]|none'"
                continue
            }
            val temp = java.nio.file.Files.createTempDirectory("schema-self-test").toFile()
            try {
                temp.resolve(RuleGate.SOURCES + "ru/procoins/reborn/data/local/db").mkdirs()
                temp.resolve(RuleGate.SOURCES + "ru/procoins/reborn/data/local/db/AppDatabase.kt").writeText(lines.joinToString("\n"))
                val dir = temp.resolve("app/schemas/ru.procoins.reborn.data.local.db.AppDatabase").apply { mkdirs() }
                specs.forEach { spec ->
                    val table = spec.substringAfter('=').substringBefore('(')
                    val columns = spec.substringAfter('(').substringBefore(')').split(',')
                    dir.resolve(spec.substringBefore('=') + ".json").writeText(
                        "\"tableName\": \"$table\",\n" + columns.joinToString("") { "\"columnName\": \"$it\",\n" },
                    )
                }
                val hits = RuleGate.schema(temp)
                val expected = expect.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != "none" }.sorted()
                val actual = hits.map(RuleGate::ruleOf).distinct().sorted()
                schemaCovered += actual
                if (expected != actual) {
                    failures += "schema/${f.name}: expected [" + expected.joinToString(",") + "] got [" + actual.joinToString(",") + "]"
                    hits.forEach { failures += "    $it" }
                }
            } finally {
                temp.deleteRecursively()
            }
        }
        schemaRules.filter { it !in schemaCovered }.forEach { failures += "schema rule '$it' has no positive fixture" }

        (RuleGate.lineRules.map { it.id } + RuleGate.fileRules)
            .filter { it !in covered }
            .forEach { failures += "rule '$it' has no positive fixture" }

        if (failures.isNotEmpty()) {
            failures.forEach(::println)
            throw GradleException("check-rules-self-test: FAIL (" + failures.size + " problem(s), " + fixtures.size + " fixture(s))")
        }
        println(
            "check-rules-self-test: OK (" + fixtures.size + " fixtures, " + (RuleGate.lineRules.size + RuleGate.fileRules.size) +
                " rules; schema " + schemaFixtures.size + " fixtures, " + schemaRules.size + " rules)",
        )
    }
}

tasks.register("checkRules") {
    group = "verification"
    description = "Механические правила проекта (AGENTS.md §5–§9). Один файл: -PrulesPath=<путь>."

    val rulesPath = providers.gradleProperty("rulesPath").orNull
    // Самотесты первыми на полном прогоне: протухшее правило не должно выглядеть «чисто».
    if (rulesPath == null) {
        // Все самотесты механики: правка dev/checks/** проверяется одним checkRules (§10).
        dependsOn(
            "checkRulesSelfTest", "checkDuplicationSignatures", "checkRulesDoc",
            "checkAuditPatternsSelfTest", "checkDeadCodeSelfTest", ":app:checkCoverageSelfTest",
            "checkChangeBudgetSelfTest", "checkQualityReportSelfTest",
        )
    }

    val root = layout.projectDirectory.asFile
    val sources = layout.projectDirectory.dir("app/src/main/java").asFile
    val signatures = layout.projectDirectory.file("dev/checks/ui-duplication-signatures.json").asFile
    val reportRun = qualityReportRun
    val reportFile = qualityDir.resolve("checkRules.txt")

    doLast {
        DupGate.load(signatures)
        val violations = mutableListOf<String>()
        if (rulesPath != null) {
            val given = File(rulesPath)
            val file = if (given.isAbsolute) given else root.resolve(rulesPath)
            if (!file.isFile) throw GradleException("check-rules: нет файла $rulesPath")
            val rel = runCatching { file.relativeTo(root).invariantSeparatorsPath }
                .getOrElse { file.invariantSeparatorsPath }
            violations += RuleGate.scan(rel, file.readText())
            if (file.name == "AppDatabase.kt" || file.name == "AppMigrations.kt") {
                violations += RuleGate.schema(root)
            }
            if (file.name == "AndroidManifest.xml") {
                violations += RuleGate.manifestHits(rel, file.readText())
            }
        } else {
            sources.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .sortedBy { it.path }
                .forEach { file ->
                    violations += RuleGate.scan(file.relativeTo(root).invariantSeparatorsPath, file.readText())
                }
            RuleGate.buildScripts(root).forEach { file ->
                violations += RuleGate.scan(file.relativeTo(root).invariantSeparatorsPath, file.readText())
            }
            val manifest = root.resolve("app/src/main/AndroidManifest.xml")
            if (manifest.isFile) {
                violations += RuleGate.manifestHits(manifest.relativeTo(root).invariantSeparatorsPath, manifest.readText())
            } else {
                violations += "app/src/main/AndroidManifest.xml  manifest-privacy  файл отсутствует"
            }
            root.resolve("app/src").walkTopDown()
                .filter { it.isFile }
                .map { it.relativeTo(root).invariantSeparatorsPath }
                .filter(RuleGate::isLayoutXml)
                .sorted()
                .forEach { violations += RuleGate.scan(it, "") }
            if (!root.resolve("app/src/main/res/xml/data_extraction_rules.xml").isFile) {
                violations += "app/src/main/res/xml/data_extraction_rules.xml  manifest-privacy  файл отсутствует (§8)"
            }
            violations += RuleGate.schema(root)
            reportFile.parentFile.mkdirs()
            reportFile.writeText(violations.joinToString("\n"))
        }

        if (violations.isEmpty()) {
            println("check-rules: 0 violations")
        } else {
            violations.forEach(::println)
            if (!reportRun) throw GradleException("check-rules: violations ${violations.size}")
        }
    }
}

// ---------------------------------------------------------------------------
// Сверка документов правил с кодом (AGENTS.md §2, §9, §10). Версии из документов
// сверяются с gradle/libs.versions.toml и wrapper'ом, пороги покрытия и бюджет —
// с константами Gradle-задач, а ссылки и пути в dev/**/*.md обязаны резолвиться.
// Входит в полный checkRules: при подъёме версии/порога правила правятся тем же
// change-set'ом, что и код, — иначе задача красная.
// ---------------------------------------------------------------------------
object RulesDoc {

    private data class VersionPin(val file: String, val regex: Regex, val catalogKey: String, val label: String)

    /** Версии, зафиксированные в документах: файл → регулярка → ключ [versions] каталога. */
    private val versionPins = listOf(
        VersionPin("dev/AGENTS.md", Regex("""\|\s*AGP\s*\|\s*([\d.]+)"""), "agp", "AGP"),
        VersionPin("dev/AGENTS.md", Regex("""\|\s*Kotlin\s*\|\s*([\d.]+)"""), "kotlin", "Kotlin"),
        VersionPin("dev/AGENTS.md", Regex("""BOM ([\d.]+)"""), "composeBom", "Compose BOM"),
        VersionPin("dev/AGENTS.md", Regex("""Material 3 ([\w.-]+)"""), "material3", "Material 3"),
        VersionPin("dev/AGENTS.md", Regex("""KSP ([\d.]+)"""), "ksp", "KSP"),
        VersionPin("dev/AGENTS.md", Regex("""Room ([\d.]+)"""), "room", "Room"),
        VersionPin("dev/AGENTS.md", Regex("""DataStore ([\d.]+)"""), "datastore", "DataStore"),
        VersionPin("dev/AGENTS.md", Regex("""OkHttp ([\d.]+)"""), "okhttp", "OkHttp"),
        VersionPin("dev/AGENTS.md", Regex("""Navigation Compose ([\d.]+)"""), "navigation", "Navigation Compose"),
        VersionPin("dev/AGENTS.md", Regex("""JaCoCo ([\d.]+)"""), "jacoco", "JaCoCo"),
        VersionPin("dev/AGENTS.md", Regex("""пинится на ([\d.]+)"""), "fragment", "fragment"),
        VersionPin("dev/docs/testing.md", Regex("""Robolectric ([\d.]+)"""), "robolectric", "Robolectric"),
    )

    private fun catalogVersions(root: java.io.File): Map<String, String> {
        val file = root.resolve("gradle/libs.versions.toml")
        if (!file.isFile) return emptyMap()
        val out = HashMap<String, String>()
        var inVersions = false
        for (raw in file.readLines()) {
            val line = raw.trim()
            if (line == "[versions]") { inVersions = true; continue }
            if (line.startsWith("[") && line.endsWith("]")) { inVersions = false; continue }
            if (!inVersions) continue
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            out[line.substring(0, eq).trim()] = line.substring(eq + 1).trim().trim('"')
        }
        return out
    }

    private fun wrapperGradle(root: java.io.File): String? {
        val props = root.resolve("gradle/wrapper/gradle-wrapper.properties")
        if (!props.isFile) return null
        return Regex("""gradle-([\d.]+)-""").find(props.readText())?.groupValues?.get(1)
    }

    /** Все вхождения обязаны совпадать с ожидаемым; вхождение хотя бы одно. */
    private fun allEqual(values: List<String>, expected: String, label: String, file: String): List<String> {
        if (values.isEmpty()) return listOf("$file: не найдено «$label» (ожидалось $expected — формат документа изменился?)")
        return values.filter { it != expected }.map { "$file: $label — «$it» вместо $expected (источник: каталог версий / wrapper / Gradle-константы)" }
    }

    private fun numericPins(root: java.io.File): List<String> {
        val failures = mutableListOf<String>()
        val agents = root.resolve("dev/AGENTS.md")
        val appChecks = root.resolve("dev/checks/app-checks.gradle.kts")
        val rootChecks = root.resolve("dev/checks/root-checks.gradle.kts")
        val appGradle = root.resolve("app/build.gradle.kts")
        val designSkill = root.resolve("dev/skills/procoins-design-system/SKILL.md")
        if (!agents.isFile || !appChecks.isFile || !rootChecks.isFile) {
            return listOf("check-rules-doc: нет dev/AGENTS.md или dev/checks/*.gradle.kts")
        }
        val agentsText = agents.readText()
        val appChecksText = appChecks.readText()
        val appGradleText = if (appGradle.isFile) appGradle.readText() else ""

        // Пороги покрытия §10 ↔ app-checks.gradle.kts: только блок coverageThresholds, а не
        // любые литералы с теми же именами в самотестах задач.
        val thresholdsBlock = Regex("""val coverageThresholds = linkedMapOf\((.*?)\n\)""", RegexOption.DOT_MATCHES_ALL)
            .find(appChecksText)?.groupValues?.get(1).orEmpty()
        val gradleCoverage = Regex(""""(domain|ui|data)" to ([\d.]+)""").findAll(thresholdsBlock)
            .associate { it.groupValues[1] to it.groupValues[2].toDouble() }
        val docCoverage = Regex("""(domain|ui|data) ≥ (\d+(?:[,.]\d+)?) %""").findAll(agentsText).toList()
        if (docCoverage.isEmpty()) failures += "dev/AGENTS.md: не найдены пороги покрытия §10"
        for (m in docCoverage) {
            val layer = m.groupValues[1]
            val docValue = m.groupValues[2].replace(',', '.').toDouble()
            val gradleValue = gradleCoverage[layer]
            if (gradleValue == null || Math.abs(docValue - gradleValue) > 0.06) {
                failures += "dev/AGENTS.md: порог $layer $docValue вместо ${gradleValue ?: "?"} (dev/checks/app-checks.gradle.kts)"
            }
        }
        if (designSkill.isFile) {
            val skillCoverage = Regex("""domain ([\d.]+) / ui ([\d.]+) / data ([\d.]+)""").find(designSkill.readText())
            if (skillCoverage == null) {
                failures += "dev/skills/procoins-design-system/SKILL.md: не найдена строка порогов «domain X / ui Y / data Z»"
            } else {
                mapOf("domain" to 1, "ui" to 2, "data" to 3).forEach { (layer, group) ->
                    val value = skillCoverage.groupValues[group].toDouble()
                    val expected = gradleCoverage[layer]
                    if (expected == null || Math.abs(value - expected) > 0.06) {
                        failures += "dev/skills/procoins-design-system/SKILL.md: порог $layer $value вместо ${expected ?: "?"}"
                    }
                }
            }
        }

        // SDK §2 ↔ app/build.gradle.kts.
        listOf("compileSdk" to "compileSdk", "targetSdk" to "targetSdk", "minSdk" to "minSdk").forEach { (label, key) ->
            val docValues = Regex("""$key (\d+)""").findAll(agentsText).map { it.groupValues[1] }.toList()
            val gradleValue = Regex("""$key\s*=\s*(\d+)""").find(appGradleText)?.groupValues?.get(1)
            failures += allEqual(docValues, gradleValue ?: "?", "$label (§2)", "dev/AGENTS.md")
        }

        // Бюджет §9 ↔ константы ChangeBudget; лимит строк файла ↔ MAX_LINES RuleGate.
        val budgetText = rootChecks.readText().substringAfter("object ChangeBudget")
        val budgetConsts = Regex("""const val (MAX_FILES|MAX_LINES|MAX_NEW_KT) = (\d+)""").findAll(budgetText)
            .associate { it.groupValues[1] to it.groupValues[2] }
        listOf("MAX_FILES" to Regex("""≤ (\d+) файлов"""), "MAX_LINES" to Regex("""≤ (\d+) строк"""), "MAX_NEW_KT" to Regex("""≤ (\d+) новых"""))
            .forEach { (const, docRe) ->
                failures += allEqual(
                    docRe.findAll(agentsText).map { it.groupValues[1] }.toList(),
                    budgetConsts[const] ?: "?", "$const (§9)", "dev/AGENTS.md",
                )
            }
        val bloatLimit = Regex("""const val MAX_LINES = (\d+)""")
            .find(rootChecks.readText().substringBefore("object ChangeBudget"))?.groupValues?.get(1)
        failures += allEqual(
            Regex("""длиннее (\d+) строк""").findAll(agentsText).map { it.groupValues[1] }.toList(),
            bloatLimit ?: "?", "MAX_LINES (лимит строк файла, §9)", "dev/AGENTS.md",
        )

        // Gradle wrapper ↔ строка «Gradle» в §2.
        failures += allEqual(
            Regex("""\|\s*Gradle\s*\|\s*([\d.]+)""").findAll(agentsText).map { it.groupValues[1] }.toList(),
            wrapperGradle(root) ?: "?", "Gradle (§2)", "dev/AGENTS.md",
        )
        failures += warningsGate(agentsText, appGradleText)
        return failures
    }

    /**
     * §10 «0 предупреждений — включён allWarningsAsErrors» ↔ `app/build.gradle.kts`. На этом флаге
     * держатся лишние проверки, которые ловит компилятор: ненужные `?.` и `!!`, мёртвый elvis, `is`, cast.
     */
    fun warningsGate(agentsText: String, appGradleText: String): List<String> =
        if (agentsText.contains("allWarningsAsErrors") &&
            !Regex("""allWarningsAsErrors\.set\(\s*true\s*\)""").containsMatchIn(appGradleText)
        ) {
            listOf("dev/AGENTS.md: §10 обещает allWarningsAsErrors, а в app/build.gradle.kts нет allWarningsAsErrors.set(true)")
        } else {
            emptyList()
        }

    private fun versions(root: java.io.File): List<String> {
        val catalog = catalogVersions(root)
        if (catalog.isEmpty()) return listOf("check-rules-doc: нет gradle/libs.versions.toml")
        val failures = mutableListOf<String>()
        for (pin in versionPins) {
            val file = root.resolve(pin.file)
            if (!file.isFile) { failures += "${pin.file}: файл отсутствует"; continue }
            val values = pin.regex.findAll(file.readText()).map { it.groupValues[1] }.toList()
            failures += allEqual(values, catalog[pin.catalogKey] ?: "?", pin.label, pin.file)
        }
        return failures
    }

    /** Каталоги, которых на диске может не быть по правилам (генерируемые/удалённые). */
    private val allowedAbsent = listOf(
        "build", "app/build", ".gradle", ".kotlin", ".idea", "node_modules", "app/src/release/generated",
        // Внешние материалы анализа исходного APK, на которые ссылаются BRD: живут вне репозитория.
        "../_apk_analysis", "../procoins_data",
    )

    private fun resolves(root: java.io.File, fromDir: java.io.File, target: String): Boolean {
        val t = target.substringBefore('#')
        if (t.isBlank()) return true
        if (allowedAbsent.any { t == it || t.startsWith("$it/") }) return true
        val hasGlob = t.contains('*') || t.contains('{')
        val path = if (hasGlob) t.takeWhile { it != '*' && it != '{' }.substringBeforeLast('/') else t
        if (path.isEmpty()) return true
        return java.io.File(fromDir, path).exists() || java.io.File(root, path).exists()
    }

    private fun deadLinks(root: java.io.File): List<String> {
        val hits = mutableListOf<String>()
        val linkRe = Regex("""\]\(([^)\s]+)(?:\s+"[^"]*")?\)""")
        val tickRe = Regex("""`([^`]+)`""")
        val mdFiles = root.resolve("dev").walkTopDown()
            .filter { it.isFile && it.extension == "md" }
            .toList()
            .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
        for (f in mdFiles) {
            val rel = f.relativeTo(root).invariantSeparatorsPath
            val dir = f.parentFile
            val text = f.readText()
            for (m in linkRe.findAll(text)) {
                val t = m.groupValues[1].trim().removePrefix("<").removeSuffix(">")
                if (t.startsWith("http://") || t.startsWith("https://") || t.startsWith("mailto:") ||
                    t.startsWith("#") || t.startsWith("/") || t.startsWith("~") || t.contains("...")
                ) continue
                if (!resolves(root, dir, t)) hits += "$rel: ссылка [$t] не резолвится"
            }
            for (m in tickRe.findAll(text)) {
                val t = m.groupValues[1]
                if (!t.contains('/')) continue
                if (t.any { it.isWhitespace() }) continue
                if (t.startsWith("http://") || t.startsWith("https://") || t.startsWith("/") || t.startsWith("~")) continue
                if (t.contains("...")) continue
                if (t.any { it == '$' || it == '{' || it == '}' || it == '<' || it == '>' || it == '…' }) continue
                if (!(t.startsWith("dev/") || t.startsWith("app/") || t.startsWith("gradle/") || t.startsWith(".github/") ||
                        t.startsWith("../") || t.startsWith("./"))
                ) continue
                val cleaned = t.trimEnd('.', ',', ';', ':', ')', '(', '"')
                if (!cleaned.contains('/')) continue
                if (!resolves(root, dir, cleaned)) hits += "$rel: путь [$t] не резолвится"
            }
        }
        return hits
    }

    fun check(root: java.io.File): List<String> = versions(root) + numericPins(root) + deadLinks(root)
}

tasks.register("checkRulesDoc") {
    group = "verification"
    description = "Сверка документов правил с кодом: версии, пороги, бюджет, ссылки (AGENTS.md §2; входит в checkRules)."

    val root = layout.projectDirectory.asFile

    doLast {
        val failures = RulesDoc.check(root)
        if (failures.isEmpty()) {
            println("check-rules-doc: OK")
        } else {
            failures.forEach(::println)
            throw GradleException("check-rules-doc: FAIL (" + failures.size + " problem(s))")
        }
    }
}

// ---------------------------------------------------------------------------
// Аудит мёртвого кода и мёртвых проверок (кандидаты, не приговор).
// Задачи ничего не удаляют; сборку валят только с -PdeadCodeFailOnHits / -PdeadChecksFailOnHits
// (гейт CI, строгое подмножество). Перед удалением кандидата нужен второй
// сигнал (Lint UnusedResources, R8 usage.txt или ручная проверка вызовов).
// ---------------------------------------------------------------------------

/** Хелперы аудита: объект, а не функции скрипта, — иначе задачи несовместимы с configuration cache. */
object DeadCode {
    fun dcKotlinFiles(root: java.io.File): List<java.io.File> =
        if (!root.isDirectory) emptyList()
        else root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    fun dcRelative(root: java.io.File, file: java.io.File): String =
        file.relativeTo(root).path.replace('\\', '/')
    fun dcTokens(text: String): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (match in Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""").findAll(text)) {
            counts[match.value] = (counts[match.value] ?: 0) + 1
        }
        return counts
    }
    /** Приблизительный баланс скобок: строки и комментарии не считаются. */
    fun dcBraceDelta(line: String): Int {
        var delta = 0
        var inString = false
        var escaped = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            if (inString) {
                if (escaped) escaped = false
                else if (char == '\\') escaped = true
                else if (char == '"') inString = false
            } else {
                when (char) {
                    '"' -> inString = true
                    '/' -> if (index + 1 < line.length && line[index + 1] == '/') return delta
                    '{' -> delta++
                    '}' -> delta--
                }
            }
            index++
        }
        return delta
    }

    fun dcPreviewRanges(lines: List<String>): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        val preview = Regex("""^\s*@(?:[\w.]+\.)?\w*Preview\b""")
        val funLine = Regex("""\bfun\s""")
        var index = 0
        while (index < lines.size) {
            if (preview.containsMatchIn(lines[index])) {
                var end = index
                while (end < lines.size && !funLine.containsMatchIn(lines[end])) end++
                var depth = 0
                var seen = false
                while (end < lines.size) {
                    depth += dcBraceDelta(lines[end])
                    if (lines[end].contains('{')) seen = true
                    if (seen && depth <= 0) break
                    end++
                }
                ranges += index..end.coerceAtMost(lines.size - 1)
                index = end + 1
            } else {
                index++
            }
        }
        return ranges
    }

    fun dcInRanges(ranges: List<IntRange>, line: Int): Boolean = ranges.any { line in it }

    fun dcAnnotations(lines: List<String>, index: Int): String {
        val parts = mutableListOf(lines[index])
        var above = index - 1
        while (above >= 0 && lines[above].trim().startsWith("@")) {
            parts += lines[above]
            above--
        }
        return parts.joinToString(" ")
    }

    fun dcLeadingDoc(lines: List<String>, index: Int): String {
        val text = StringBuilder()
        var above = index - 1
        var blanks = 0
        while (above >= 0) {
            val line = lines[above].trim()
            if (line.isEmpty()) {
                if (++blanks > 1) break
                above--
                continue
            }
            if (line.startsWith("//") || line.startsWith("*") || line.startsWith("/*")) {
                text.insert(0, line + " ")
                above--
                continue
            }
            break
        }
        return text.toString()
    }

    fun dcIsCommentOrImport(line: String): Boolean {
        val text = line.trim()
        return text.startsWith("//") || text.startsWith("*") ||
            text.startsWith("/*") || text.startsWith("import ")
    }

    /** Все интерфейсы файла с телом: DAO и порты лежат пачками в одном файле. */
    fun dcInterfaceBlocks(text: String): List<Pair<String, String>> {
        val blocks = mutableListOf<Pair<String, String>>()
        val lines = text.lines()
        val declaration = Regex("""\binterface\s+([A-Z][A-Za-z0-9_]*)""")
        var index = 0
        while (index < lines.size) {
            val match = declaration.find(lines[index])
            if (match == null) {
                index++
                continue
            }
            var end = index
            while (end < lines.size && !lines[end].contains('{')) end++
            if (end >= lines.size) break
            val start = end
            var depth = 0
            var seen = false
            while (end < lines.size) {
                depth += dcBraceDelta(lines[end])
                if (lines[end].contains('{')) seen = true
                if (seen && depth <= 0) break
                end++
            }
            val last = end.coerceAtMost(lines.size - 1)
            blocks += match.groupValues[1] to lines.subList(start, last + 1).joinToString("\n")
            index = last + 1
        }
        return blocks
    }

    private val declaration = Regex(
        """^\s*(?:@[\w.]+(?:\([^)]*\))?\s+)*(?:(?:public|internal|private|protected|open|abstract|sealed|data|enum|annotation|inline|value|operator|override|suspend|tailrec|external|const|lateinit|final|inner|infix)\s+)*(class|interface|object|fun|val|var|typealias)\s+(?:<[^>]+>\s*)?(?:[A-Za-z_][\w.<>?, ]*\.)?([A-Za-z_][A-Za-z0-9_]*)"""
    )
    private val skipNames = setOf(
        "invoke", "copy", "equals", "hashCode", "toString", "main", "onCreate",
        "Composable", "Preview",
    )
    private val frameworkAnnotation = Regex(
        """@(TypeConverter|Query|Insert|Update|Delete|Upsert|Transaction|RawQuery|SerialName|Serializable|PrimaryKey|ColumnInfo|Embedded|Relation|Keep|JvmStatic|Provides)\b"""
    )
    private val overrideLine = Regex("""\boverride\b""")

    /**
     * Секции UNREFERENCED / TEST-ONLY / PREVIEW-ONLY / TEST-SEAM по счёту токенов.
     * [main] — путь → строки; [manifest] тоже считается ссылкой: Activity и Application живут в нём.
     */
    fun declarationRows(main: Map<String, List<String>>, testBlob: String, manifest: String): Map<String, List<String>> {
        val sections = linkedMapOf<String, MutableList<String>>()
        val previews = main.mapValues { (_, lines) -> dcPreviewRanges(lines) }
        val mainBlob = main.values.joinToString("\n") { it.joinToString("\n") }
        val mainWithoutPreview = main.entries.joinToString("\n") { (rel, lines) ->
            lines.filterIndexed { index, _ -> !dcInRanges(previews.getValue(rel), index) }.joinToString("\n")
        }
        val manifestRefs = Regex("""android:name\s*=\s*"([^"]+)"""").findAll(manifest)
            .joinToString(" ") { it.groupValues[1].substringAfterLast('.') }
        val mainCounts = dcTokens(mainBlob + "\n" + manifestRefs)
        val previewlessCounts = dcTokens(mainWithoutPreview + "\n" + manifestRefs)
        val testCounts = dcTokens(testBlob)

        for ((rel, lines) in main) {
            val ranges = previews.getValue(rel)
            val fpPath = rel.contains("/dto/") || rel.contains("/entity/")
            for (index in lines.indices) {
                val line = lines[index]
                val match = declaration.find(line) ?: continue
                if (overrideLine.containsMatchIn(line)) continue
                if (dcInRanges(ranges, index)) continue
                val kind = match.groupValues[1]
                val name = match.groupValues[2]
                if (name in skipNames) continue
                val annotations = dcAnnotations(lines, index)
                if (frameworkAnnotation.containsMatchIn(annotations)) continue
                val seamDoc = annotations.contains("@VisibleForTesting") ||
                    dcLeadingDoc(lines, index).contains("test seam", ignoreCase = true)
                val mainCount = mainCounts[name] ?: 0
                val previewlessCount = previewlessCounts[name] ?: 0
                val testCount = testCounts[name] ?: 0
                var hint = if (fpPath) "FP? dto/entity field" else ""
                var section: String? = null
                if (mainCount <= 1 && testCount == 0) {
                    section = "UNREFERENCED"
                } else if (mainCount <= 1 && testCount >= 1) {
                    section = "TEST-ONLY"
                    hint = if (seamDoc) "documented test seam (keep)" else "@VisibleForTesting или удалить"
                } else if (previewlessCount <= 1 && mainCount >= 2) {
                    section = "PREVIEW-ONLY"
                }
                val next = if (index + 1 < lines.size) lines[index + 1] else ""
                if (section == null && (line + " " + next).contains("compositionLocalOf")) {
                    val provider = Regex("""\b${Regex.escape(name)}\s+provides\b""")
                    if (!provider.containsMatchIn(mainBlob) && provider.containsMatchIn(testBlob)) {
                        section = "TEST-SEAM"
                        hint = if (seamDoc) "documented test seam (keep)" else "@VisibleForTesting"
                    }
                }
                if (section != null) {
                    sections.getOrPut(section) { mutableListOf() }.add(
                        kind + " " + name + "  " + rel + ":" + (index + 1) +
                            "  main=" + mainCount + " test=" + testCount + "  " + hint
                    )
                }
            }
        }
        return sections
    }

    /**
     * Строгое подмножество для `-PdeadCodeFailOnHits` (§9): ссылок нет вовсе или они только
     * из тестов без KDoc «test seam». Поля dto/entity, превью, DEAD-API, R8 и ресурсы — кандидаты.
     */
    fun gateRows(sections: Map<String, List<String>>): List<String> =
        listOf("UNREFERENCED", "TEST-ONLY", "TEST-SEAM").flatMap { sections[it].orEmpty() }
            .filterNot { it.contains("FP? dto/entity") || it.contains("documented test seam") }
}

tasks.register("checkDeadCodeSelfTest") {
    group = "verification"
    description = "Самотест гейта deadCodeAudit: фикстуры dev/checks/fixtures/dead-code."

    val fixtureDir = layout.projectDirectory.dir("dev/checks/fixtures/dead-code").asFile

    doLast {
        val main = sortedMapOf<String, List<String>>()
        val tests = StringBuilder()
        var manifest = ""
        val expected = mutableListOf<String>()
        val fixtures = fixtureDir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.sortedBy { it.name } ?: emptyList()
        for (f in fixtures) {
            val lines = f.readLines()
            val path = Regex("""^\s*(?://|<!--)\s*path:\s*(\S+)""").find(lines.firstOrNull().orEmpty())?.groupValues?.get(1)
                ?: throw GradleException("checkDeadCodeSelfTest: ${f.name} — первая строка '// path: …'")
            val gateRe = Regex("""^\s*//\s*gate:\s*(.+)""")
            lines.mapNotNull { gateRe.find(it)?.groupValues?.get(1) }
                .forEach { list -> expected += list.split(',').map { it.trim() }.filter { it.isNotEmpty() } }
            // Шапка затирается: имена из `// gate:` иначе посчитались бы ссылками.
            val body = listOf("") + lines.drop(1).map { if (gateRe.containsMatchIn(it)) "" else it }
            when {
                path.endsWith("AndroidManifest.xml") -> manifest = body.joinToString("\n")
                path.startsWith("app/src/test/") -> tests.append(body.joinToString("\n")).append('\n')
                else -> main[path] = body
            }
        }
        val gate = DeadCode.gateRows(DeadCode.declarationRows(main, tests.toString(), manifest))
        val actual = gate.map { it.substringAfter(' ').substringBefore(' ') }.sorted()
        if (actual != expected.sorted()) {
            gate.forEach(::println)
            throw GradleException("check-dead-code-self-test: FAIL — expected gate [${expected.sorted().joinToString(",")}] got [${actual.joinToString(",")}]")
        }
        println("check-dead-code-self-test: OK (" + fixtures.size + " fixtures, gate " + actual.size + ")")
    }
}

tasks.register("deadCodeAudit") {
    group = "verification"
    description = "Мёртвый код: объявления, DAO/репозитории и ресурсы (кандидаты; -PdeadCodeFailOnHits — гейт CI по §9)."
    dependsOn("checkDeadCodeSelfTest")

    val root = layout.projectDirectory.asFile
    val failOnHits = providers.gradleProperty("deadCodeFailOnHits").isPresent && !qualityReportRun
    val reportFile = qualityDir.resolve("deadCodeAudit.txt")
    val src = layout.projectDirectory.dir("app/src").asFile
    val main = layout.projectDirectory.dir("app/src/main/java").asFile
    val test = layout.projectDirectory.dir("app/src/test/java").asFile
    val r8ReportPath = providers.gradleProperty("r8Report").orNull
        ?: "app/build/outputs/mapping/release/usage.txt"

    doLast {
        val mainFiles = DeadCode.dcKotlinFiles(main)
        val testFiles = DeadCode.dcKotlinFiles(test)
        val mainBlob = mainFiles.joinToString("\n") { it.readText() }
        val testBlob = testFiles.joinToString("\n") { it.readText() }
        val manifest = src.resolve("main/AndroidManifest.xml")

        val sections = linkedMapOf(
            "UNREFERENCED" to mutableListOf<String>(),
            "TEST-ONLY" to mutableListOf<String>(),
            "PREVIEW-ONLY" to mutableListOf<String>(),
            "TEST-SEAM" to mutableListOf<String>(),
            "DEAD-API" to mutableListOf<String>(),
            "R8" to mutableListOf<String>(),
            "RES-UNUSED" to mutableListOf<String>(),
            "RES-TEST-ONLY" to mutableListOf<String>(),
        )

        val mainByPath = mainFiles.sortedBy { it.path }.associate { DeadCode.dcRelative(root, it) to it.readLines() }
        val manifestText = if (manifest.isFile) manifest.readText() else ""
        DeadCode.declarationRows(mainByPath, testBlob, manifestText).forEach { (section, rows) ->
            sections.getValue(section).addAll(rows)
        }

        val apiDirs = listOf(
            main.resolve("ru/procoins/reborn/domain/repository"),
            main.resolve("ru/procoins/reborn/data/local/dao"),
        )
        val allBlob = mainBlob + "\n" + testBlob
        for (file in apiDirs.filter { it.isDirectory }.flatMap { DeadCode.dcKotlinFiles(it) }) {
            val rel = DeadCode.dcRelative(root, file)
            for ((type, block) in DeadCode.dcInterfaceBlocks(file.readText())) {
                val receivers = linkedSetOf<String>()
                Regex("""\b([a-z][A-Za-z0-9_]*)\s*:\s*${Regex.escape(type)}\b""")
                    .findAll(allBlob)
                    .forEach { receivers += it.groupValues[1] }
                receivers += type.replaceFirstChar { it.lowercaseChar() } + "()"
                Regex("""fun\s+([a-z][A-Za-z0-9_]*)\s*\(\s*\)\s*:\s*${Regex.escape(type)}\b""")
                    .findAll(mainBlob)
                    .forEach { receivers += it.groupValues[1] + "()" }
                val receiver = "(?:" + receivers.joinToString("|") { Regex.escape(it) } + ")"
                val implementer = Regex(
                    """(?m)(?:\bclass\s+\w+[^\n]*:\s*[^\n{]*\b${Regex.escape(type)}\b|^\s*\)\s*:\s*[^\n{]*\b${Regex.escape(type)}\b)"""
                )
                val implementers = mainFiles.filter { other ->
                    other != file && implementer.containsMatchIn(other.readText())
                }
                Regex("""(?m)^\s*(?:suspend\s+)?(?:fun\s+(?:<[^>]+>\s+)?|val\s+)([A-Za-z_][A-Za-z0-9_]*)""")
                    .findAll(block)
                    .forEach memberLoop@ { member ->
                        val name = member.groupValues[1]
                        val call = Regex("""$receiver\s*(?:\.|::)\s*${Regex.escape(name)}\b""")
                        var mainCalls = call.findAll(mainBlob).count()
                        for (owner in listOf(file) + implementers) {
                            val ownerText = owner.readText()
                            val bare = Regex("""(?<![.\w])${Regex.escape(name)}\s*\(""")
                                .findAll(ownerText).count()
                            val declared = Regex(
                                """\bfun\s+(?:<[^>]+>\s+)?${Regex.escape(name)}\s*\("""
                            ).findAll(ownerText).count()
                            mainCalls += maxOf(0, bare - declared)
                        }
                        if (mainCalls > 0) return@memberLoop
                        val testCalls = call.findAll(testBlob).count()
                        val hint = if (testCalls > 0) "test-only caller" else "no caller"
                        sections.getValue("DEAD-API").add(
                            "member " + type + "." + name + "  " + rel +
                                "  main=0 test=" + testCalls + "  " + hint
                        )
                    }
            }
        }

        val r8Report = if (java.io.File(r8ReportPath).isAbsolute) {
            java.io.File(r8ReportPath)
        } else {
            root.resolve(r8ReportPath)
        }
        val r8Marker = root.resolve("app/build/outputs/mapping/release/dead-code-audit.marker")
        if (!r8Report.isFile) {
            sections.getValue("R8").add(
                "отчёта нет: ./gradlew :app:deadCodeAuditMarker -PdeadCodeAudit"
            )
        } else if (!r8Marker.isFile || r8Marker.lastModified() < r8Report.lastModified()) {
            sections.getValue("R8").add(
                "usage.txt не из аудиторской сборки: пересоберите :app:deadCodeAuditMarker -PdeadCodeAudit"
            )
        } else {
            val classNoise = listOf(
                "ComposableSingletons", "Preview", "BuildConfig", ".R\$",
                "\$lambda", "\$inlined", "\$default", "WhenMappings", "DefaultImpls",
            )
            val dataClasses = Regex("""\bdata class\s+([A-Z][A-Za-z0-9_]*)""")
                .findAll(mainBlob).map { it.groupValues[1] }.toSet()
            val testOnlyNames = sections.getValue("TEST-ONLY").mapNotNull {
                it.substringAfter(' ').substringBefore(' ').takeIf { name -> name.isNotEmpty() }
            }.toSet()
            val memberNoise = Regex(
                """\b(component\d+|copy|equals|hashCode|toString)\b|<init>|<clinit>"""
            )
            val constField = Regex(
                """static final (int|long|short|byte|char|boolean|float|double|java\.lang\.String) [A-Z][A-Z0-9_]*"""
            )
            val getter = Regex("""\b(get|is)[A-Z]\w*\(\)""")
            var owner: String? = null
            for (line in r8Report.readLines()) {
                if (!line.startsWith(" ") && !line.startsWith("\t")) {
                    owner = null
                    val partial = line.endsWith(":")
                    val className = line.removeSuffix(":")
                    if (!className.startsWith("ru.procoins.reborn.")) continue
                    if (className == "ru.procoins.reborn.R") continue
                    if (classNoise.any { className.contains(it) }) continue
                    val tail = className.substringAfterLast('$')
                    if (tail.isNotEmpty() && tail.first().isDigit()) continue
                    if (partial) {
                        owner = className
                    } else {
                        val simple = className.substringAfterLast('.').substringBefore('$')
                        val fromTests = Regex("""\b${Regex.escape(simple)}\b""").containsMatchIn(testBlob)
                        val hint = when {
                            simple in testOnlyNames || fromTests -> "test seam? referenced from tests"
                            className.endsWith("Kt") -> "FP? file facade of inline/const"
                            else -> "unreachable class"
                        }
                        sections.getValue("R8").add("class $className  whole class  $hint")
                    }
                } else {
                    val current = owner ?: continue
                    val member = line.trim()
                    if (member.contains('$')) continue
                    if (memberNoise.containsMatchIn(member)) continue
                    if (constField.containsMatchIn(member)) continue
                    if (member.endsWith("getEntries()")) continue
                    if (member.contains("Preview(")) continue
                    val kind = if (getter.containsMatchIn(member)) "getter" else "method"
                    val simpleOwner = current.substringAfterLast('.').substringBefore('$')
                    if (kind == "getter" && simpleOwner in dataClasses) continue
                    val memberName = member.substringBefore('(').substringAfterLast(' ')
                    val hint = when {
                        memberName in testOnlyNames || simpleOwner in testOnlyNames ->
                            "test seam? not reachable from production"
                        kind == "getter" ->
                            "FP? same-module field access; confirm write-only or narrow visibility"
                        else -> "unreachable: strongest signal"
                    }
                    sections.getValue("R8").add("$kind $current :: $member  [$hint]")
                }
            }
        }

        val resTypes = setOf("string", "dimen", "color", "integer", "plurals")
        val reference = Regex(
            """(?:\bR\.(string|dimen|color|integer|plurals)\.|@(string|dimen|color|integer|plurals)/)([A-Za-z0-9_]+)"""
        )
        fun resourceRefs(text: String): Set<String> = reference.findAll(text).map {
            val type = it.groupValues[1].ifEmpty { it.groupValues[2] }
            type + "/" + it.groupValues[3]
        }.toSet()
        val mainXml = src.resolve("main").walkTopDown()
            .filter { it.isFile && it.extension == "xml" }
            .joinToString("\n") { it.readText() }
        val testXml = src.resolve("test").walkTopDown()
            .filter { it.isFile && it.extension == "xml" }
            .joinToString("\n") { it.readText() }
        val mainRefs = resourceRefs(mainBlob + "\n" + mainXml)
        val testRefs = resourceRefs(testBlob + "\n" + testXml)
        val declared = sortedMapOf<String, String>()
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        val valuesDirs = src.resolve("main/res").listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("values") }
            ?: emptyList()
        for (dir in valuesDirs) {
            val xmlFiles = dir.listFiles()?.filter { it.isFile && it.extension == "xml" } ?: emptyList()
            for (xmlFile in xmlFiles) {
                val document = try {
                    factory.newDocumentBuilder().parse(xmlFile)
                } catch (error: Exception) {
                    println("deadCodeAudit: пропущен " + xmlFile + " (" + error.message + ")")
                    null
                } ?: continue
                val nodes = document.documentElement?.childNodes ?: continue
                for (nodeIndex in 0 until nodes.length) {
                    val node = nodes.item(nodeIndex)
                    if (node.nodeType != org.w3c.dom.Node.ELEMENT_NODE) continue
                    val element = node as org.w3c.dom.Element
                    val local = element.localName ?: element.tagName
                    val type = if (local == "item") element.getAttribute("type") else local
                    if (type !in resTypes) continue
                    val name = element.getAttribute("name")
                    if (name.isEmpty()) continue
                    val key = type + "/" + name
                    if (!declared.containsKey(key)) declared[key] = DeadCode.dcRelative(root, xmlFile)
                }
            }
        }
        for ((key, where) in declared) {
            if (key in mainRefs) continue
            val inTest = key in testRefs
            sections.getValue(if (inTest) "RES-TEST-ONLY" else "RES-UNUSED").add(
                key.substringBefore('/') + " " + key.substringAfter('/') + "  " + where +
                    "  main=0 test=" + (if (inTest) 1 else 0) + "  confirm with Lint UnusedResources"
            )
        }

        println("== deadCodeAudit: app/src ==")
        println("main: " + mainFiles.size + " файлов, test: " + testFiles.size + " файлов")
        for ((section, rows) in sections) {
            println()
            println("-- " + section + " (" + rows.size + ") --")
            for (row in rows.sorted()) println("  " + row)
        }
        println()
        println(
            "NOTE: строка — кандидат, не приговор. Нужен второй сигнал: Lint UnusedResources, " +
                "R8 usage.txt из аудиторской сборки или ручная проверка вызовов."
        )
        reportFile.parentFile.mkdirs()
        reportFile.writeText(sections.flatMap { (section, rows) -> rows.sorted().map { "$section\t$it" } }.joinToString("\n"))
        val gate = DeadCode.gateRows(sections)
        println("deadCodeAudit gate (§9: нет ссылок / только тесты без «test seam»): " + gate.size)
        gate.forEach { println("  " + it) }
        if (failOnHits && gate.isNotEmpty()) {
            throw GradleException("deadCodeAudit: " + gate.size + " нарушени(й) с -PdeadCodeFailOnHits")
        }
    }
}

/**
 * Построчные шаблоны аудитов `deadChecks` и `stdlibAudit`. Объект, а не локальные списки задачи:
 * таблицы читает самотест `checkAuditPatternsSelfTest` (фикстуры `dev/checks/fixtures/audit/`).
 */
object AuditPatterns {
    /** Лишние проверки: guard или обёртка, которые не меняют результат. */
    val deadChecks = listOf(
        Triple("emptyToEmpty", Regex("""if\s*\([^)]*\.isEmpty\(\)\s*\)\s*return\s+empty(List|Map|Set)\(\)"""),
            "empty -> empty: удалять только перед чистыми преобразованиями; оставить, если guard пропускает Room/сеть/CPU"),
        Triple("emptyStringToEmpty", Regex("if\\s*\\([^)]*\\.isEmpty\\(\\)\\s*\\)\\s*return\\s+\"\""),
            "empty -> пустая строка: удалять только перед trim/lowercase и подобными чистыми преобразованиями"),
        Triple("blankToEmptyString", Regex("if\\s*\\([^)]*\\.isBlank\\(\\)\\s*\\)\\s*return\\s+\"\""),
            "isBlank -> пустая строка: удалять только когда остаток — чистое преобразование той же строки"),
        Triple("redundantOrEmptyElvis", Regex("""\.orEmpty\(\)\s*\?:"""),
            "orEmpty() ?: ... — elvis уже мёртв: orEmpty возвращает non-null пустое значение"),
        Triple("listOfNotNullSingle", Regex("""listOfNotNull\s*\(\s*[A-Za-z_][A-Za-z0-9_]*\s*\)"""),
            "listOfNotNull(single): если аргумент non-null, нужен listOf(arg)"),
        Triple("guardedForEach", Regex("""if\s*\(\s*([\w.]+)\.isNotEmpty\(\)\s*\)\s*\{?\s*\1\.forEach\b"""),
            "isNotEmpty() перед forEach той же коллекции: на пустой forEach и так ничего не делает"),
        Triple("boolIfElse", Regex("""\bif\s*\(.+\)\s*(?:true\s+else\s+false|false\s+else\s+true)\b"""),
            "if (c) true else false — это c (или !c)"),
    )

    /** Файл#шаблон → (ожидаемое число попаданий, причина). Другое число — исключение устарело. */
    val deadChecksAccepted: Map<String, Pair<Int, String>> = mapOf(
        "app/src/main/java/ru/procoins/reborn/data/remote/ProCoinsApi.kt#emptyToEmpty" to
            (1 to "guard пропускает сборку JSON и сетевой вызов"),
        "app/src/main/java/ru/procoins/reborn/data/repository/LedgerRepositoryImpl.kt#emptyToEmpty" to
            (2 to "guard пропускает withContext+Room в tagNamesFor и чтение сессии в createAll"),
    )

    /** Самописное вместо stdlib/JDK: только замены без смены поведения. Кандидаты — нормы в AGENTS.md нет. */
    val stdlib = listOf(
        Triple("sizeZero", Regex("""\.(?:size|length)\s*(?:==|!=|>)\s*0\b"""), "size/length vs 0 -> isEmpty() / isNotEmpty()"),
        Triple("notIsEmpty", Regex("""!\s*[\w.()]+\.is(?:Empty|Blank)\(\)"""), "!x.isEmpty() -> x.isNotEmpty() (isNotBlank)"),
        Triple("filterThenTerminal", Regex("""\.filter\s*\{[^{}]*\}\s*\.(?:size\b|count\(\)|first\(\)|firstOrNull\(\)|last\(\)|lastOrNull\(\)|isEmpty\(\)|isNotEmpty\(\)|any\(\)|none\(\))"""),
            "filter { }.count()/first()/any() -> count { } / first { } / any { } / none { }"),
        Triple("mapSum", Regex("""\.map\s*\{[^{}]*\}\s*\.sum\(\)"""), "map { }.sum() -> sumOf { }"),
        Triple("sortedReversed", Regex("""\.sorted(?:By)?\s*(?:\{[^{}]*\}|\(\))\s*\.reversed\(\)"""), "sorted().reversed() -> sortedDescending() / sortedByDescending { }"),
        Triple("javaMath", Regex("""\bMath\.(?:max|min|abs)\s*\("""), "Math.max/min/abs -> maxOf / minOf / kotlin.math.abs"),
        Triple("legacyDate", Regex("""\bjava\.util\.(?:Date|Calendar)\b|\b(?:SimpleDateFormat|GregorianCalendar)\b|\bCalendar\.getInstance\b"""),
            "java.util.Date/Calendar/SimpleDateFormat -> java.time (как в domain)"),
        Triple("javaCollections", Regex("""\bCollections\.(?:sort|reverse|emptyList|emptyMap|emptySet)\s*\(|\bArrays\.asList\s*\("""),
            "Collections/Arrays.asList -> sorted() / reversed() / emptyList() / listOf()"),
    )

    /** Попадания одного файла: `путь:строка  [id]  сообщение`; комментарии и импорты пропускаются. */
    fun hits(rel: String, lines: List<String>, patterns: List<Triple<String, Regex, String>>): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        lines.forEachIndexed { index, line ->
            if (DeadCode.dcIsCommentOrImport(line)) return@forEachIndexed
            for ((id, regex, message) in patterns) {
                if (regex.containsMatchIn(line)) out += id to "$rel:${index + 1}  [$id]  $message"
            }
        }
        return out
    }

    /** Прогон по `app/src/main/java`: строки кандидатов, включая устаревшие исключения. */
    fun scan(
        root: java.io.File,
        main: java.io.File,
        patterns: List<Triple<String, Regex, String>>,
        accepted: Map<String, Pair<Int, String>>,
    ): List<String> {
        val rows = mutableListOf<String>()
        val acceptedSeen = HashMap<String, Int>()
        for (file in DeadCode.dcKotlinFiles(main).sortedBy { it.path }) {
            val rel = DeadCode.dcRelative(root, file)
            for ((id, row) in hits(rel, file.readLines(), patterns)) {
                val key = "$rel#$id"
                if (key in accepted) acceptedSeen[key] = (acceptedSeen[key] ?: 0) + 1 else rows += row
            }
        }
        for ((key, value) in accepted) {
            val seen = acceptedSeen[key] ?: 0
            if (seen != value.first) rows += "${key.substringBefore('#')}  [stale-accepted]  исключение ${key.substringAfter('#')}: ожидалось ${value.first}, найдено $seen — обновить или удалить"
        }
        return rows
    }
}

tasks.register("checkAuditPatternsSelfTest") {
    group = "verification"
    description = "Самотест шаблонов deadChecks и stdlibAudit: фикстуры dev/checks/fixtures/audit."

    val fixtureDir = layout.projectDirectory.dir("dev/checks/fixtures/audit").asFile

    doLast {
        val tables = AuditPatterns.deadChecks + AuditPatterns.stdlib
        val failures = mutableListOf<String>()
        val covered = mutableSetOf<String>()
        val fixtures = fixtureDir.listFiles { f -> f.isFile && f.name.endsWith(".kt.txt") }?.sortedBy { it.name } ?: emptyList()
        for (f in fixtures) {
            val lines = f.readLines()
            val expect = Regex("""^\s*//\s*expect:\s*([\w, ]+)""").find(lines.firstOrNull().orEmpty())?.groupValues?.get(1)
            if (expect == null) {
                failures += f.name + ": первая строка — '// expect: <id>[,<id>]' или '// expect: none'"
                continue
            }
            val expected = expect.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != "none" }.sorted()
            val hits = AuditPatterns.hits(f.name, listOf("") + lines.drop(1), tables)
            val actual = hits.map { it.first }.sorted()
            covered += actual
            if (expected != actual) {
                failures += f.name + ": expected [" + expected.joinToString(",") + "] got [" + actual.joinToString(",") + "]"
                hits.forEach { failures += "    " + it.second }
            }
        }
        tables.map { it.first }.filter { it !in covered }.forEach { failures += "pattern '$it' has no positive fixture" }
        if (failures.isNotEmpty()) {
            failures.forEach(::println)
            throw GradleException("check-audit-patterns: FAIL (" + failures.size + " problem(s), " + fixtures.size + " fixture(s))")
        }
        println("check-audit-patterns: OK (" + fixtures.size + " fixtures, " + tables.size + " patterns)")
    }
}

tasks.register("deadChecks") {
    group = "verification"
    description = "Мёртвые проверки: тавтологичные guard'ы и лишние обёртки (кандидаты; -PdeadChecksFailOnHits — гейт CI)."
    dependsOn("checkAuditPatternsSelfTest")

    val root = layout.projectDirectory.asFile
    val main = layout.projectDirectory.dir("app/src/main/java").asFile
    val failOnHits = providers.gradleProperty("deadChecksFailOnHits").isPresent && !qualityReportRun
    val reportFile = qualityDir.resolve("deadChecks.txt")

    doLast {
        val rows = AuditPatterns.scan(root, main, AuditPatterns.deadChecks, AuditPatterns.deadChecksAccepted)
        reportFile.parentFile.mkdirs()
        reportFile.writeText(rows.joinToString("\n"))
        rows.forEach(::println)
        println()
        if (rows.isEmpty()) {
            println("deadChecks: 0 кандидатов")
        } else {
            println("deadChecks: " + rows.size + " кандидат(ов); прочитать следующие строки, прежде чем удалять")
            if (failOnHits) {
                throw GradleException("deadChecks: " + rows.size + " кандидат(ов) с -PdeadChecksFailOnHits")
            }
        }
    }
}

tasks.register("stdlibAudit") {
    group = "verification"
    description = "Самописное вместо stdlib/JDK (§9): эквивалентные замены; -PstdlibFailOnHits — гейт CI."
    dependsOn("checkAuditPatternsSelfTest")

    val root = layout.projectDirectory.asFile
    val main = layout.projectDirectory.dir("app/src/main/java").asFile
    val failOnHits = providers.gradleProperty("stdlibFailOnHits").isPresent && !qualityReportRun
    val reportFile = qualityDir.resolve("stdlibAudit.txt")

    doLast {
        val rows = AuditPatterns.scan(root, main, AuditPatterns.stdlib, emptyMap())
        reportFile.parentFile.mkdirs()
        reportFile.writeText(rows.joinToString("\n"))
        rows.forEach(::println)
        println()
        println("stdlibAudit: " + rows.size + " совпадений; каждое — эквивалентная замена на stdlib/JDK")
        if (failOnHits && rows.isNotEmpty()) {
            throw GradleException("stdlibAudit: " + rows.size + " совпадений с -PstdlibFailOnHits")
        }
    }
}

// ---------------------------------------------------------------------------
// Дубли-гейт (AGENTS.md §5, правило трёх §9): сигнатуры клонов общих UI-юнитов.
// Единственная таблица — dev/checks/ui-duplication-signatures.json; .dsh/hooks/scan-ui-duplication.ps1
// и dev/tools/scan-ui-duplication.sh — обёртки над этой задачей. Фикстуры — dev/checks/fixtures/ui-duplication.
// Самотест checkDuplicationSignatures входит в checkRules через dependsOn.
// Перед сканом задача вызывает DupGate.load: объект не читает файл при конфигурации.
// ---------------------------------------------------------------------------

object DupGate {
    class DupSignature(
        val id: String,
        val kind: String, // "text" — Re по файлу без комментариев/импортов; "fun" — Require/Forbid в одной top-level функции
        val re: Regex? = null,
        val require: List<Regex> = emptyList(),
        val forbid: List<Regex> = emptyList(),
        val allow: Map<String, String> = emptyMap(), // путь -> причина (причина обязательна, файл должен существовать)
        val msg: String,
    )

    private var ready = false
    var dupSignatures: List<DupSignature> = emptyList()
        private set

    fun load(file: File) {
        @Suppress("UNCHECKED_CAST")
        val rows = groovy.json.JsonSlurper().parse(file) as List<Map<String, Any?>>
        dupSignatures = rows.map { row ->
            fun strings(key: String): List<String> {
                val value = row[key] ?: return emptyList()
                return (value as List<*>).map { it.toString() }
            }
            val allowRaw = row["allow"]
            val allow = if (allowRaw is Map<*, *>) {
                allowRaw.entries.associate { it.key.toString() to it.value.toString() }
            } else {
                emptyMap()
            }
            DupSignature(
                id = row["id"].toString(),
                kind = row["kind"].toString(),
                re = (row["re"] as? String)?.let(::Regex),
                require = strings("require").map(::Regex),
                forbid = strings("forbid").map(::Regex),
                allow = allow,
                msg = row["msg"].toString(),
            )
        }
        ready = true
    }

    private fun signatures(): List<DupSignature> {
        if (!ready) {
            throw GradleException("DupGate.load: сначала прочитать dev/checks/ui-duplication-signatures.json")
        }
        return dupSignatures
    }

    // Комментарии и импорты затираются пробелами, переводы строк сохраняются — номера строк
    // совпадают с файлом. Строки и символьные литералы не трогаются: "http://x" не комментарий.
    val dupNoiseRe = Regex("""\"\"\"[\s\S]*?\"\"\"|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|//[^\n]*|/\*[\s\S]*?\*/|(?m)^[ \t]*(?:import|package)\s[^\n]*""")

    fun dupScanText(raw: String): String {
        val text = raw.replace("\r\n", "\n")
        return dupNoiseRe.replace(text) { m ->
            val first = m.value.firstOrNull() ?: ' '
            if (first == '"' || first == '\'') m.value
            else m.value.map { if (it == '\n') '\n' else ' ' }.joinToString("")
        }
    }

    fun dupLineAt(text: String, index: Int): Int = text.substring(0, index).count { it == '\n' } + 1

    val dupTopFunRe = Regex("""(?m)^(?:(?:private|internal|public|inline)\s+)*fun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)""")

    fun dupFunChunks(text: String): List<Pair<String, String>> {
        val matches = dupTopFunRe.findAll(text).toList()
        return matches.mapIndexed { k, m ->
            val end = if (k + 1 < matches.size) matches[k + 1].range.first else text.length
            m.groupValues[1] to text.substring(m.range.first, end)
        }
    }

    fun dupChunkHit(require: List<Regex>, forbid: List<Regex>, body: String): Boolean =
        require.all { it.containsMatchIn(body) } && forbid.none { it.containsMatchIn(body) }

    // Формат попаданий: «путь:строка - [id] msg» (text) / «путь (fun имя) - [id] msg» (fun).
    fun dupScan(display: String, rel: String, raw: String): List<String> {
        val hits = mutableListOf<String>()
        val text = dupScanText(raw)
        for (sig in signatures()) {
            if (sig.allow.containsKey(rel)) continue
            if (sig.kind == "text") {
                sig.re!!.findAll(text).forEach { m ->
                    hits += display + ":" + dupLineAt(text, m.range.first) + " - [" + sig.id + "] " + sig.msg
                }
            } else {
                for ((name, body) in dupFunChunks(text)) {
                    if (dupChunkHit(sig.require, sig.forbid, body)) {
                        hits += display + " (fun " + name + ") - [" + sig.id + "] " + sig.msg
                    }
                }
            }
        }
        return hits
    }
}

tasks.register("checkDuplicationSignatures") {
    group = "verification"
    description = "Самотест сигнатур дублей: фикстуры dev/checks/fixtures/ui-duplication."

    val root = layout.projectDirectory.asFile
    val fixtureDir = layout.projectDirectory.dir("dev/checks/fixtures/ui-duplication").asFile
    val signatures = layout.projectDirectory.file("dev/checks/ui-duplication-signatures.json").asFile

    doLast {
        DupGate.load(signatures)
        val fixtures = fixtureDir.listFiles { f -> f.isFile && f.name.endsWith(".kt.txt") }
            ?.sortedBy { it.name } ?: emptyList()
        val failures = mutableListOf<String>()
        val covered = mutableSetOf<String>()
        val idRe = Regex(""" - \[([\w\-]+)\] """)
        for (f in fixtures) {
            val text = f.readText()
            val expect = Regex("""^\s*//\s*expect:\s*([\w,\- ]+)""").find(text)
            if (expect == null) {
                failures += f.name + ": первая строка — '// expect: <id>[,<id>]' или '// expect: none'"
                continue
            }
            val expected = expect.groupValues[1].split(',')
                .map { it.trim() }.filter { it.isNotEmpty() && it != "none" }.sorted()
            val hits = DupGate.dupScan(f.name, "fixtures/" + f.name, text)
            val actual = hits.mapNotNull { idRe.find(it)?.groupValues?.get(1) }.sorted()
            covered += actual
            if (expected.joinToString(",") != actual.joinToString(",")) {
                failures += f.name + ": expected [" + expected.joinToString(",") + "] got [" + actual.joinToString(",") + "]"
                hits.forEach { failures += "    " + it }
            }
        }
        for (sig in DupGate.dupSignatures) {
            if (sig.id !in covered) failures += "signature '" + sig.id + "' has no positive fixture"
            for ((path, reason) in sig.allow) {
                if (reason.isBlank()) failures += "signature '" + sig.id + "' allowlists '" + path + "' without a reason"
                if (!root.resolve(path).isFile) {
                    failures += "signature '" + sig.id + "' allowlists a missing file: " + path
                }
            }
        }
        if (failures.isNotEmpty()) {
            failures.forEach(::println)
            throw GradleException("check-duplication-signatures: FAIL (" + failures.size + " problem(s), " + fixtures.size + " fixture(s))")
        }
        println("check-duplication-signatures: OK (" + fixtures.size + " fixtures, " + DupGate.dupSignatures.size + " signatures)")
    }
}

tasks.register("scanUiDuplication") {
    group = "verification"
    description = "Дубли-гейт: -PdupPath=<файл>, -PdupGitDiff или весь app/src/main. Таблица — ui-duplication-signatures.json."

    val root = layout.projectDirectory.asFile
    val signatures = layout.projectDirectory.file("dev/checks/ui-duplication-signatures.json").asFile
    val dupPath = providers.gradleProperty("dupPath").orNull
    val gitDiff = providers.gradleProperty("dupGitDiff").isPresent

    doLast {
        DupGate.load(signatures)
        val files = mutableListOf<File>()
        if (dupPath != null) {
            val given = File(dupPath)
            files += if (given.isAbsolute) given else root.resolve(dupPath)
        } else if (gitDiff) {
            val names = linkedSetOf<String>()
            val queries = listOf(
                arrayOf("diff", "--name-only", "HEAD", "--", "app/src/main"),
                arrayOf("diff", "--cached", "--name-only", "--", "app/src/main"),
                arrayOf("ls-files", "--others", "--exclude-standard", "--", "app/src/main"),
            )
            for (args in queries) {
                ChangeBudget.git(root, *args).orEmpty().lineSequence()
                    .filter { it.endsWith(".kt") }
                    .forEach { names += it }
            }
            names.sorted().forEach { files += root.resolve(it) }
        } else {
            val sources = root.resolve("app/src/main")
            if (sources.isDirectory) {
                sources.walkTopDown()
                    .filter { it.isFile && it.extension == "kt" }
                    .sortedBy { it.invariantSeparatorsPath }
                    .forEach { files += it }
            }
        }
        val hits = mutableListOf<String>()
        for (file in files) {
            if (!file.isFile) continue
            val rel = file.relativeTo(root).invariantSeparatorsPath
            val text = file.readText()
            if (!text.contains("@Composable")) continue
            hits += DupGate.dupScan(rel, rel, text)
        }
        if (hits.isEmpty()) {
            println("scan-ui-duplication: 0 hits")
        } else {
            hits.forEach(::println)
            throw GradleException("scan-ui-duplication: hits " + hits.size)
        }
    }
}

// ---------------------------------------------------------------------------
// Аудит копипаста (PMD CPD, по токенам): pmd-dist 7.30.0, кэш в ~/.gradle. Кластеры —
// кандидаты, не гейт; -PcpdFailOnHits валит сборку для CI. Другие параметры:
// -PcpdSourceDir, -PcpdMinTokens, -PcpdTop, -PcpdExclude (список через запятую).
// ---------------------------------------------------------------------------

val pmdTool = configurations.create("pmdTool") {
    isCanBeConsumed = false
    isTransitive = true
    description = "PMD CPD для задачи cpdAudit."
    // Без java-плагина в корневом проекте атрибуты не заданы — выбираем jre-runtime явно.
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
        attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, objects.named(TargetJvmEnvironment.STANDARD_JVM))
    }
}

dependencies {
    add(pmdTool.name, "net.sourceforge.pmd:pmd-dist:7.30.0")
}

// Путь -> причина (политика как у Allow в дубли-гейте: только структурный факт).
val cpdExclude = mapOf<String, String>()

tasks.register<JavaExec>("cpdAudit") {
    group = "verification"
    description = "Копипаст-аудит по токенам (PMD CPD): кластеры — кандидаты, не приговор."

    classpath(pmdTool)
    // PMD 7: CLI живёт в pmd-cli (транзитивно через pmd-dist).
    mainClass.set("net.sourceforge.pmd.cli.PmdCli")

    val root = layout.projectDirectory.asFile
    val sourceDir = providers.gradleProperty("cpdSourceDir").orElse("app/src/main/java").get()
    val minTokens = providers.gradleProperty("cpdMinTokens").orElse("75").get().toIntOrNull() ?: 75
    val top = providers.gradleProperty("cpdTop").orElse("30").get().toIntOrNull() ?: 30
    val failOnHits = providers.gradleProperty("cpdFailOnHits").isPresent && !qualityReportRun
    val qualityFile = qualityDir.resolve("cpdAudit.txt")
    val cliExclude = providers.gradleProperty("cpdExclude").orNull
        ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
    val reportFile = layout.buildDirectory.file("reports/cpd/cpd.csv").get().asFile

    args(
        listOf(
            "cpd", "--minimum-tokens", minTokens.toString(), "-l", "kotlin",
            "-e", "UTF-8", "-d", root.resolve(sourceDir).absolutePath,
            "-f", "csv", "-r", reportFile.absolutePath, "--no-fail-on-violation",
        ) + (cpdExclude.keys + cliExclude).flatMap { listOf("--exclude", it) },
    )

    doFirst { reportFile.parentFile.mkdirs() }

    doLast {
        if (!reportFile.isFile) throw GradleException("cpdAudit: отчёта нет — PMD не отработал")
        val rows = reportFile.readLines().drop(1).filter { it.isNotBlank() }
        qualityFile.parentFile.mkdirs()
        qualityFile.writeText("")
        if (rows.isEmpty()) {
            println("cpdAudit: no clones >= " + minTokens + " tokens")
            return@doLast
        }
        data class CpdCluster(val score: Int, val text: String)
        fun rel(path: String): String {
            val file = java.io.File(path)
            return if (file.isAbsolute && file.path.startsWith(root.path)) {
                file.relativeTo(root).invariantSeparatorsPath
            } else {
                path
            }
        }
        val clusters = rows.mapNotNull { line ->
            val c = line.split(',').map { it.trim('"') }
            if (c.size < 4) return@mapNotNull null
            val occurrences = c[2].toIntOrNull() ?: return@mapNotNull null
            val locs = mutableListOf<String>()
            var broken = false
            for (i in 0 until occurrences) {
                val lineNo = c.getOrNull(3 + 2 * i)
                val path = c.getOrNull(4 + 2 * i)
                if (lineNo == null || path == null) {
                    broken = true
                    break
                }
                locs += rel(path) + ":" + lineNo
            }
            if (broken) return@mapNotNull null
            CpdCluster(
                score = (c[1].toIntOrNull() ?: 0) * (occurrences - 1),
                text = c[1] + " tokens, " + c[0] + " lines x" + occurrences + "\n    " + locs.joinToString("\n    "),
            )
        }.sortedByDescending { it.score }
        clusters.take(top).forEach { println(it.text) }
        qualityFile.writeText(clusters.joinToString("\n") { it.text.replace("\n    ", " | ") })
        println("cpdAudit: " + clusters.size + " cluster(s) >= " + minTokens + " tokens; report " + reportFile.path)
        if (failOnHits) throw GradleException("cpdAudit: " + clusters.size + " cluster(s) with -PcpdFailOnHits")
    }
}

// ---------------------------------------------------------------------------
// Бюджет change-set (AGENTS.md §9): ≤ 12 файлов кода и ресурсов, ≤ 400 строк
// (добавленные + удалённые), ≤ 4 новых .kt. Не считаются: app/schemas/*.json,
// *.md и материалы dev/ кроме dev/checks и dev/tools (документы, дизайн, прототип).
// База: незакоммиченное против HEAD, на чистом дереве — последний коммит (HEAD~1);
// -PbudgetBase=<ref> — против произвольной ревизии (например, origin/main).
// ---------------------------------------------------------------------------

object ChangeBudget {
    const val MAX_FILES = 12
    const val MAX_LINES = 400
    const val MAX_NEW_KT = 4

    class Change(val path: String, val lines: Int, val added: Boolean)

    fun counted(path: String): Boolean =
        !path.startsWith("app/schemas/") && !path.endsWith(".md") &&
            (!path.startsWith("dev/") || path.startsWith("dev/checks/") || path.startsWith("dev/tools/"))

    private val useCaseDecl = Regex("""\bclass\s+(\w+UseCase)\b""")

    fun useCaseNames(text: String): Set<String> = useCaseDecl.findAll(text).map { it.groupValues[1] }.toSet()

    /** Use case'ы, которых нет в [base] и чьё имя не встречается в тестах (§9: новый use case — с JVM-тестом). */
    fun untestedUseCases(base: Set<String>, current: Set<String>, testBlob: String): List<String> =
        (current - base).filter { !Regex("""\b$it\b""").containsMatchIn(testBlob) }.sorted()

    /** Объявления use case'ов в `app/src/main/java` ревизии [ref]. */
    fun useCasesAt(root: File, ref: String): Set<String> =
        useCaseNames(git(root, "grep", "-h", "-E", "class [A-Za-z0-9_]+UseCase", ref, "--", "app/src/main/java").orEmpty())

    fun git(root: File, vararg args: String): String? {
        // stderr отдельно: предупреждение git про CRLF иначе попадает в --numstat.
        val process = ProcessBuilder(listOf("git") + args).directory(root).start()
        val out = process.inputStream.bufferedReader().use { it.readText() }
        process.errorStream.bufferedReader().use { it.readText() }
        return if (process.waitFor() == 0) out else null
    }

    /** Изменения против [base]; `null` — коммит против родителя. */
    fun changes(root: File, base: String?, commit: Boolean): List<Change> {
        val range = if (commit) arrayOf("HEAD~1", "HEAD") else arrayOf(base ?: "HEAD")
        val added = git(root, "diff", "--no-renames", "--name-only", "--diff-filter=A", *range)
            .orEmpty().lines().filter { it.isNotBlank() }.toSet()
        val tracked = git(root, "diff", "--no-renames", "--numstat", *range)
            ?: throw GradleException("checkChangeBudget: git diff ${range.joinToString(" ")} не выполнился")
        val result = tracked.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3) return@mapNotNull null
            val path = parts[2]
            Change(path, (parts[0].toIntOrNull() ?: 0) + (parts[1].toIntOrNull() ?: 0), path in added)
        }.toMutableList()
        if (!commit) {
            git(root, "ls-files", "--others", "--exclude-standard").orEmpty().lines()
                .filter { it.isNotBlank() }
                .forEach { path ->
                    val file = root.resolve(path)
                    val lines = runCatching { file.readLines().size }.getOrDefault(0)
                    result += Change(path, lines, true)
                }
        }
        return result
    }
}

tasks.register("checkChangeBudgetSelfTest") {
    group = "verification"
    description = "Самотест бюджета §9: какие пути считаются в change-set."

    doLast {
        val cases = mapOf(
            "app/src/main/java/ru/procoins/reborn/ui/Foo.kt" to true,
            "app/src/main/res/values/strings.xml" to true,
            "app/build.gradle.kts" to true,
            "gradle/libs.versions.toml" to true,
            "dev/checks/root-checks.gradle.kts" to true,
            "dev/tools/quick-check.sh" to true,
            "app/schemas/ru.procoins.reborn.data.local.db.AppDatabase/4.json" to false,
            "README.md" to false,
            "dev/checks/README.md" to false,
            "dev/brd/brd-02-ledger.md" to false,
            "dev/skills/procoins-html-mockup/prototype/app.js" to false,
            "dev/docs/demo/x.png" to false,
        )
        val failures = cases.filter { (path, want) -> ChangeBudget.counted(path) != want }
            .map { (path, want) -> "counted($path) должен быть $want" }.toMutableList()
        val current = ChangeBudget.useCaseNames(
            "class OldUseCase(\nclass TestedUseCase(\nclass LonelyUseCase(\nclass LonelyUseCaseFactory\nclass Helper",
        )
        if (current != setOf("OldUseCase", "TestedUseCase", "LonelyUseCase")) failures += "useCaseNames: $current"
        val untested = ChangeBudget.untestedUseCases(setOf("OldUseCase"), current, "TestedUseCase(repo)\nLonelyUseCaseFactory()")
        if (untested != listOf("LonelyUseCase")) failures += "untestedUseCases: ожидался [LonelyUseCase], получено $untested"
        if (failures.isNotEmpty()) {
            failures.forEach(::println)
            throw GradleException("check-change-budget-self-test: FAIL (${failures.size})")
        }
        println("check-change-budget-self-test: OK (${cases.size} paths, use case by diff)")
    }
}

tasks.register("checkChangeBudget") {
    group = "verification"
    description = "Бюджет change-set (AGENTS.md §9): файлы, строки, новые .kt."
    dependsOn("checkChangeBudgetSelfTest")

    val root = layout.projectDirectory.asFile
    val base = providers.gradleProperty("budgetBase").orNull
    val reportRun = qualityReportRun
    val reportFile = qualityDir.resolve("checkChangeBudget.txt")

    doLast {
        reportFile.parentFile.mkdirs()
        val dirty = base == null &&
            !ChangeBudget.git(root, "status", "--porcelain").isNullOrBlank()
        val commit = base == null && !dirty
        if (commit && ChangeBudget.git(root, "rev-parse", "--verify", "-q", "HEAD~1") == null) {
            println("checkChangeBudget: у HEAD нет родителя — сравнивать не с чем")
            reportFile.writeText("WHAT\tу HEAD нет родителя — сравнивать не с чем")
            return@doLast
        }
        val what = when {
            base != null -> "дерево против $base"
            dirty -> "незакоммиченное против HEAD"
            else -> "последний коммит (HEAD~1..HEAD)"
        }
        val all = ChangeBudget.changes(root, base, commit)
        val counted = all.filter { ChangeBudget.counted(it.path) }
        val lines = counted.sumOf { it.lines }
        val newKt = counted.count { it.added && it.path.endsWith(".kt") }

        println("checkChangeBudget: $what")
        counted.sortedBy { it.path }.forEach { println("  ${if (it.added) "+" else " "} ${it.path}  ${it.lines}") }
        val skipped = all.size - counted.size
        if (skipped > 0) println("  (не считаются: $skipped — схемы, документы, дизайн)")

        val failures = mutableListOf<String>()
        if (counted.size > ChangeBudget.MAX_FILES) failures += "файлов ${counted.size} > ${ChangeBudget.MAX_FILES}"
        if (lines > ChangeBudget.MAX_LINES) failures += "строк $lines > ${ChangeBudget.MAX_LINES}"
        if (newKt > ChangeBudget.MAX_NEW_KT) failures += "новых .kt $newKt > ${ChangeBudget.MAX_NEW_KT}"

        val sources = { dir: String ->
            root.resolve(dir).walkTopDown().filter { it.isFile && it.extension == "kt" }.joinToString("\n") { it.readText() }
        }
        val untested = ChangeBudget.untestedUseCases(
            ChangeBudget.useCasesAt(root, if (commit) "HEAD~1" else base ?: "HEAD"),
            ChangeBudget.useCaseNames(sources("app/src/main/java")),
            sources("app/src/test"),
        )
        untested.forEach { println("  usecase-test  $it — новый use case без ссылки в app/src/test") }
        if (untested.isNotEmpty()) failures += "новый use case без JVM-теста: ${untested.joinToString()}"
        val summary = "файлов ${counted.size}/${ChangeBudget.MAX_FILES}, строк $lines/${ChangeBudget.MAX_LINES}, " +
            "новых .kt $newKt/${ChangeBudget.MAX_NEW_KT}"
        println("checkChangeBudget: $summary")
        reportFile.writeText((listOf("WHAT\t$what", "SUMMARY\t$summary") + failures.map { "FAIL\t$it" }).joinToString("\n"))
        if (failures.isNotEmpty() && !reportRun) {
            throw GradleException("checkChangeBudget: нарушен §9 — ${failures.joinToString("; ")}; разбейте change-set или добавьте тест")
        }
    }
}

// ---------------------------------------------------------------------------
// Отчёт качества (AGENTS.md §16): `./gradlew qualityReport` гоняет гейты четырёх классов дефектов
// и пишет build/reports/quality/report.md. Отчёт только пересказывает строки гейтов: вердикт
// «Править» — нарушение правила, «Решить» — кандидат, вердикт после чтения кода.
// ---------------------------------------------------------------------------

object QualityReport {
    const val ARCH = "Архитектура"
    const val RULES = "Прочие правила проекта"

    /** Правило → (раздел, что значит строка). Самотест требует строку на каждое правило RuleGate. */
    val titles = mapOf(
        "domain-import" to (ARCH to "`domain` ссылается на Android, данные или UI (§3)"),
        "data-imports-ui" to (ARCH to "`data` ссылается на `ui` (§3)"),
        "ui-imports-data" to (ARCH to "`ui` ссылается на `data` мимо use case'ов (§3)"),
        "forbidden-stack" to (ARCH to "запрещённый стек в сборке: Hilt, kapt, Retrofit и т. п. (§2)"),
        "mvi-shape" to (ARCH to "форма MVI: не sealed interface, эффект без `UiEffect` или нет `handleEvent` (§4)"),
        "mutable-flow-public" to (ARCH to "`MutableStateFlow`/`MutableSharedFlow` торчит наружу (§4)"),
        "statein-policy" to (ARCH to "`stateIn` без `WhileSubscribed(5_000)` (§4)"),
        "viewmodel-catch" to (ARCH to "широкий `catch` без проброса отмены (§4)"),
        "coroutines" to (ARCH to "`GlobalScope`, `runBlocking` или `collectAsState()` (§4)"),
        "eagerly" to (ARCH to "`SharingStarted.Eagerly` (§4)"),
        "view-system" to (ARCH to "View-система или LiveData (§5)"),
        "xml-layout" to (ARCH to "XML-разметка вместо Compose (§5)"),
        "banned-nav" to (ARCH to "нижняя панель, DockedToolbar или FAB-меню вместо плавающего тулбара (§5)"),
        "navigate-literal" to (ARCH to "маршрут строкой, а не из `AppRoutes` (§5)"),
        "dup-ui" to (ARCH to "общий UI-компонент собран заново руками (§5, правило трёх §9)"),
        "hex-Color" to (RULES to "цвет вне `ui/theme` (§6)"),
        "inline-font" to (RULES to "кегль или шрифт вне `ui/theme` (§6)"),
        "MaterialTheme.typography" to (RULES to "M3-слот вместо `AppType` (§6)"),
        "inline-dp" to (RULES to "размер в коде, а не в `dimens.xml` (§6)"),
        "text-literal" to (RULES to "текст в коде, а не в `strings.xml` (§6)"),
        "todo" to (RULES to "TODO/FIXME/HACK в коде (§9)"),
        "bang-bang" to (RULES to "`!!` (§4)"),
        "thread-sleep" to (RULES to "`Thread.sleep` (§4)"),
        "log-output" to (RULES to "вывод в Logcat или консоль (§8)"),
        "destructive-migration" to (RULES to "деструктивная миграция или DROP TABLE (§7)"),
        "manifest-privacy" to (RULES to "манифест без запрета бэкапа (§8)"),
        "bloat" to (RULES to "файл длиннее 1000 строк (§9)"),
        "schema-version" to (RULES to "VERSION не совпадает с последней схемой Room (§7)"),
        "schema-gap" to (RULES to "пропуск в ряду схем Room (§7)"),
        "schema-migration" to (RULES to "нет миграции между соседними схемами (§7)"),
        "schema-all" to (RULES to "миграция не добавлена в `AppMigrations.ALL` (§7)"),
        "schema-column" to (RULES to "новый столбец не упомянут в миграции (§7)"),
        "schema-identity" to (RULES to "схема изменена без подъёма VERSION (§7)"),
    )

    class Results(
        val tree: String,
        val rules: List<String>,
        val stdlib: List<String>,
        val deadChecks: List<String>,
        val deadCode: Map<String, List<String>>,
        val cpd: List<String>,
        val budget: Map<String, List<String>>,
        val warningsFlag: List<String>,
    )

    private fun code(s: String) = "`" + s.trim().replace('`', '\'') + "`"

    private fun StringBuilder.rows(rows: List<String>, empty: String, line: (String) -> String) {
        if (rows.isEmpty()) appendLine(empty) else rows.forEach { appendLine("- " + line(it)) }
        appendLine()
    }

    fun render(r: Results): String = buildString {
        val deadGate = DeadCode.gateRows(r.deadCode)
        val deadRows = r.deadCode.flatMap { (section, rows) -> rows.map { section to it } }
        val keep = deadRows.filter { it.second.contains("documented test seam") }
        val notes = deadRows.filter { it.first == "R8" && !Regex("""^(class|method|getter) """).containsMatchIn(it.second) }
        val decide = deadRows.filter { it.second !in deadGate && it !in keep && it !in notes }
        val budgetFails = r.budget["FAIL"].orEmpty()
        val gates = listOf(
            Triple("checkRules", "правила и архитектура (§3–§9)", r.rules.size),
            Triple("stdlibAudit -PstdlibFailOnHits", "самописное вместо stdlib/JDK (§9)", r.stdlib.size),
            Triple("deadChecks -PdeadChecksFailOnHits", "лишние проверки", r.deadChecks.size),
            Triple("deadCodeAudit -PdeadCodeFailOnHits", "мёртвый код (§9)", deadGate.size),
            Triple("cpdAudit -PcpdFailOnHits", "копипаст по токенам (CPD)", r.cpd.size),
            Triple("checkChangeBudget", "бюджет change-set и тест нового use case (§9)", budgetFails.size),
            Triple("checkRulesDoc", "`allWarningsAsErrors` включён (§10)", r.warningsFlag.size),
        )
        val red = gates.filter { it.third > 0 }

        appendLine("# Отчёт качества GoPinkMoney")
        appendLine()
        appendLine(r.tree)
        appendLine()
        appendLine("Собран командой `./gradlew qualityReport`: каждая строка — вывод проверки, не мнение. " +
            "**Править** — нарушение правила; **Решить** — кандидат, вердикт «Править» или «Оставить» после чтения кода (§16).")
        appendLine()
        appendLine("## Итог")
        appendLine()
        appendLine(
            if (red.isEmpty()) "**Все ${gates.size} гейтов зелёные.**"
            else "**Красных гейтов: ${red.size} из ${gates.size}** — " + red.joinToString("; ") { "${it.second}: ${it.third}" } + ".",
        )
        appendLine("Кандидатов на решение: ${decide.size}. Сборка и тесты в отчёт не входят: `dev/tools/quick-check.sh`.")
        appendLine()
        appendLine("| Гейт | Что проверяет | Нарушений |")
        appendLine("|---|---|---|")
        gates.forEach { appendLine("| `./gradlew ${it.first}` | ${it.second} | ${it.third} |") }
        appendLine()

        appendLine("## 1. Самописное вместо stdlib/JDK")
        appendLine()
        rows(r.stdlib, "Нарушений нет.") { code(it) + " — **Править**: есть эквивалент в stdlib/JDK." }
        appendLine("## 2. Лишние проверки")
        appendLine()
        if (r.warningsFlag.isEmpty()) {
            appendLine("Компилятор: `allWarningsAsErrors` включён — лишние `?.`, `!!`, elvis, `is` и cast валят `./gradlew :app:compileDebugKotlin`.")
        } else {
            r.warningsFlag.forEach { appendLine("- " + code(it) + " — **Править**.") }
        }
        appendLine()
        rows(r.deadChecks, "Шаблонных лишних проверок нет.") { code(it) + " — **Править**: проверка не меняет результат." }
        appendLine("## 3. Мёртвый код")
        appendLine()
        rows(deadGate, "Объявлений без ссылок и без KDoc «test seam» нет.") {
            code(it) + " — **Править**: удалить или пометить KDoc «test seam» с тестом (§9)."
        }
        if (keep.isNotEmpty()) {
            appendLine("Оставить (test seam с KDoc и тестом, §9):")
            keep.forEach { appendLine("- " + code(it.second)) }
            appendLine()
        }
        if (decide.isNotEmpty()) {
            appendLine("Решить после чтения кода:")
            decide.forEach { appendLine("- ${it.first}: " + code(it.second) + " — **Решить**.") }
            appendLine()
        }
        notes.forEach { appendLine("Примечание R8: ${it.second}.") }
        if (notes.isNotEmpty()) appendLine()

        appendLine("## 4. Архитектура и правила проекта")
        appendLine()
        val byClass = r.rules.groupBy { titles[RuleGate.ruleOf(it)]?.first ?: RULES }
        for (section in listOf(ARCH, RULES)) {
            appendLine("### $section")
            appendLine()
            rows(byClass[section].orEmpty(), "Нарушений нет.") { hit ->
                val id = RuleGate.ruleOf(hit)
                code(hit.substringBefore("  ")) + " " + (titles[id]?.second ?: id) + ": " +
                    code(hit.substringAfter("  $id  ", "")) + " — **Править**."
            }
        }
        appendLine("### Копипаст (CPD)")
        appendLine()
        rows(r.cpd, "Кластеров нет.") { code(it) + " — **Править**: вынести общее (гейт CI)." }
        appendLine("### Бюджет change-set")
        appendLine()
        (r.budget["WHAT"].orEmpty() + r.budget["SUMMARY"].orEmpty()).forEach { appendLine("- $it") }
        budgetFails.forEach {
            appendLine("- $it — **Править**: " + if (it.startsWith("новый use case")) "добавить JVM-тест (§9)." else "разбить change-set.")
        }
        appendLine()

        appendLine("## Только вручную")
        appendLine()
        appendLine("- Дубль use case'а по смыслу: одна формула под разными именами (§3) — текстом не ловится.")
        appendLine("- Расчёты в `ui` (§3) и дубль валидации между слоями — нужен смысл кода.")
        appendLine("- Самописное, не сводимое к шаблону: свой цикл вместо `groupBy`, своя дата вместо `java.time`.")
        appendLine("- Длина тестов и `dev/checks`: лимит 1000 строк проверяется только в `app/src/main`.")
        appendLine()
        appendLine("## Как проверить")
        appendLine()
        appendLine("```bash")
        appendLine("./gradlew qualityReport   # этот отчёт: build/reports/quality/report.md")
        gates.forEach { appendLine("./gradlew ${it.first}") }
        appendLine("```")
    }
}

tasks.register("checkQualityReportSelfTest") {
    group = "verification"
    description = "Самотест отчёта качества: подписи правил и вердикты."

    doLast {
        val failures = mutableListOf<String>()
        val ids = RuleGate.lineRules.map { it.id } + RuleGate.fileRules + "dup-ui"
        ids.filter { it !in QualityReport.titles }.forEach { failures += "правило '$it' без подписи в QualityReport.titles" }
        val empty = QualityReport.Results("t", emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyMap(), emptyList())
        if (!QualityReport.render(empty).contains("Все 7 гейтов зелёные")) failures += "пустой прогон не дал «Все 7 гейтов зелёные»"
        val dirty = QualityReport.render(
            QualityReport.Results(
                "t",
                listOf(RuleGate.UI + "A.kt:3  ui-imports-data  import ru.procoins.reborn.data.X"),
                emptyList(), emptyList(),
                mapOf(
                    "UNREFERENCED" to listOf("fun orphan  a.kt:1  main=0 test=0"),
                    "TEST-ONLY" to listOf("fun seam  a.kt:2  main=1 test=1  documented test seam (keep)"),
                    "RES-UNUSED" to listOf("string x  strings.xml  main=0 test=0"),
                ),
                emptyList(), mapOf("FAIL" to listOf("строк 500 > 400")), emptyList(),
            ),
        )
        listOf(
            "Красных гейтов: 3 из 7", "Кандидатов на решение: 1", "`ui` ссылается на `data`",
            "`fun orphan  a.kt:1  main=0 test=0` — **Править**", "- `fun seam", "RES-UNUSED: `string x",
            "строк 500 > 400 — **Править**",
        ).filter { it !in dirty }.forEach { failures += "в отчёте нет «$it»" }
        if (failures.isNotEmpty()) {
            failures.forEach(::println)
            throw GradleException("check-quality-report-self-test: FAIL (${failures.size})")
        }
        println("check-quality-report-self-test: OK (${ids.size} rules titled)")
    }
}

tasks.register("qualityReport") {
    group = "verification"
    description = "Отчёт качества по четырём классам дефектов: build/reports/quality/report.md (§16). Гейты не валят прогон."
    dependsOn("checkQualityReportSelfTest", "checkRules", "stdlibAudit", "deadChecks", "deadCodeAudit", "cpdAudit", "checkChangeBudget")

    val root = layout.projectDirectory.asFile
    val dir = qualityDir

    doLast {
        fun rows(name: String): List<String> = dir.resolve("$name.txt").takeIf { it.isFile }?.readLines()
            ?.filter { it.isNotBlank() } ?: throw GradleException("qualityReport: нет ${dir.resolve("$name.txt")}")
        fun tabbed(name: String) = rows(name).groupBy({ it.substringBefore('\t') }, { it.substringAfter('\t') })
        val head = ChangeBudget.git(root, "rev-parse", "--short", "HEAD")?.trim() ?: "?"
        val dirty = ChangeBudget.git(root, "status", "--porcelain").orEmpty().lines().count { it.isNotBlank() }
        val tree = "Дерево: `$head`" + (if (dirty > 0) " + $dirty незакоммиченных путей" else ", чистое") +
            " · ${java.time.LocalDate.now()}"
        val warnings = RulesDoc.warningsGate(
            root.resolve("dev/AGENTS.md").readText(),
            root.resolve("app/build.gradle.kts").readText(),
        )
        val report = QualityReport.render(
            QualityReport.Results(
                tree, rows("checkRules"), rows("stdlibAudit"), rows("deadChecks"), tabbed("deadCodeAudit"),
                rows("cpdAudit"), tabbed("checkChangeBudget"), warnings,
            ),
        )
        val out = dir.resolve("report.md")
        out.writeText(report)
        println(report.substringAfter("## Итог").substringBefore("## 1.").trim())
        println()
        println("qualityReport: ${out.path}")
    }
}
