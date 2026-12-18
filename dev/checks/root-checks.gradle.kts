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
 * `android.*` в `domain` · `Text("…")`-литерал (кроме `·`/`›` и `$`-шаблонов) ·
 * `LiveData`/`findViewById` · широкий `catch (Exception)` в ViewModel без предшествующего
 * `catch (CancellationException)` с `throw` · файл длиннее 1000 строк · `!!`/`SharingStarted.Eagerly`/
 * `Thread.sleep` · дубль общего UI-юнита (сигнатуры дубли-гейта, фикстуры `dev/checks/fixtures/`) ·
 * схема Room (`VERSION` ↔ `app/schemas` ↔ цепочка миграций). Копипаст-аудит — задача `cpdAudit`
 * (PMD CPD). Остальное — ревью по §5–§7.
 *
 * Схема Room проверяется по существу: `VERSION` совпадает с последней экспортированной схемой,
 * ряд `app/schemas` непрерывен, на каждый шаг есть `Migration(from, to)` и он в `ALL`, новый
 * столбец упомянут в SQL миграции, а схема текущей версии не расходится с `HEAD` (правка
 * схемы «на месте» вместо новой версии — ошибка). Без git сверка с `HEAD` пропускается,
 * остальные проверки работают.
 */
tasks.register("checkRules") {
    group = "verification"
    description = "Механические правила проекта (AGENTS.md §5–§9)."

    // Самотест сигнатур дублей первым: протухшая сигнатура не должна выглядеть «чисто».
    dependsOn("checkDuplicationSignatures")

    val sources = layout.projectDirectory.dir("app/src/main/java").asFile
    val theme = sources.resolve("ru/procoins/reborn/ui/theme")
    val domain = sources.resolve("ru/procoins/reborn/domain")
    val ui = sources.resolve("ru/procoins/reborn/ui")

    doLast {
        val violations = mutableListOf<String>()

        fun relative(file: File): String = file.relativeTo(projectDir).invariantSeparatorsPath

        fun report(file: File, line: Int, rule: String, text: String) {
            violations += "${relative(file)}:$line  $rule  ${text.trim()}"
        }

        fun scan(directory: File, rule: String, pattern: Regex, exclude: Set<File> = emptySet()) {
            if (!directory.isDirectory) return
            directory.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filterNot { file -> exclude.any { file.startsWith(it) } }
                .forEach { file ->
                    file.readLines().forEachIndexed { index, text ->
                        if (pattern.containsMatchIn(text)) report(file, index + 1, rule, text)
                    }
                }
        }

        val ignoreCase = setOf(RegexOption.IGNORE_CASE)

        // 1. Цвет живёт только в теме.
        scan(sources, "hex-Color", Regex("""Color\(0x""", ignoreCase), setOf(theme))

        // 2. Кегль живёт только в теме.
        scan(
            sources,
            "inline-font",
            Regex("""fontSize\s*=|FontWeight\(|FontFamily\(""", ignoreCase),
            setOf(theme),
        )

        // 3. Экран берёт слот AppType, а не M3-слот.
        scan(
            ui,
            "MaterialTheme.typography",
            Regex("""MaterialTheme\.typography\.""", ignoreCase),
            setOf(theme),
        )

        // 4. Размер живёт только в dimens.xml; `0.dp` разрешён.
        scan(ui, "inline-dp", Regex("""(?<![\w.])(?!0\.dp)\d+(\.\d+)?\.dp\b""", ignoreCase))

        // 5. Коррутины: без GlobalScope/runBlocking, состояние читается через lifecycle.
        scan(sources, "coroutines", Regex("""GlobalScope|runBlocking|collectAsState\(""", ignoreCase))

        // 6. В коде нет открытых задач.
        scan(sources, "todo", Regex("""(?<![A-Za-z])(TODO|FIXME|HACK)(?![A-Za-z])""", ignoreCase))

        // 7. В экран не зашит литеральный текст: только строки из strings.xml.
        scan(
            ui,
            "text-literal",
            Regex("Text\\(\"[^\"\\\$·›]*\"", ignoreCase),
            setOf(theme),
        )

        // 8. Без legacy View-системы.
        scan(
            sources,
            "view-system",
            Regex("""findViewById\(|androidx\.lifecycle\.(MutableLiveData|LiveData)|LiveData<""", ignoreCase),
        )

        // 9. Домен не знает про Android.
        scan(domain, "domain-android", Regex("^import (android|androidx)\\.", ignoreCase))

        // 10. Файл длиннее 1000 строк делится.
        sources.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val count = file.readLines().size
                if (count > 1000) violations += "${relative(file)}:$count  bloat  lines: $count of 1000"
            }

        // 11. Схема Room: версия, экспортированная схема и цепочка миграций правятся вместе (§7).
        val database = sources.resolve("ru/procoins/reborn/data/local/db/AppDatabase.kt")
        val schemaDirectory = layout.projectDirectory
            .dir("app/schemas/ru.procoins.reborn.data.local.db.AppDatabase")
            .asFile
        if (database.isFile) {
            val source = database.readText()
            val sourceLines = source.lines()
            val compact = source.filterNot { it.isWhitespace() }
            val anchor = (sourceLines.indexOfFirst { it.contains("const val VERSION") } + 1)
                .coerceAtLeast(1)
            val version = sourceLines.firstOrNull { it.contains("const val VERSION") }
                ?.substringAfter("=")
                ?.filter { it.isDigit() }
                ?.toIntOrNull()
            val exported = (schemaDirectory.listFiles() ?: emptyArray())
                .filter { it.extension == "json" }
                .mapNotNull { it.nameWithoutExtension.toIntOrNull() }
                .sorted()

            if (version == null) {
                report(database, 1, "schema-version", "нет const val VERSION = N")
            } else if (exported.maxOrNull() != version) {
                report(
                    database,
                    anchor,
                    "schema-version",
                    "VERSION = $version, последняя схема — ${exported.maxOrNull() ?: "нет"}",
                )
            }
            if (exported.isNotEmpty() && exported != (1..exported.last()).toList()) {
                report(
                    database,
                    anchor,
                    "schema-gap",
                    "схемы ${exported.joinToString()} — ряд должен быть непрерывным от 1",
                )
            }

            if (compact.contains(".fallbackToDestructiveMigration(")) {
                report(
                    database,
                    anchor,
                    "schema-destructive",
                    "fallbackToDestructiveMigration запрещён (§7)",
                )
            }

            exported.filter { it > 1 }.forEach { to ->
                val from = to - 1
                val registered = compact.contains("Migration($from,$to)") ||
                    compact.contains("Migration($from,$from+1)")
                if (!registered) report(database, anchor, "schema-migration", "нет Migration($from, $to)")
            }

            sourceLines.filter { it.contains("= object : Migration") }
                .map { line ->
                    line.substringBefore("=").substringAfter("val ")
                        .substringBefore(":").trim()
                }
                .filter { it.isNotEmpty() }
                .forEach { name ->
                    if (source.split(name).size - 1 < 2) {
                        report(database, anchor, "schema-all", "миграция $name не добавлена в AppMigrations.ALL")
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
                                report(
                                    database,
                                    anchor,
                                    "schema-column",
                                    "столбец $table.$column из схемы $to не упомянут в миграции $from → $to",
                                )
                            }
                        }
                    }
                }
            }

            exported.lastOrNull()?.let { newest ->
                val file = schemaDirectory.resolve("$newest.json")
                val committed: String? = runCatching {
                    val process = ProcessBuilder("git", "show", "HEAD:" + relative(file))
                        .directory(projectDir)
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
                        database,
                        anchor,
                        "schema-identity",
                        "схема v$newest изменилась без подъёма VERSION: нужна миграция, а не правка схемы на месте",
                    )
                }
            }
        }

        // 12. ViewModel: широкий catch допустим только после проброса отмены (§4).
        ui.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name.endsWith("ViewModel.kt") }
            .forEach { file ->
                val text = file.readText()
                val guardedCatch = Regex(
                    """catch\s*\(\s*(\w+)\s*:\s*CancellationException\s*\)\s*\{\s*(?:(?://[^\n]*\n|/\*.*?\*/)\s*)*throw\s+\1\s*\}\s*catch\s*\(\s*\w+\s*:\s*Exception\s*\)""",
                )
                val guarded = guardedCatch.findAll(text).map { it.range }.toList()
                Regex("""catch\s*\(\s*\w+\s*:\s*Exception\s*\)""").findAll(text).forEach { match ->
                    if (guarded.none { match.range.first in it }) {
                        val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                        val lineText = text.lines().getOrElse(line - 1) { "" }
                        report(file, line, "viewmodel-catch", lineText)
                    }
                }
            }

        // 13. Анти-джанк из audit-кита (AGENTS.md §4): !! , Eagerly, Thread.sleep.
        scan(sources, "bang-bang", Regex("""\w!!"""))
        scan(sources, "eagerly", Regex("""SharingStarted\.Eagerly"""))
        scan(sources, "thread-sleep", Regex("""Thread\.sleep\s*\("""))

        // 14. Дубли-гейт (AGENTS.md §5, правило трёх §9): hand-rolled копии общих UI-юнитов.
        // Сигнатуры и фикстуры — dupSignatures / checkDuplicationSignatures ниже.
        sources.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.readText().contains("@Composable") }
            .forEach { file ->
                val rel = relative(file)
                dupScan(rel, rel, file.readText()).forEach { hit ->
                    val cut = hit.indexOf(" - [")
                    violations += if (cut < 0) hit else hit.substring(0, cut) + "  dup-ui" + hit.substring(cut + 3)
                }
            }

        if (violations.isEmpty()) {
            println("check-rules: 0 violations")
        } else {
            violations.forEach(::println)
            throw GradleException("check-rules: violations ${violations.size}")
        }
    }
}

