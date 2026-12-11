package com.jonnyzzz.mcpSteroid.integration.tests

import com.jonnyzzz.mcpSteroid.integration.infra.IdeChannel
import com.jonnyzzz.mcpSteroid.integration.infra.IdeDistribution
import com.jonnyzzz.mcpSteroid.integration.infra.IdeProduct
import com.jonnyzzz.mcpSteroid.integration.infra.IntelliJContainer
import com.jonnyzzz.mcpSteroid.integration.infra.IntelliJContainerOpts
import com.jonnyzzz.mcpSteroid.integration.infra.create
import com.jonnyzzz.mcpSteroid.testHelper.process.assertExitCode
import com.jonnyzzz.mcpSteroid.testHelper.process.assertOutputContains
import com.jonnyzzz.mcpSteroid.testHelper.runWithCloseableStack
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.util.concurrent.TimeUnit

/**
 * Runtime compatibility: validates the production plugin (built against
 * `McpSteroidIdeTargets.buildTarget` = 261 since commit 5) works
 * correctly when loaded into newer IDE versions and into IDEs that
 * don't bundle the same plugin set as IntelliJ Idea Ultimate.
 *
 * Strategy: install the production plugin .zip into the latest stable
 * and EAP IDEs and exercise core MCP tools. The list_windows call
 * catches the family of bugs around the `c.i.o.u.Pair` vs `kotlin.Pair`
 * direction (mcp-steroid#18) — a regression in either direction surfaces
 * here as ClassCastException at runtime.
 *
 * The pinned `idea 2026_N` cases cover every released major the plugin
 * supports (`sinceBuild = 261`), independently of where the rolling
 * stable/EAP channels currently point. Each one also asserts that the
 * resolved IDE really is the requested release, so a resolver slide
 * cannot silently drop an old major from the matrix. Add a case here for
 * every new IntelliJ release.
 *
 * The PyCharm cases (since followup #1) are the prod-minimal-deps gate:
 * vanilla PyCharm does NOT ship `com.intellij.java` or
 * `org.jetbrains.kotlin`. If the plugin accidentally pulls a type from
 * either plugin into a runtime-required path, the PyCharm container
 * fails to start the plugin and the test catches it.
 *
 * Run:
 *   ./gradlew :test-integration:test --tests '*PluginRuntimeCompatibilityTest*'
 */
