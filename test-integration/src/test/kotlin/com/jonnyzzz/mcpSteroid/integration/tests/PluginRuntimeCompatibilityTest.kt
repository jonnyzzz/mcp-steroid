package com.jonnyzzz.mcpSteroid.integration.tests

import com.jonnyzzz.mcpSteroid.ideDownloader.McpSteroidIdeTargets
import com.jonnyzzz.mcpSteroid.integration.infra.IdeChannel
import com.jonnyzzz.mcpSteroid.integration.infra.IdeDistribution
import com.jonnyzzz.mcpSteroid.integration.infra.IdeProduct
import com.jonnyzzz.mcpSteroid.integration.infra.IntelliJContainer
import com.jonnyzzz.mcpSteroid.integration.infra.IntelliJContainerOpts
import com.jonnyzzz.mcpSteroid.integration.infra.create
import com.jonnyzzz.mcpSteroid.testHelper.process.assertExitCode
import com.jonnyzzz.mcpSteroid.testHelper.runWithCloseableStack
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout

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
    @DisplayName("Packaged plugin serializes JSON on IntelliJ IDEA 2026.1")
    fun `runtime compat idea 261`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.STABLE, version = "2026.1"),
            dockerFileBase = "ide-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    @DisplayName("Packaged plugin serializes JSON on IntelliJ IDEA 2026.2.5")
    fun `runtime compat idea 262`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.STABLE, version = "262.12573.28"),
            dockerFileBase = "ide-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    @DisplayName("Packaged plugin serializes JSON on IntelliJ IDEA 2026.3.1")
    fun `runtime compat idea 263`() =
        verifyRuntimeCompat(
            distribution =
                IdeDistribution.Latest(
                    IdeProduct.IntelliJIdea,
                    IdeChannel.STABLE,
                    version = McpSteroidIdeTargets.verifierTargets.single { it.major == "263" }.version,
                ),
            dockerFileBase = "ide-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    @DisplayName("Packaged plugin serializes JSON on stable IntelliJ IDEA")
    fun `runtime compat idea stable`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.STABLE),
            dockerFileBase = "ide-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    @DisplayName("Packaged plugin serializes JSON on IntelliJ IDEA EAP")
    fun `runtime compat idea eap`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.IntelliJIdea, IdeChannel.EAP),
            dockerFileBase = "ide-agent",
        )

    /**
     * Vanilla PyCharm — prod-minimal-deps gate. The production plugin must
     * load even though PyCharm doesn't ship `com.intellij.java` or
     * `org.jetbrains.kotlin`. A regression that drags one of those plugins
     * into a runtime-required path fails the plugin load here.
     */
    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    @DisplayName("Packaged plugin serializes JSON on stable PyCharm")
    fun `runtime compat pycharm stable`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.PyCharm, IdeChannel.STABLE),
            dockerFileBase = "pycharm-agent",
        )

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    @DisplayName("Packaged plugin serializes JSON on PyCharm EAP")
    fun `runtime compat pycharm eap`() =
        verifyRuntimeCompat(
            distribution = IdeDistribution.Latest(IdeProduct.PyCharm, IdeChannel.EAP),
            dockerFileBase = "pycharm-agent",
        )

    private fun verifyRuntimeCompat(
        distribution: IdeDistribution.Latest,
        dockerFileBase: String,
    ) = runWithCloseableStack { lifetime ->
        val session =
            IntelliJContainer.create(
                lifetime,
                IntelliJContainerOpts(
                    dockerFileBase,
                    consoleTitle = "runtime-compat",
                    distribution = distribution,
                ),
            )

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
        val result = session.mcpSteroid.mcpExecuteCode(
            code = """
                val host = com.intellij.openapi.application.ApplicationInfo.getInstance()
                // Ask the script context's loader, since the IDE may also bundle Jackson.
                val context = this::class.java
                val mapper = context.classLoader.loadClass("tools.jackson.databind.json.JsonMapper")
                check(mapper.classLoader === context.classLoader)
                fun jar(type: Class<*>) = java.nio.file.Path.of(com.intellij.util.PathUtil.getJarPathForClass(type))
                check(jar(mapper).parent == jar(context).parent && jar(mapper).parent.fileName.toString() == "lib")
                printJson(mapOf(
                    "ideVersion" to host.fullVersion,
                    "ideBuild" to host.build.asStringWithoutProductCode(),
                    "jackson" to jar(mapper).fileName.toString(),
                    "payload" to mapOf(
                        "message" to "Привет 😊",
                        "nested" to mapOf("items" to listOf(42, true, null)),
                    ),
                ))
            """.trimIndent(),
            taskId = "runtime-compat",
            reason = "Runtime compatibility check",
        ).assertExitCode(0, "execute_code should succeed")

        Assertions.assertTrue(result.stdout.startsWith("execution_id: "), "Missing execution ID")
        val expected = Json.parseToJsonElement("""{"message":"Привет 😊","nested":{"items":[42,true,null]}}""")
        val actual = Json.parseToJsonElement(result.stdout.substringAfter('\n').trim()).jsonObject
        val ideVersion = actual["ideVersion"] as? JsonPrimitive
        Assertions.assertTrue(ideVersion?.isString == true && ideVersion.content.isNotBlank(), "Missing IDE version")
        val build = (actual.getValue("ideBuild") as JsonPrimitive).content
        when (val requested = distribution.version) {
            null -> Assertions.assertTrue(build.isNotBlank(), "Missing IDE build")
            "2026.1" -> Assertions.assertTrue(build.startsWith("261."), "Expected IDEA 261, got $build")
            else -> Assertions.assertEquals(requested, build, "Unexpected IDE build")
        }
        Assertions.assertEquals(JsonPrimitive("jackson-databind-3.3.1.jar"), actual["jackson"])
        Assertions.assertEquals(expected, actual["payload"], "Packaged plugin should preserve JSON values and types")
    }
}