// ---------------------------------------------------------------------------
// Аудит мёртвого кода и мёртвых проверок (кандидаты, не приговор).
// Задачи ничего не удаляют и не валят сборку: перед удалением нужен второй
// сигнал (Lint UnusedResources, R8 usage.txt или ручная проверка вызовов).
// ---------------------------------------------------------------------------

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

tasks.register("deadCodeAudit") {
    group = "verification"
    description = "Мёртвый код: объявления, DAO/репозитории и ресурсы (кандидаты)."

    val root = layout.projectDirectory.asFile
    val src = layout.projectDirectory.dir("app/src").asFile
    val main = layout.projectDirectory.dir("app/src/main/java").asFile
    val test = layout.projectDirectory.dir("app/src/test/java").asFile
    val r8ReportPath = providers.gradleProperty("r8Report").orNull
        ?: "app/build/outputs/mapping/release/usage.txt"

    doLast {
        val mainFiles = dcKotlinFiles(main)
        val testFiles = dcKotlinFiles(test)
        val mainLines = mainFiles.associateWith { it.readLines() }
        val previews = mainLines.mapValues { (_, lines) -> dcPreviewRanges(lines) }
        val mainBlob = mainFiles.joinToString("\n") { it.readText() }
        val testBlob = testFiles.joinToString("\n") { it.readText() }
        val mainWithoutPreview = mainLines.entries.joinToString("\n") { (file, lines) ->
            val ranges = previews.getValue(file)
            lines.filterIndexed { index, _ -> !dcInRanges(ranges, index) }.joinToString("\n")
        }
        val mainCounts = dcTokens(mainBlob)
        val previewlessCounts = dcTokens(mainWithoutPreview)
        val testCounts = dcTokens(testBlob)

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

        val declaration = Regex(
            """^\s*(?:@[\w.]+(?:\([^)]*\))?\s+)*(?:(?:public|internal|private|protected|open|abstract|sealed|data|enum|annotation|inline|value|operator|override|suspend|tailrec|external|const|lateinit|final|inner|infix)\s+)*(class|interface|object|fun|val|var|typealias)\s+(?:<[^>]+>\s*)?(?:[A-Za-z_][\w.<>?, ]*\.)?([A-Za-z_][A-Za-z0-9_]*)"""
        )
        val skipNames = setOf(
            "invoke", "copy", "equals", "hashCode", "toString", "main", "onCreate",
            "Composable", "Preview",
        )
        val frameworkAnnotation = Regex(
            """@(TypeConverter|Query|Insert|Update|Delete|Upsert|Transaction|RawQuery|SerialName|Serializable|PrimaryKey|ColumnInfo|Embedded|Relation|Keep|JvmStatic|Provides)\b"""
        )
        val overrideLine = Regex("""\boverride\b""")

        for (file in mainFiles) {
            val lines = mainLines.getValue(file)
            val ranges = previews.getValue(file)
            val rel = dcRelative(root, file)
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
                    sections.getValue(section).add(
                        kind + " " + name + "  " + rel + ":" + (index + 1) +
                            "  main=" + mainCount + " test=" + testCount + "  " + hint
                    )
                }
            }
        }

        val apiDirs = listOf(
            main.resolve("ru/procoins/reborn/domain/repository"),
            main.resolve("ru/procoins/reborn/data/local/dao"),
        )
        val allBlob = mainBlob + "\n" + testBlob
        for (file in apiDirs.filter { it.isDirectory }.flatMap { dcKotlinFiles(it) }) {
            val rel = dcRelative(root, file)
            for ((type, block) in dcInterfaceBlocks(file.readText())) {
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
                    if (!declared.containsKey(key)) declared[key] = dcRelative(root, xmlFile)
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
    }
}