class PluginRuntimeCompatibilityTest {

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `runtime compat idea stable`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.STABLE),
            dockerFileBase = "ide-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `runtime compat idea eap`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.EAP),
            dockerFileBase = "ide-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `runtime compat idea 2026_1`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.STABLE, version = "2026.1"),
            dockerFileBase = "ide-agent",
            expectedVersionPrefix = "2026.1",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `runtime compat idea 2026_2`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.STABLE, version = "2026.2"),
            dockerFileBase = "ide-agent",
            expectedVersionPrefix = "2026.2",
        )

    /**
     * 2026.3 (263) no longer exposes the platform's Jackson to a non-bundled
     * plugin's classloader — every execute_code failed with
     * `NoClassDefFoundError: com/fasterxml/jackson/databind/ObjectMapper`
     * (JetBrains/mcp-steroid#489).
     */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `runtime compat idea 2026_3`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.STABLE, version = "2026.3"),
            dockerFileBase = "ide-agent",
            expectedVersionPrefix = "2026.3",
        )

    /**
     * Vanilla PyCharm — prod-minimal-deps gate. The production plugin must
     * load even though PyCharm doesn't ship `com.intellij.java` or
     * `org.jetbrains.kotlin`. A regression that drags one of those plugins
     * into a runtime-required path fails the plugin load here.
     */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `runtime compat pycharm stable`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.PyCharm, IdeChannel.STABLE),
            dockerFileBase = "pycharm-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `runtime compat pycharm eap`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.PyCharm, IdeChannel.EAP),
            dockerFileBase = "pycharm-agent",
        )

    private fun verifyRuntimeCompat(
        distribution: IdeDistribution,
        dockerFileBase: String,
        expectedVersionPrefix: String? = null,
    ) = runWithCloseableStack { lifetime ->
        val session = IntelliJContainer.create(lifetime,IntelliJContainerOpts(
            dockerFileBase,
            consoleTitle = "runtime-compat",
            distribution = distribution,
        ))

        // 1. list_projects — plugin loaded, MCP server started
        val projects = session.mcpSteroid.mcpListProjects()
        Assertions.assertTrue(projects.isNotEmpty(), "Should have at least one project")

        // 2. list_windows — triggers mcp-steroid#18 on 262+
        val windows = session.mcpSteroid.mcpListWindows()
        Assertions.assertTrue(windows.isNotEmpty(), "Should have at least one window")
        val projectWindow = windows.find { it.projectName != null }
        Assertions.assertNotNull(projectWindow, "Should have a window with project")
        Assertions.assertFalse(projectWindow!!.modalDialogShowing, "Should not have modal dialog")

        // 3. execute_code — compilation + execution works
        session.mcpSteroid.mcpExecuteCode(
            code = """
                val version = com.intellij.openapi.application.ApplicationInfo.getInstance().fullVersion
                println("RUNTIME_COMPAT_OK: ${'$'}version")
            """.trimIndent(),
            taskId = "runtime-compat",
            reason = "Runtime compatibility check",
        ).assertExitCode(0, "execute_code should succeed")
            .assertOutputContains("RUNTIME_COMPAT_OK", message = "should print IDE version")
            .also { result ->
                if (expectedVersionPrefix != null) {
                    result.assertOutputContains(
                        "RUNTIME_COMPAT_OK: $expectedVersionPrefix",
                        message = "the resolved IDE must be the requested $expectedVersionPrefix release",
                    )
                }
            }

        // 4. printJson — exact output on every IDE. The expected text was recorded with the plugin
        //    serializing through the platform's Jackson on 2026.1 and 2026.2 (before #489); the
        //    bundled Jackson must keep it byte-identical there and produce the same on 2026.3.
        //    Covers escaping, numbers, nulls, Kotlin data-class getters (`isX` naming), enums,
        //    arrays, empty beans (FAIL_ON_EMPTY_BEANS is off) and Jackson annotations declared in
        //    the script — those only work while the script and the serializer see one Jackson.
        val json = session.mcpSteroid.mcpExecuteCode(
            code = PRINT_JSON_PROBE,
            taskId = "runtime-compat-json",
            reason = "Runtime compatibility check - printJson",
        ).assertExitCode(0, "printJson should succeed")
        val actualJson = json.stdout.replace("\r\n", "\n")
            .substringAfter("JSON-PROBE-BEGIN\n", missingDelimiterValue = "<no JSON-PROBE-BEGIN marker>")
            .substringBefore("\nJSON-PROBE-END")
        Assertions.assertEquals(PRINT_JSON_GOLDEN, actualJson, "printJson output must not change across IDE versions")

        // 5. Library classpath — the plugin bundles Jackson and must never use a platform copy
        //    (#489): the plugin defines Jackson from its own jars, scripts link to those very
        //    classes, and the script compile classpath lists the bundled jars before any other.
        //    slf4j is platform-provided: the plugin must resolve it from the IDE's own loader.
        session.mcpSteroid.mcpExecuteCode(
            code = JACKSON_CLASSPATH_PROBE,
            taskId = "runtime-compat-jackson-classpath",
            reason = "Runtime compatibility check - bundled Jackson classpath",
        ).assertExitCode(0, "the bundled Jackson classpath probe should succeed")
            .assertOutputContains(
                "ObjectMapper -> jackson-databind-2.22.2.jar",
                "JsonFactory -> jackson-core-2.22.2.jar",
                "JsonProperty -> jackson-annotations-2.22.jar",
                "LoggerFactory -> platform",
                "JACKSON_CLASSPATH_OK",
                message = "scripts and the plugin must both use the bundled Jackson, first on the compile " +
                    "classpath, and the platform-provided slf4j",
            )

        // 6. VCS content module — VcsConfirmationSilencer lives in the plugin's `mcp-steroid.vcs`
        //    content module, which depends on the `com.intellij.modules.vcs` alias (core platform in
        //    2026.1/2026.2, the bundled com.intellij.platform.vcs plugin in 2026.3). It must load on
        //    every IDE.
        session.mcpSteroid.mcpExecuteCode(
            code = VCS_MODULE_PROBE,
            taskId = "runtime-compat-vcs-module",
            reason = "Runtime compatibility check - VCS content module",
        ).assertExitCode(0, "the VCS content module probe should succeed")
            .assertOutputContains("VCS_MODULE_OK", message = "the mcp-steroid.vcs content module must load")
    }

    private companion object {
        val PRINT_JSON_PROBE = """
            import com.fasterxml.jackson.annotation.JsonIgnore
            import com.fasterxml.jackson.annotation.JsonProperty

            data class Probe(
                val name: String,
                val count: Int,
                val big: Long,
                val ratio: Double,
                val active: Boolean,
                val isFlag: Boolean,
                val tags: List<String>,
                val missing: String?,
                val unit: java.util.concurrent.TimeUnit,
            )
            data class Annotated(
                @get:JsonProperty("renamed") val original: String,
                @get:JsonIgnore val hidden: String,
                val visible: Int,
            )
            class Empty

            println("JSON-PROBE-BEGIN")
            printJson(mapOf(
                "text" to "quote \" backslash \\ unicode \u00e9 tab\t end",
                "int" to 1,
                "double" to 0.5,
                "null" to null,
                "list" to listOf(1, "two", null),
                "nested" to mapOf("a" to listOf(mapOf("b" to 2))),
            ))
            printJson(Probe("probe", 42, 1234567890123L, 0.25, true, false, listOf("x", "y"), null, java.util.concurrent.TimeUnit.SECONDS))
            printJson(Annotated("value", "secret", 3))
            printJson(Empty())
            printJson(arrayOf(1, 2, 3))
            printJson(listOf(DeprecationLevel.WARNING, DeprecationLevel.ERROR))
            println("JSON-PROBE-END")
        """.trimIndent()

        val JACKSON_CLASSPATH_PROBE = """
            import com.fasterxml.jackson.annotation.JsonProperty
            import com.fasterxml.jackson.core.JsonFactory
            import com.fasterxml.jackson.databind.ObjectMapper
            import com.intellij.util.lang.UrlClassLoader
            import com.jonnyzzz.mcpSteroid.koltinc.scriptClassLoaderFactory
            import java.nio.file.Files
            import java.util.zip.ZipFile

            val pluginLoader = com.jonnyzzz.mcpSteroid.execution.McpScriptContext::class.java.classLoader
            val pluginJars = (pluginLoader as UrlClassLoader).files.toSet()
            val compileClasspath = scriptClassLoaderFactory.ideClasspath()
            val problems = mutableListOf<String>()
            for (scriptSide in listOf(ObjectMapper::class.java, JsonFactory::class.java, JsonProperty::class.java)) {
                val pluginSide = Class.forName(scriptSide.name, false, pluginLoader)
                if (pluginSide.classLoader !== pluginLoader) {
                    problems += "${'$'}{scriptSide.name}: the plugin uses the copy from ${'$'}{pluginSide.classLoader}, not its bundled jar"
                }
                if (scriptSide !== pluginSide) {
                    problems += "${'$'}{scriptSide.name}: the script links to ${'$'}{scriptSide.classLoader}, the plugin to ${'$'}{pluginSide.classLoader}"
                }
                val entry = scriptSide.name.replace('.', '/') + ".class"
                val first = compileClasspath.firstOrNull { jar ->
                    Files.isRegularFile(jar) && ZipFile(jar.toFile()).use { it.getEntry(entry) != null }
                }
                if (first == null || first !in pluginJars) {
                    problems += "${'$'}{scriptSide.name}: first on the script compile classpath is ${'$'}first, not a bundled plugin jar"
                } else {
                    println("${'$'}{scriptSide.simpleName} -> ${'$'}{first.fileName}")
                }
            }
            // slf4j is the opposite case: the platform provides it, the plugin must not bundle it.
            val platformLoader = com.intellij.openapi.diagnostic.Logger::class.java.classLoader
            val slf4j = Class.forName("org.slf4j.LoggerFactory", false, pluginLoader)
            if (slf4j.classLoader === pluginLoader || slf4j.classLoader !== platformLoader) {
                problems += "org.slf4j.LoggerFactory: the plugin uses the copy from ${'$'}{slf4j.classLoader}, expected the platform's ${'$'}platformLoader"
            } else {
                println("LoggerFactory -> platform")
            }
            check(problems.isEmpty()) { problems.joinToString("\n") }
            println("JACKSON_CLASSPATH_OK")
        """.trimIndent()

        val VCS_MODULE_PROBE = """
            import com.intellij.ide.plugins.PluginManagerCore
            import com.intellij.ide.plugins.contentModules
            import com.intellij.openapi.extensions.PluginId

            val plugin = PluginManagerCore.getPlugin(PluginId.getId("com.jonnyzzz.mcp-steroid"))
                ?: error("MCP Steroid plugin descriptor not found")
            val moduleLoader = plugin.contentModules.singleOrNull()?.pluginClassLoader
                ?: error("the mcp-steroid.vcs content module is not loaded: ${'$'}{plugin.contentModules}")
            check(moduleLoader !== plugin.pluginClassLoader) {
                "the mcp-steroid.vcs content module must have its own classloader"
            }
            val silencer = Class.forName("com.jonnyzzz.mcpSteroid.vcs.VcsConfirmationSilencer", false, moduleLoader)
            check(silencer.classLoader === moduleLoader) {
                "VcsConfirmationSilencer must be defined by the content module, not ${'$'}{silencer.classLoader}"
            }
            val vcsManager = Class.forName("com.intellij.openapi.vcs.ProjectLevelVcsManager", false, moduleLoader)
            println("ProjectLevelVcsManager -> ${'$'}{vcsManager.classLoader}")
            println("VCS_MODULE_OK")
        """.trimIndent()

        val PRINT_JSON_GOLDEN = """
            {
              "text" : "quote \" backslash \\ unicode é tab\t end",
              "int" : 1,
              "double" : 0.5,
              "null" : null,
              "list" : [ 1, "two", null ],
              "nested" : {
                "a" : [ {
                  "b" : 2
                } ]
              }
            }
            {
              "name" : "probe",
              "count" : 42,
              "big" : 1234567890123,
              "ratio" : 0.25,
              "active" : true,
              "tags" : [ "x", "y" ],
              "missing" : null,
              "unit" : "SECONDS",
              "flag" : false
            }
            {
              "visible" : 3,
              "renamed" : "value"
            }
            { }
            [ 1, 2, 3 ]
            [ "WARNING", "ERROR" ]
        """.trimIndent()
    }
}
