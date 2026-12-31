package tech.mmarca.openvitals.domain.report

import java.time.LocalDate

/*
 * The user's statistics of some days as a text file: the words are given, this
 * lays them out. Nothing is measured or judged here.
 */

enum class HealthExportFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    PLAIN_TEXT("txt", "text/plain"),
}

/** One statistic, a value for each day that has one. */
class HealthExportMetric(
    val label: String,
    val values: Map<LocalDate, Double>,
    /** Grows through the day, so a day still running is left out of the average. */
    val addsUp: Boolean = false,
    val format: (Double) -> String,
)

class HealthExportSection(val title: String, val metrics: List<HealthExportMetric>)

/** A list of things with a time of their own, such as the workouts: a day's lines, already written. */
class HealthExportLog(val title: String, val lines: Map<LocalDate, List<String>>)

class HealthExport(
    val title: String,
    /** The period, when it was made, what it leaves out. */
    val notes: List<String>,
    /** The days, oldest first. */
    val days: List<LocalDate>,
    /** The day still running, or null when the period is over. */
    val runningDay: LocalDate?,
    val sections: List<HealthExportSection>,
    val logs: List<HealthExportLog>,
    val words: HealthExportWords,
)

class HealthExportWords(
    val summary: String,
    val metric: String,
    val average: String,
    val lowest: String,
    val highest: String,
    val days: String,
    val noData: String,
    /** Before the list of statistics with no value on any day. */
    val withoutData: String,
    val dayTitle: (LocalDate) -> String,
)

fun renderHealthExport(export: HealthExport, format: HealthExportFormat): String {
    val page = if (format == HealthExportFormat.MARKDOWN) MarkdownPage() else PlainPage()
    val words = export.words
    page.heading(1, export.title)
    page.items(export.notes)

    val sections = export.sections
        .map { section -> HealthExportSection(section.title, section.metrics.filter { it.recorded(export.days) }) }
        .filter { it.metrics.isNotEmpty() }
    page.heading(2, words.summary)
    for (section in sections) {
        page.heading(3, section.title)
        page.table(
            header = listOf(words.metric, words.average, words.lowest, words.highest, words.days),
            rows = section.metrics.map { it.summaryRow(export) },
        )
    }
    val missing = export.sections.flatMap { it.metrics }.filterNot { it.recorded(export.days) }.map { it.label }
    if (missing.isNotEmpty()) page.paragraph("${words.withoutData} ${missing.joinToString(", ")}.")

    for (day in export.days.asReversed()) {
        page.heading(2, words.dayTitle(day))
        for (section in sections) {
            page.heading(3, section.title)
            page.items(section.metrics.map { "${it.label}: ${it.values[day]?.let(it.format) ?: words.noData}" })
        }
        for (log in export.logs) {
            val lines = log.lines[day].orEmpty()
            if (lines.isEmpty()) continue
            page.heading(3, log.title)
            page.items(lines)
        }
    }
    return page.toString()
}

private fun HealthExportMetric.recorded(days: List<LocalDate>): Boolean = days.any { it in values }

private fun HealthExportMetric.summaryRow(export: HealthExport): List<String> {
    val recorded = export.days.mapNotNull { day -> values[day]?.let { day to it } }
    // With only the running day recorded there is nothing else to average.
    val whole = recorded.filterNot { (day, _) -> addsUp && day == export.runningDay }.ifEmpty { recorded }.map { it.second }
    return listOf(label, format(whole.average()), format(whole.min()), format(whole.max()), "${recorded.size}/${export.days.size}")
}

private interface ExportPage {
    fun heading(level: Int, text: String)
    fun paragraph(text: String)
    fun items(lines: List<String>)
    fun table(header: List<String>, rows: List<List<String>>)
}

/** What the user typed (a meal's or a workout's name) is one line of text, whatever it holds. */
private fun String.oneLine(): String = replace(Regex("\\s+"), " ").trim()

private class MarkdownPage : ExportPage {
    private val out = StringBuilder()

    override fun heading(level: Int, text: String) = block("#".repeat(level) + " " + text.escaped())

    override fun paragraph(text: String) = block(text.escaped())

    override fun items(lines: List<String>) = block(lines.joinToString("\n") { "- " + it.escaped() })

    override fun table(header: List<String>, rows: List<List<String>>) {
        fun line(cells: List<String>) = cells.joinToString(" | ", "| ", " |") { it.escaped() }
        block((listOf(line(header), header.joinToString(" | ", "| ", " |") { "---" }) + rows.map(::line)).joinToString("\n"))
    }

    private fun block(text: String) {
        if (out.isNotEmpty()) out.append('\n')
        out.append(text).append('\n')
    }

    /** The signs that would turn into formatting or break a table. */
    private fun String.escaped(): String = oneLine().replace(Regex("[\\\\`*_|<\\[\\]#]")) { "\\" + it.value }

    override fun toString(): String = out.toString()
}

private class PlainPage : ExportPage {
    private val out = StringBuilder()

    override fun heading(level: Int, text: String) {
        val line = text.oneLine()
        block(if (level == 3) line else line.uppercase() + "\n" + (if (level == 1) "=" else "-").repeat(line.length))
    }

    override fun paragraph(text: String) = block(text.oneLine())

    override fun items(lines: List<String>) = block(lines.joinToString("\n") { "  " + it.oneLine() })

    override fun table(header: List<String>, rows: List<List<String>>) {
        val all = (listOf(header) + rows).map { row -> row.map { it.oneLine() } }
        val widths = header.indices.map { column -> all.maxOf { it[column].length } }
        block(
            all.joinToString("\n") { row ->
                "  " + row.withIndex().joinToString("  ") { (column, cell) -> cell.padEnd(widths[column]) }.trimEnd()
            },
        )
    }

    private fun block(text: String) {
        if (out.isNotEmpty()) out.append('\n')
        out.append(text).append('\n')
    }

    override fun toString(): String = out.toString()
}
