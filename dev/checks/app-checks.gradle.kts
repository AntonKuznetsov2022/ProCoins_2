import java.util.Locale

/**
 * Пороги line-покрытия по слоям (AGENTS.md §10, §14).
 *
 * Считаются по отчёту JaCoCo (report.xml): domain и data — уникальные строки пакетов; ui —
 * строки классов после исключения пакета `ui/theme` (константы темы) и сгенерированных
 * Compose-лямбд (методы с `lambda` в имени, классы `ComposableSingletons`). Пороги зафиксированы
 * по baseline этого дерева: снижение ниже порога — ошибка сборки.
 */
val coverageThresholds = linkedMapOf(
    "domain" to 92.4,
    // Compose-стенд поднял ui с 17,0 % до 69,1 %, JVM-тесты ViewModel и чистой UI-логики — до 81,8 % (§14).
    "ui" to 81.8,
    "data" to 93.6,
)

tasks.register("checkCoverage") {
    group = "verification"
    description = "Line-покрытие по слоям domain → ui → data не ниже порогов (AGENTS.md §14)."
    dependsOn("createDebugUnitTestCoverageReport")

    val reportFile = layout.buildDirectory.file("reports/coverage/test/debug/report.xml")
    val thresholds = coverageThresholds.toMap()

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

        val failures = mutableListOf<String>()
        for (layer in listOf("domain", "ui", "data")) {
            val missed = totals.getValue(layer)[0]
            val covered = totals.getValue(layer)[1]
            val total = missed + covered
            val percent = if (total == 0L) 0.0 else covered * 100.0 / total
            val threshold = thresholds.getValue(layer)
            val ok = percent >= threshold
            println(
                "checkCoverage: $layer — ${"%.2f".format(Locale.ROOT, percent)}% " +
                    "($covered/$total), порог $threshold% — ${if (ok) "OK" else "FAIL"}",
            )
            if (!ok) {
                failures += "$layer: ${"%.2f".format(Locale.ROOT, percent)}% < $threshold%"
            }
        }
        if (failures.isNotEmpty()) {
            throw GradleException("Покрытие ниже порогов (AGENTS.md §14): ${failures.joinToString("; ")}")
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
