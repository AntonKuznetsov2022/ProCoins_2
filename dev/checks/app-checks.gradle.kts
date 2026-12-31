import java.util.Locale

/**
 * Пороги line-покрытия по слоям (AGENTS.md §10, §14).
 *
 * Считаются по отчёту JaCoCo (report.xml): domain и data — уникальные строки пакетов; ui —
 * строки классов после исключения пакета `ui/theme` (константы темы) и сгенерированных
 * Compose-лямбд (методы с `lambda` в имени, классы `ComposableSingletons`). Ниже порога —
 * ошибка сборки; выше порога больше чем на 1 п.п. — тоже ошибка (храповик): порог обязан
 * подниматься тем же change-set'ом (§14). Главный источник порога — AGENTS.md §10; копия
 * здесь должна с ним совпадать, равенство сверяет checkRulesDoc.
 */
val coverageThresholds = linkedMapOf(
    // Факт Testing: domain 96.36 %, ui 88.02 %, data 94.61 %. Пороги, отставшие больше чем на 1 п.п., подняты.
    "domain" to 96.3,
    "ui" to 87.1,
    "data" to 94.6,
)

/**
 * Храповик покрытия. Чистые функции, чтобы границы и формат сообщения проверял самотест.
 * Порог факта сравнивается с порогом из [coverageThresholds] (его читает checkCoverage);
 * порог из AGENTS.md §10 показывается в сообщении вторым числом как главный источник.
 */
object CoverageRatchet {
    const val ALLOWANCE = 1.0
    private const val EPSILON = 1e-9

    fun formatPercent(value: Double): String = "%.2f".format(Locale.ROOT, value)

    fun formatThreshold(value: Double): String = value.toString()

    fun parseDocThresholds(text: String): Map<String, Double> =
        Regex("""(domain|ui|data)\s*≥\s*([\d]+(?:[.,]\d+)?)\s*%""")
            .findAll(text)
            .associate { it.groupValues[1] to it.groupValues[2].replace(',', '.').toDouble() }

    fun docThresholds(file: java.io.File): Map<String, Double> =
        if (file.isFile) parseDocThresholds(file.readText()) else emptyMap()

    fun failure(
        layer: String,
        percent: Double,
        threshold: Double,
        docThreshold: Double?,
    ): String? {
        if (percent <= threshold + ALLOWANCE + EPSILON) return null
        val doc = docThreshold?.let(::formatThreshold) ?: "не найден"
        return "покрытие слоя $layer = ${formatPercent(percent)} %, порог ${formatThreshold(threshold)} % — " +
            "поднимите порог в AGENTS.md §10 этим change-set'ом " +
            "(главный источник — AGENTS.md §10: $doc %; копия в checkCoverage: ${formatThreshold(threshold)} %)"
    }
}

tasks.register("checkCoverageSelfTest") {
    group = "verification"
    description = "Самотест храповика checkCoverage: граница 1 п.п., формат сообщения и разбор порогов AGENTS.md §10."

    doLast {
        fun check(condition: Boolean, message: String) {
            if (!condition) throw GradleException("checkCoverageSelfTest: $message")
        }

        check(CoverageRatchet.failure("domain", 93.4, 92.4, 92.4) == null, "ровно +1,0 п.п. — ещё не ошибка")
        check(CoverageRatchet.failure("domain", 90.0, 92.4, 92.4) == null, "ниже порога храповик не срабатывает")
        val over = CoverageRatchet.failure("domain", 93.41, 92.4, 92.4)
        check(over != null, "+1,01 п.п. → ошибка")
        check(
            over!!.startsWith(
                "покрытие слоя domain = 93.41 %, порог 92.4 % — поднимите порог в AGENTS.md §10 этим change-set'ом",
            ),
            "текст требуемого сообщения: $over",
        )
        check(over.contains("главный источник — AGENTS.md §10: 92.4 %"), "главный источник указан")
        check(over.contains("копия в checkCoverage: 92.4 %"), "копия в checkCoverage указана")

        val other = CoverageRatchet.failure("ui", 90.0, 86.0, 85.0)
        check(
            other != null && other.contains("порог 86.0 %") && other.contains("AGENTS.md §10: 85.0 %"),
            "если копии разошлись, видны оба числа: $other",
        )
        val noDoc = CoverageRatchet.failure("ui", 90.0, 86.0, null)
        check(noDoc != null && noDoc.contains("AGENTS.md §10: не найден"), "отсутствие порога §10 не прячется")

        val parsed = CoverageRatchet.parseDocThresholds("| domain ≥ 95,3 %, ui ≥ 86,0 %, data ≥ 93,6 % |")
        check(
            parsed["domain"] == 95.3 && parsed["ui"] == 86.0 && parsed["data"] == 93.6,
            "разбор строки §10: $parsed",
        )
        println("checkCoverageSelfTest: OK")
    }
}