tasks.register("deadChecks") {
    group = "verification"
    description = "Мёртвые проверки: тавтологичные guard'ы и лишние обёртки (кандидаты)."

    val root = layout.projectDirectory.asFile
    val main = layout.projectDirectory.dir("app/src/main/java").asFile

    doLast {
        val patterns = listOf(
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
        )
        val accepted: Map<String, String> = mapOf(
            "app/src/main/java/ru/procoins/reborn/data/remote/ProCoinsApi.kt#emptyToEmpty" to
                "guard пропускает сборку JSON и сетевой вызов",
            "app/src/main/java/ru/procoins/reborn/data/repository/LedgerRepositoryImpl.kt#emptyToEmpty" to
                "guard пропускает withContext+Room в tagNamesFor и чтение сессии в createAll",
        )
        var count = 0
        for (file in dcKotlinFiles(main)) {
            val rel = dcRelative(root, file)
            file.readLines().forEachIndexed { index, line ->
                if (dcIsCommentOrImport(line)) return@forEachIndexed
                for ((id, regex, message) in patterns) {
                    if (accepted.containsKey(rel + "#" + id)) continue
                    if (regex.containsMatchIn(line)) {
                        println(rel + ":" + (index + 1) + "  [" + id + "]  " + message)
                        count++
                    }
                }
            }
        }
        println()
        if (count == 0) {
            println("deadChecks: 0 кандидатов")
        } else {
            println("deadChecks: " + count + " кандидат(ов); прочитать следующие строки, прежде чем удалять")
        }
    }
}

