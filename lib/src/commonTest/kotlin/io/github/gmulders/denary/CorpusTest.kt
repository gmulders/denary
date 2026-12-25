package io.github.gmulders.denary

import io.github.gmulders.denary.testrunner.model.TestCase
import io.github.gmulders.denary.override.DECTEST_OVERRIDES
import io.github.gmulders.denary.override.INTEL_OVERRIDE_IDS
import io.github.gmulders.denary.override.TestOverride
import io.github.gmulders.denary.override.intelOverrideFor
import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.TestResult
import io.github.gmulders.denary.testrunner.parse.readAnswer
import io.github.gmulders.denary.testrunner.parse.D128TestParser
import io.github.gmulders.denary.testrunner.parse.DecTestCorpusParser
import io.github.gmulders.denary.testrunner.parse.FpTestParser
import io.github.gmulders.denary.testrunner.parse.IntelParser
import io.github.gmulders.denary.testrunner.report.TestCaseResult
import io.github.gmulders.denary.testrunner.report.CorpusReport
import io.github.gmulders.denary.testrunner.run.CorpusRunner
import io.github.gmulders.denary.testrunner.readCorpusResource
import io.github.gmulders.denary.testrunner.listCorpusResources
import io.github.gmulders.denary.testrunner.writeReportFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private fun TestCase.overriddenBy(override: TestOverride?): TestCase =
    if (override == null) this
    else copy(
        expectedResult = override.result?.let { TestResult(readAnswer(operation, it), it) } ?: expectedResult,
        expectedSignals = override.signals ?: expectedSignals,
    )

private fun runCorpus(name: String, cases: List<TestCase>, filePrefix: String, minPassed: Int) {
    val report = CorpusRunner.run(cases)
    val summary = report.summary()

    println(summary)

    writeFailureReport("build/$filePrefix-failures.txt", report)
    writeReportFile("build/$filePrefix-failures-skips.txt", skipBreakdown(report))
    writeReportFile("build/$filePrefix-failures-report.txt", summary)
    writeReportFile("build/$filePrefix-coverage.txt", coverage(report))

    val failBreakdown = report.failures
        .groupBy { it.operation }
        .entries
        .sortedByDescending { it.value.size }
        .joinToString("\n") { (op, cases) ->
            val sample = cases.first().failureMessage()
            "  $op: ${cases.size} failures (e.g. $sample)"
        }

    assertEquals(0, report.failed + report.errors,
        "$name corpus: ${report.failed} failures, ${report.errors} errors\n$failBreakdown")

    assertTrue(report.passed >= minPassed,
        "$name corpus: ${report.passed} cases passed, and at least $minPassed should")
}

private fun assertOverridesNameCasesThatRun(name: String, cases: List<TestCase>, ids: Set<String>) {
    val running = cases.filter { it.skipReason == null }.mapTo(HashSet()) { it.id }
    val stray = (ids - running).sorted()
    assertTrue(stray.isEmpty(), "$name overrides name cases that don't run: $stray")
}

private fun coverage(report: CorpusReport): String {
    val ran = report.results.filter { it !is TestCaseResult.Skip }.groupingBy { it.testCase.operation }.eachCount()
    val passed = report.results.filterIsInstance<TestCaseResult.Pass>().groupingBy { it.testCase.operation }.eachCount()
    return Operation.entries.joinToString("\n", postfix = "\n") { "${it.name}\t${ran[it] ?: 0}\t${passed[it] ?: 0}" }
}

private fun TestCaseResult.failureMessage(): String = when (this) {
    is TestCaseResult.Fail -> message
    is TestCaseResult.Error -> message
    else -> ""
}

private fun skipBreakdown(report: CorpusReport): String {
    val total = report.results.groupingBy { it.testCase.label to it.testCase.rawOperation }.eachCount()
    val skips = report.results.filterIsInstance<TestCaseResult.Skip>().map {
        Triple(it.testCase.label, it.testCase.rawOperation, it.reason)
    }
    return skips.groupingBy { it }.eachCount().entries
        .sortedWith(compareBy({ it.key.first }, { it.key.second }))
        .joinToString("\n") { (key, count) ->
            val (file, operation, reason) = key
            "$file\t$operation\t$count of ${total.getValue(file to operation)} skipped\t$reason"
        }
}

private fun writeFailureReport(fileName: String, report: CorpusReport) {
    val text = buildString {
        for (f in report.failures) {
            val prefix = if (f is TestCaseResult.Error) "ERROR" else "FAIL"
            val mc = if (f is TestCaseResult.Fail && f.marginClass.isNotEmpty()) " [${f.marginClass}]" else ""
            val operands = if (f is TestCaseResult.Fail) " ${f.operation}(${f.operands}) -> ${f.expectedResult}" else ""
            appendLine("$prefix ${f.id} [${f.operation}]$mc:$operands | ${f.failureMessage()}")
        }
    }
    writeReportFile(fileName, text)
}

class FpTestCorpusTest {

    @Test
    fun runAll() {
        // IBM published these files without a licence, so the repository does
        // not carry them, and a fresh checkout has none. Then there is nothing
        // to run, and tools/fetch_fpgen.sh fetches them.
        val fileNames = listCorpusResources("corpora/ibm-fpgen")?.filter { it.endsWith(".fptest") }.orEmpty()
        if (fileNames.isEmpty()) {
            println("FPgen corpus not present, so its cases did not run. Fetch it with: sh tools/fetch_fpgen.sh")
            return
        }

        val cases = fileNames.flatMap { name ->
            val content = assertNotNull(readCorpusResource("corpora/ibm-fpgen/$name"), "Missing: $name")
            FpTestParser.parse(content.lines(), name)
        }

        runCorpus("FPgen", cases, "fptest", minPassed = 19_000)
    }
}

class IntelCorpusTest {

    @Test
    fun runAll() {
        val content = assertNotNull(
            readCorpusResource("corpora/intel-dfp/readtest.in"),
            "Intel corpus not found"
        )

        val cases = IntelParser.parse(content.lines()).map { it.overriddenBy(intelOverrideFor(it)) }
        assertOverridesNameCasesThatRun("Intel", cases, INTEL_OVERRIDE_IDS)

        runCorpus("Intel", cases, "intel", minPassed = 46_000)
    }
}

class DecTestCorpusTest {

    @Test
    fun runAll() {
        val cases = DecTestCorpusParser.parse("testall") { name ->
            readCorpusResource("corpora/cowlishaw-dectest/$name.decTest")
        }.map { it.overriddenBy(DECTEST_OVERRIDES[it.id]) }
        assertOverridesNameCasesThatRun("Dectest", cases, DECTEST_OVERRIDES.keys)

        runCorpus("Dectest", cases, "dectest", minPassed = 12_000)
    }
}

class D128TestCorpusTest {

    @Test
    fun runAll() {
        val fileNames = assertNotNull(
            listCorpusResources("corpora/d128test")?.filter { it.endsWith(".d128test") },
            "D128test corpus not found"
        )

        val cases = fileNames.flatMap { name ->
            val content = assertNotNull(readCorpusResource("corpora/d128test/$name"), "Missing: $name")
            D128TestParser.parse(content.lines(), name)
        }

        runCorpus("D128Test", cases, "d128test", minPassed = 520_000)
    }
}
