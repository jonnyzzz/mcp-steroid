/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.execution

import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.components.service
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.LightProjectDescriptor
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.common.timeoutRunBlocking
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jonnyzzz.mcpSteroid.mcp.ContentItem
import com.jonnyzzz.mcpSteroid.prompts.generated.ide.IdeIndex
import com.jonnyzzz.mcpSteroid.server.NoOpProgressReporter
import com.jonnyzzz.mcpSteroid.testExecParams
import java.nio.file.Paths
import kotlin.time.Duration.Companion.seconds

/**
 * Executes the published duplicate recipes through the real IDE script runner.
 * The warm-index recipe must read typed descriptors and report real source ranges.
 */
class FindDuplicatesRecipeTest : BasePlatformTestCase() {

    private val recipes = IdeIndex().findDuplicatesMd

    // The recipe scans the entire project. A reused light project can retain other tests' source roots.
    override fun getProjectDescriptor() = LightProjectDescriptor()

    override fun runInDispatchThread(): Boolean = false

    private val calculation = """
        var total = 0.0
        var count = 0
        for ((quantity, price) in items) {
            val line = quantity * price
            total += line
            count += quantity
            println("[invoice] quantity=${'$'}quantity price=${'$'}price line=${'$'}line total=${'$'}total count=${'$'}count")
        }
        println("[invoice] done — total=${'$'}total count=${'$'}count")
    """.trimIndent()

    private val ordinaryBody = "$calculation\nreturn total"

    // IDEA 263 indexes property initializers even when its Kotlin duplicate scope misses function bodies.
    private val indexedBody = withIndexedInitializer("$calculation\ntotal")

    private fun withIndexedInitializer(calculation: String): String =
        "val result = run {\n${calculation.prependIndent("    ")}\n}\nreturn result"

    private fun createFixture(
        firstBody: String,
        secondBody: String,
        controlBody: String? = null,
    ): Pair<IntRange, IntRange> {
        val firstMethod = renderMethod("calculateInvoiceTotal", firstBody)
        val secondMethod = renderMethod("calculateOrderTotal", secondBody)
        val controlMethod = controlBody?.let { renderMethod("calculateDistinctTotal", it) }
        val methods = listOfNotNull(firstMethod, secondMethod, controlMethod).joinToString("\n\n").prependIndent("    ")
        val header = "package test.duplicates\n\nclass DemoDuplicates {\n"
        val fixtureSource = header + methods + "\n}\n"

        val basePath = project.basePath ?: error("Project base path is not available")
        val srcVf = WriteAction.computeAndWait<VirtualFile, RuntimeException> {
            VfsUtil.createDirectories(Paths.get(basePath, "src").toString())
        }
        PsiTestUtil.addSourceRoot(module, srcVf)

        WriteAction.runAndWait<RuntimeException> {
            val filePath = Paths.get(basePath, "src/test/duplicates/DemoDuplicates.kt")
            val parent = VfsUtil.createDirectories(filePath.parent.toString())
            val name = filePath.fileName.toString()
            val child = parent.findChild(name) ?: parent.createChildData(this, name)
            VfsUtil.saveText(child, fixtureSource)
        }
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        // TextFragment.lines reports one-based line numbers.
        val firstStart = header.count { it == '\n' } + 1
        val firstEnd = firstStart + firstMethod.lineSequence().count()
        val secondStart = firstEnd + 1
        val secondEnd = secondStart + secondMethod.lineSequence().count()
        return (firstStart until firstEnd) to (secondStart until secondEnd)
    }

    private fun renderMethod(name: String, body: String): String =
        "fun $name(items: List<Pair<Int, Double>>): Double {\n${body.prependIndent("    ")}\n}"

    fun testTypedDuplicateProblemDescriptorAccessFindsCluster(): Unit = timeoutRunBlocking(120.seconds) {
        val body = if (ApplicationInfo.getInstance().build.baselineVersion < 263) ordinaryBody else indexedBody
        val (invoiceLines, orderLines) = createFixture(body, body)
        val text = executeRecipe(recipes.ktBlock002.readPrompt(), "duplicate-warm-index")
        assertTrue(text, "Scanning 1 file(s) for clones" in text.lineSequence())
        assertTrue(text, "CLUSTERS_FOUND: 1" in text.lineSequence())
        assertTrue(text, "Cluster #1 (2 occurrences)" in text.lineSequence())

        val fragments = Regex("""(?m)^  (main|dup) +[^\r\n]*/DemoDuplicates\.kt:(\d+)-(\d+)$""")
            .findAll(text).map { it.groupValues }.toList()
        assertEquals(text, 2, fragments.size)
        assertEquals(text, setOf("main", "dup"), fragments.map { it[1] }.toSet())
        val methodMatches = fragments.map { fragment ->
            val start = fragment[2].toInt()
            val end = fragment[3].toInt()
            assertTrue(text, start <= end)
            listOf(invoiceLines, orderLines).singleOrNull { start in it && end in it }
        }
        assertEquals(text, setOf(invoiceLines, orderLines), methodMatches.toSet())
    }

    fun testDistinctMethodDoesNotJoinDuplicateCluster(): Unit = timeoutRunBlocking(120.seconds) {
        val distinctCalculation = """
            val quantities = items.map { it.first }.sortedDescending()
            val prices = items.map { it.second }.filter { it.isFinite() }
            val adjusted = prices.mapIndexed { index, price -> (index + 2.0) * price }
            when {
                quantities.isEmpty() -> adjusted.sum()
                quantities.last() > 5 -> adjusted.average()
                else -> adjusted.maxOrNull() ?: 0.0
            }
        """.trimIndent()
        createFixture(indexedBody, withIndexedInitializer(distinctCalculation))
        val text = executeRecipe(recipes.ktBlock002.readPrompt(), "duplicate-warm-index-control")
        assertTrue(text, "Scanning 1 file(s) for clones" in text.lineSequence())
        assertTrue(text, "CLUSTERS_FOUND: 0" in text.lineSequence())
    }

    fun testPrimaryDuplicateRecipeFindsIdenticalPlainKotlinBodies(): Unit = timeoutRunBlocking(120.seconds) {
        // Keep the original block-body fixture alongside the warm-index fixture.
        val differentBody = "$calculation\nreturn total + count.toDouble()"
        createFixture(ordinaryBody, ordinaryBody, differentBody)
        val text = executeRecipe(recipes.ktBlock000.readPrompt(), "duplicate-primary-psi")
        assertTrue(text, "CLUSTERS_FOUND: 1 (PSI body comparison)" in text.lineSequence())
        assertTrue(text, "Cluster 1 (2 fragments):" in text.lineSequence())
        val names = Regex("""(?m)^  [^\r\n]*/DemoDuplicates\.kt:\d+-\d+  (\w+)$""")
            .findAll(text).map { it.groupValues[1] }.toList()
        assertEquals(text, listOf("calculateInvoiceTotal", "calculateOrderTotal").sorted(), names.sorted())
    }

    private suspend fun executeRecipe(code: String, taskId: String): String {
        val result = project.service<ExecutionManager>().executeWithProgress(
            testExecParams(code, taskId = taskId, reason = "verify published duplicate recipe"),
            NoOpProgressReporter,
        )
        val text = result.content.filterIsInstance<ContentItem.Text>().joinToString("\n") { it.text }
        assertFalse("Recipe must run without error. Output:\n$text", result.isError)
        return text
    }
}