// ---------------------------------------------------------------------------
// Дубли-гейт (AGENTS.md §5, правило трёх §9): сигнатуры клонов общих UI-юнитов.
// Порт движка из portable duplication-kit (dev/tools/duplication-kit): та же
// логика, те же сигнатуры, те же фикстуры (dev/checks/fixtures/ui-duplication) —
// один вердикт на Windows и Linux. Самотест сигнатур — checkDuplicationSignatures,
// он входит в checkRules через dependsOn.
// ---------------------------------------------------------------------------

class DupSignature(
    val id: String,
    val kind: String, // "text" — Re по файлу без комментариев/импортов; "fun" — Require/Forbid в одной top-level функции
    val re: Regex? = null,
    val require: List<Regex> = emptyList(),
    val forbid: List<Regex> = emptyList(),
    val allow: Map<String, String> = emptyMap(), // путь -> причина (причина обязательна, файл должен существовать)
    val msg: String,
)

val dupSignatures = listOf(
    DupSignature(
        id = "screen-shell-clone",
        kind = "fun",
        require = listOf(Regex("""\bScaffold\s*\("""), Regex("""\btopBar\s*=""")),
        allow = mapOf(
            "app/src/main/java/ru/procoins/reborn/ui/components/AppScreenScaffold.kt" to
                "IS the shared screen shell (Scaffold + topBar + snackbar + insets)",
        ),
        msg = "screen shell assembled by hand -> use AppScreenScaffold(title, onBack, snackbarHostState, content)",
    ),
    DupSignature(
        id = "tab-shell-clone",
        kind = "fun",
        require = listOf(
            Regex("""\bScaffold\s*\("""),
            Regex("""\bcontentWindowInsets\s*=\s*WindowInsets\s*\(\s*0\s*\)"""),
            Regex("""\bconsumeWindowInsets\s*\("""),
        ),
        allow = mapOf(
            "app/src/main/java/ru/procoins/reborn/ui/navigation/AppNav.kt" to
                "IS the tab shell (MainScaffold: WindowInsets(0) + consumeWindowInsets + floating toolbar)",
        ),
        msg = "tab shell assembled by hand -> screens live inside MainScaffold, no own Scaffold",
    ),
    DupSignature(
        id = "ime-insets-inline",
        kind = "text",
        re = Regex("""inner\.calculate(?:Top|Bottom)Padding\(\)\s*\+"""),
        allow = mapOf(
            "app/src/main/java/ru/procoins/reborn/ui/components/AppInsets.kt" to
                "defines appContentPadding / tabContentPadding - the single place content insets are composed",
        ),
        msg = "content insets assembled by hand -> use appContentPadding(inner) / tabContentPadding(inner)",
    ),
    DupSignature(
        id = "labeled-field-clone",
        kind = "fun",
        require = listOf(Regex("""\bFieldLabel\s*\("""), Regex("""\bBasicTextField\s*\(""")),
        allow = mapOf(
            "app/src/main/java/ru/procoins/reborn/ui/components/AppFields.kt" to
                "defines AppTextField / FieldLabel - the single label + slot pair",
        ),
        msg = "label + field pair assembled by hand -> use AppTextField(label, value, onValueChange)",
    ),
    DupSignature(
        id = "chip-row-clone",
        kind = "fun",
        require = listOf(Regex("""\bFilterChip\s*\(""")),
        allow = mapOf(
            "app/src/main/java/ru/procoins/reborn/ui/components/AppChipRow.kt" to
                "defines AppChipRow - the single FilterChip row",
        ),
        msg = "FilterChip row assembled by hand -> use AppChipRow(options, selected, onSelected)",
    ),
    DupSignature(
        id = "search-field-clone",
        kind = "fun",
        require = listOf(
            Regex("""\bIcons\.(?:Filled|Outlined|Rounded|Sharp|TwoTone)\.Search\b"""),
            Regex("""\bBasicTextField\s*\("""),
        ),
        allow = mapOf(
            "app/src/main/java/ru/procoins/reborn/ui/components/AppSearchField.kt" to
                "defines AppSearchField - the single search pill (icon + BasicTextField)",
        ),
        msg = "search field assembled by hand -> use AppSearchField(value, onValueChange, placeholder)",
    ),
)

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
    for (sig in dupSignatures) {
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

tasks.register("checkDuplicationSignatures") {
    group = "verification"
    description = "Самотест сигнатур дублей: фикстуры dev/checks/fixtures/ui-duplication."

    val fixtureDir = layout.projectDirectory.dir("dev/checks/fixtures/ui-duplication").asFile

    doLast {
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
            val hits = dupScan(f.name, "fixtures/" + f.name, text)
            val actual = hits.mapNotNull { idRe.find(it)?.groupValues?.get(1) }.sorted()
            covered += actual
            if (expected.joinToString(",") != actual.joinToString(",")) {
                failures += f.name + ": expected [" + expected.joinToString(",") + "] got [" + actual.joinToString(",") + "]"
                hits.forEach { failures += "    " + it }
            }
        }
        for (sig in dupSignatures) {
            if (sig.id !in covered) failures += "signature '" + sig.id + "' has no positive fixture"
            for ((path, reason) in sig.allow) {
                if (reason.isBlank()) failures += "signature '" + sig.id + "' allowlists '" + path + "' without a reason"
                if (!projectDir.resolve(path).isFile) {
                    failures += "signature '" + sig.id + "' allowlists a missing file: " + path
                }
            }
        }
        if (failures.isNotEmpty()) {
            failures.forEach(::println)
            throw GradleException("check-duplication-signatures: FAIL (" + failures.size + " problem(s), " + fixtures.size + " fixture(s))")
        }
        println("check-duplication-signatures: OK (" + fixtures.size + " fixtures, " + dupSignatures.size + " signatures)")
    }
}

// ---------------------------------------------------------------------------
// Аудит копипаста (PMD CPD, по токенам) — тот же артефакт, что в portable
// duplication-kit (scan-cpd.ps1): pmd-dist 7.30.0, кэш в ~/.gradle. Кластеры —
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
    // Версия синхронизирована с dev/tools/duplication-kit (scan-cpd.ps1).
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
    val failOnHits = providers.gradleProperty("cpdFailOnHits").isPresent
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
        println("cpdAudit: " + clusters.size + " cluster(s) >= " + minTokens + " tokens; report " + reportFile.path)
        if (failOnHits) throw GradleException("cpdAudit: " + clusters.size + " cluster(s) with -PcpdFailOnHits")
    }
}
