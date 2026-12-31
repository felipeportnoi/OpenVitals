package tech.mmarca.openvitals.domain.report

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthExportTest {

    private val first = LocalDate.of(2026, 12, 29)
    private val second = first.plusDays(1)
    private val today = first.plusDays(2)

    private fun export(
        metrics: List<HealthExportMetric>,
        logs: List<HealthExportLog> = emptyList(),
        runningDay: LocalDate? = today,
    ) = HealthExport(
        title = "App",
        notes = listOf("3 days"),
        days = listOf(first, second, today),
        runningDay = runningDay,
        sections = listOf(HealthExportSection("Group", metrics)),
        logs = logs,
        words = HealthExportWords("Summary", "Metric", "Mean", "Min", "Max", "Days", "no data", "Nothing for:") { it.toString() },
    )

    private fun metric(label: String, vararg values: Pair<LocalDate, Double>, addsUp: Boolean = false) =
        HealthExportMetric(label, values.toMap(), addsUp) { it.toInt().toString() }

    @Test fun `a day without a value says so and stays out of the average`() {
        val text = renderHealthExport(export(listOf(metric("HRV", first to 40.0, today to 60.0))), HealthExportFormat.MARKDOWN)

        assertTrue(text, "| HRV | 50 | 40 | 60 | 2/3 |" in text)
        assertTrue(text, "## $second\n\n### Group\n\n- HRV: no data" in text)
    }

    @Test fun `the running day is listed but not averaged for what adds up through it`() {
        val steps = metric("Steps", first to 4000.0, second to 6000.0, today to 100.0, addsUp = true)
        val text = renderHealthExport(export(listOf(steps)), HealthExportFormat.MARKDOWN)

        assertTrue(text, "| Steps | 5000 | 4000 | 6000 | 3/3 |" in text)
        assertTrue(text, "- Steps: 100" in text)
        assertTrue("| Steps | 3366 | 100 | 6000 | 3/3 |" in renderHealthExport(export(listOf(steps), runningDay = null), HealthExportFormat.MARKDOWN))
    }

    @Test fun `a statistic never recorded is named once and not repeated on every day`() {
        val text = renderHealthExport(export(listOf(metric("HRV", first to 40.0), metric("SpO2"))), HealthExportFormat.MARKDOWN)

        assertTrue(text, "Nothing for: SpO2." in text)
        assertEquals(1, Regex("SpO2").findAll(text).count())
    }

    @Test fun `the newest day comes first`() {
        val text = renderHealthExport(export(listOf(metric("HRV", first to 40.0))), HealthExportFormat.MARKDOWN)

        assertTrue(text.indexOf("## $today") < text.indexOf("## $first"))
    }

    @Test fun `a name the user typed cannot break the markdown`() {
        val log = HealthExportLog("Meals", mapOf(first to listOf("Rice | *beans*\n# salad")))
        val text = renderHealthExport(export(listOf(metric("HRV", first to 40.0)), listOf(log)), HealthExportFormat.MARKDOWN)

        assertTrue(text, "- Rice \\| \\*beans\\* \\# salad\n" in text)
    }

    @Test fun `plain text has no markdown signs and lines its columns up`() {
        val text = renderHealthExport(export(listOf(metric("HRV", first to 40.0), metric("Heart rate", first to 55.0))), HealthExportFormat.PLAIN_TEXT)

        assertFalse(text, Regex("[#|*]").containsMatchIn(text))
        assertTrue(text, "  HRV         40    40   40   1/3" in text)
        assertTrue(text, "  Heart rate  55    55   55   1/3" in text)
    }

    @Test fun `a period with nothing in it still says so`() {
        val text = renderHealthExport(export(listOf(metric("HRV"))), HealthExportFormat.PLAIN_TEXT)

        assertTrue(text, "Nothing for: HRV." in text)
    }
}