tasks.register("checkCoverage") {
    group = "verification"
    description = "Line-покрытие по слоям domain → ui → data: не ниже порогов и не выше порога больше чем на 1 п.п. (AGENTS.md §14)."
    dependsOn("createDebugUnitTestCoverageReport", "checkCoverageSelfTest")

    val reportFile = layout.buildDirectory.file("reports/coverage/test/debug/report.xml")
    val thresholds = coverageThresholds.toMap()
    val agentsDoc = rootProject.file("dev/AGENTS.md")

    doLast {
        val file = reportFile.get().asFile
        if (!file.isFile) {
            throw GradleException(
                "Нет отчёта JaCoCo: ${file.absolutePath}. Запустите :app:createDebugUnitTestCoverageReport.",
            )
        }
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        // report.xml ссылается на report.dtd, которого рядом нет: внешний DTD не загружаем.
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        val document = factory.newDocumentBuilder().parse(file)

        fun lineCounter(element: org.w3c.dom.Element): Pair<Long, Long>? {
            val nodes = element.childNodes
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node !is org.w3c.dom.Element) continue
                if (node.tagName == "counter" && node.getAttribute("type") == "LINE") {
                    return node.getAttribute("missed").toLong() to node.getAttribute("covered").toLong()
                }
            }
            return null
        }

        val totals = linkedMapOf(
            "domain" to longArrayOf(0L, 0L),
            "ui" to longArrayOf(0L, 0L),
            "data" to longArrayOf(0L, 0L),
        )

        fun add(layer: String, missed: Long, covered: Long) {
            totals.getValue(layer)[0] += missed
            totals.getValue(layer)[1] += covered
        }

        val packages = document.getElementsByTagName("package")
        for (p in 0 until packages.length) {
            val pkg = packages.item(p) as org.w3c.dom.Element
            val name = pkg.getAttribute("name")
            val layer = when {
                name == "ru/procoins/reborn/domain" || name.startsWith("ru/procoins/reborn/domain/") -> "domain"
                name == "ru/procoins/reborn/data" || name.startsWith("ru/procoins/reborn/data/") -> "data"
                name == "ru/procoins/reborn/ui" || name.startsWith("ru/procoins/reborn/ui/") -> "ui"
                else -> null
            } ?: continue

            if (layer == "ui" && (name == "ru/procoins/reborn/ui/theme" || name.startsWith("ru/procoins/reborn/ui/theme/"))) {
                continue
            }
            if (layer != "ui") {
                lineCounter(pkg)?.let { (missed, covered) -> add(layer, missed, covered) }
                continue
            }

            val classes = pkg.getElementsByTagName("class")
            for (c in 0 until classes.length) {
                val cl = classes.item(c) as org.w3c.dom.Element
                val simple = cl.getAttribute("name").substringAfterLast('/')
                if (simple.startsWith("ComposableSingletons")) continue
                val methodNodes = cl.getElementsByTagName("method")
                val methods = (0 until methodNodes.length).map {
                    methodNodes.item(it) as org.w3c.dom.Element
                }
                if (methods.any { it.getAttribute("name").contains("lambda") }) {
                    methods.forEach { method ->
                        if (method.getAttribute("name").contains("lambda")) return@forEach
                        lineCounter(method)?.let { (missed, covered) -> add("ui", missed, covered) }
                    }
                } else {
                    lineCounter(cl)?.let { (missed, covered) -> add("ui", missed, covered) }
                }
            }
        }

        val docThresholds = CoverageRatchet.docThresholds(agentsDoc)
        val failures = mutableListOf<String>()
        val ratchetFailures = mutableListOf<String>()
        for (layer in listOf("domain", "ui", "data")) {
            val missed = totals.getValue(layer)[0]
            val covered = totals.getValue(layer)[1]
            val total = missed + covered
            val percent = if (total == 0L) 0.0 else covered * 100.0 / total
            val threshold = thresholds.getValue(layer)
            val ok = percent >= threshold
            val ratchet = CoverageRatchet.failure(layer, percent, threshold, docThresholds[layer])
            val percentText = CoverageRatchet.formatPercent(percent)
            val thresholdText = CoverageRatchet.formatThreshold(threshold)
            val status = when {
                !ok -> "FAIL"
                ratchet != null -> "ПОРА ПОДНЯТЬ ПОРОГ"
                else -> "OK"
            }
            println("checkCoverage: $layer — $percentText% ($covered/$total), порог $thresholdText% — $status")
            if (!ok) failures += "$layer: $percentText% < $thresholdText%"
            if (ratchet != null) ratchetFailures += ratchet
        }
        if (failures.isNotEmpty() || ratchetFailures.isNotEmpty()) {
            val messages = mutableListOf<String>()
            if (failures.isNotEmpty()) {
                messages += "Покрытие ниже порогов (AGENTS.md §14): ${failures.joinToString("; ")}"
            }
            messages += ratchetFailures
            throw GradleException(messages.joinToString("\n"))
        }
    }
}

if (providers.gradleProperty("deadCodeAudit").isPresent) {
    tasks.register("deadCodeAuditMarker") {
        group = "verification"
        description = "Release с R8 без оптимизаций; маркер для root deadCodeAudit."
        dependsOn("assembleRelease")
        val marker = layout.buildDirectory.file("outputs/mapping/release/dead-code-audit.marker")
        doLast {
            marker.get().asFile.writeText("R8 без оптимизаций: -PdeadCodeAudit\n")
        }
    }
}
