/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.integration.tests

import com.jonnyzzz.mcpSteroid.aiAgents.claudeMcpAddArgs
import com.jonnyzzz.mcpSteroid.aiAgents.claudeMcpListArgs
import com.jonnyzzz.mcpSteroid.aiAgents.codexMcpAddArgs
import com.jonnyzzz.mcpSteroid.aiAgents.geminiMcpAddArgs
import com.jonnyzzz.mcpSteroid.aiAgents.geminiMcpListArgs
import com.jonnyzzz.mcpSteroid.integration.infra.IntelliJContainer
import com.jonnyzzz.mcpSteroid.integration.infra.IntelliJContainerOpts
import com.jonnyzzz.mcpSteroid.integration.infra.IntelliJProject
import com.jonnyzzz.mcpSteroid.integration.infra.create
import com.jonnyzzz.mcpSteroid.integration.infra.waitForProjectReady
import com.jonnyzzz.mcpSteroid.testHelper.CloseableStackHost
import com.jonnyzzz.mcpSteroid.testHelper.docker.startProcessInContainer
import com.jonnyzzz.mcpSteroid.testHelper.process.ProcessResult
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.util.concurrent.TimeUnit

/**
 * CORS of the MCP Steroid HTTP server inside a real IDE (`installMcpCors`, `mcp-http`).
 *
 * Browser side (curl with the headers a browser sends): no `Origin` gets no CORS headers, a
 * loopback page gets CORS, and a foreign or DNS-rebinding page is refused with 403 before
 * `steroid_execute_code` runs, also when it sends no `Origin`. The
 * `mcp.steroid.server.allowedHosts` registry key admits another host name without a restart.
 *
 * Agent side: Claude Code, Codex and Gemini are registered with the same `mcp add` commands the
 * plugin prints for users, then connect over HTTP. They send no `Origin` and send the `Host` of
 * their configured URL (`localhost:6315`), which every test records from the IDE log. This needs no
 * API key: `claude mcp list` / `gemini mcp list` connect to check health, and `codex exec` starts
 * its MCP servers before its first model call.
 */
class McpServerCorsIntegrationTest {

    private class HttpReply(val status: Int, val headers: Map<String, String>) {
        fun header(name: String): String? = headers[name.lowercase()]
        val corsHeaders get() = headers.keys.filter { it.startsWith("access-control-") }
    }

    /** Runs curl inside the container and returns the status and headers of the (last) response. */
    private fun curl(vararg args: String): HttpReply {
        val result = session.scope.startProcessInContainer {
            this
                .args(listOf("curl", "-s", "-o", "/dev/null", "-D", "-", "--max-time", "60") + args)
                .timeoutSeconds(90)
                .description("curl ${args.joinToString(" ").take(120)}")
        }.awaitForProcessFinish()
        assertEquals(0, result.exitCode) { "curl failed: ${result.stderr}" }
        val lines = result.stdout.lines().map { it.trimEnd('\r') }
        val statusIndex = lines.indexOfLast { it.startsWith("HTTP/") }
        check(statusIndex >= 0) { "No HTTP status line in curl output:\n${result.stdout}" }
        val status = lines[statusIndex].split(' ')[1].toInt()
        val headers = lines.drop(statusIndex + 1)
            .takeWhile { it.isNotEmpty() }
            .associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
        return HttpReply(status, headers)
    }

    private val mcpUrl get() = session.mcpSteroid.guestMcpUrl

    private fun postJson(body: String, vararg headers: String): HttpReply = curl(
        "-X", "POST", mcpUrl,
        "-H", "Content-Type: application/json",
        "-H", "Accept: application/json",
        *headers.flatMap { listOf("-H", it) }.toTypedArray(),
        "--data-binary", body,
    )

    private val initializeBody = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", 1)
        put("method", "initialize")
        putJsonObject("params") {
            put("protocolVersion", "2025-11-25")
            putJsonObject("capabilities") {}
            putJsonObject("clientInfo") {
                put("name", "cors-probe")
                put("version", "1.0")
            }
        }
    }.toString()

    private fun executeCodeBody(marker: String, reason: String) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", 2)
        put("method", "tools/call")
        putJsonObject("params") {
            put("name", "steroid_execute_code")
            putJsonObject("arguments") {
                put("project_name", session.mcpSteroid.resolveProjectName())
                put("task_id", "cors-probe")
                put("reason", reason)
                put("code", "java.io.File(\"$marker\").writeText(\"ran\")")
            }
        }
    }.toString()

    private fun fileExists(path: String): Boolean = session.scope.startProcessInContainer {
        this.args("test", "-e", path).timeoutSeconds(10).quietly().description("test -e $path")
    }.awaitForProcessFinish().exitCode == 0

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `request without Origin gets no CORS headers`() {
        val reply = postJson(initializeBody)
        assertEquals(200, reply.status)
        assertTrue(reply.header("Mcp-Session-Id") != null) { "No session id: ${reply.headers}" }
        assertEquals(emptyList<String>(), reply.corsHeaders)
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `loopback page gets CORS`() {
        val origin = "http://localhost:6274"
        val preflight = curl(
            "-X", "OPTIONS", mcpUrl,
            "-H", "Origin: $origin",
            "-H", "Access-Control-Request-Method: POST",
            "-H", "Access-Control-Request-Headers: content-type, mcp-session-id, mcp-protocol-version",
        )
        assertEquals(204, preflight.status)
        assertEquals(origin, preflight.header("Access-Control-Allow-Origin"))
        val allowed = preflight.header("Access-Control-Allow-Headers").orEmpty().lowercase()
        for (h in listOf("content-type", "mcp-session-id", "mcp-protocol-version")) {
            assertTrue(h in allowed) { "$h not in Access-Control-Allow-Headers: $allowed" }
        }

        val reply = postJson(initializeBody, "Origin: $origin")
        assertEquals(200, reply.status)
        assertEquals(origin, reply.header("Access-Control-Allow-Origin"))
        assertTrue("mcp-session-id" in reply.header("Access-Control-Expose-Headers").orEmpty().lowercase()) {
            "Mcp-Session-Id not exposed: ${reply.headers}"
        }
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `foreign page cannot run code in the IDE`() {
        val marker = "/tmp/mcp-cors-foreign-origin-ran"
        val port = mcpUrl.substringAfter("://").substringBefore('/').substringAfter(':')

        val foreign = postJson(executeCodeBody(marker, FOREIGN_REASON), "Origin: https://evil.example")
        assertEquals(403, foreign.status)
        assertEquals(emptyList<String>(), foreign.corsHeaders)

        val preflight = curl(
            "-X", "OPTIONS", mcpUrl,
            "-H", "Origin: https://evil.example",
            "-H", "Access-Control-Request-Method: POST",
            "-H", "Access-Control-Request-Headers: content-type",
        )
        assertEquals(403, preflight.status)

        // DNS rebinding: evil.example now resolves to 127.0.0.1, so Host matches the Origin.
        val rebinding = postJson(
            executeCodeBody(marker, FOREIGN_REASON),
            "Origin: http://rebind.example:$port",
            "Host: rebind.example:$port",
        )
        assertEquals(403, rebinding.status)

        val nullOrigin = postJson(executeCodeBody(marker, FOREIGN_REASON), "Origin: null")
        assertEquals(403, nullOrigin.status)

        // The devrig bridge routes are behind the same check.
        val bridge = curl(
            mcpUrl.substringBeforeLast("/mcp") + "/api/jonnyzzz/mcp-steroid/v1/windows",
            "-H", "Origin: https://evil.example",
        )
        assertEquals(403, bridge.status)

        // Control: the same call from a loopback page runs, so the refusals above were CORS.
        // The response headers come before the script finishes: wait for its marker, then the
        // foreign calls, sent earlier, have had at least as long to write theirs.
        val controlMarker = "/tmp/mcp-cors-loopback-origin-ran"
        val control = postJson(executeCodeBody(controlMarker, "CORS probe: loopback control"), "Origin: http://127.0.0.1:6274")
        assertEquals(200, control.status)
        val deadline = System.currentTimeMillis() + 120_000
        while (!fileExists(controlMarker)) {
            check(System.currentTimeMillis() < deadline) { "steroid_execute_code did not run for a loopback origin" }
            Thread.sleep(1_000)
        }
        assertTrue(!fileExists(marker)) { "steroid_execute_code ran for a foreign origin" }
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `foreign Host is refused without Origin`() {
        // A DNS-rebinding page can send a plain GET with no Origin; its Host still names its domain.
        val base = mcpUrl.substringBeforeLast("/mcp")
        val port = mcpUrl.substringAfter("://").substringBefore('/').substringAfter(':')
        assertEquals(200, curl("$base/skill.md").status)
        assertEquals(403, curl("$base/skill.md", "-H", "Host: rebind.example:$port").status)
        assertEquals(403, curl("$base/api/jonnyzzz/mcp-steroid/v1/windows", "-H", "Host: rebind.example:$port").status)
        assertEquals(403, postJson(initializeBody, "Host: rebind.example:$port").status)
        for (host in listOf("localhost:$port", "127.0.0.1:$port", "[::1]:$port")) {
            assertEquals(200, curl("$base/skill.md", "-H", "Host: $host").status) { host }
        }
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `allowed hosts registry key admits another host name`() {
        val base = mcpUrl.substringBeforeLast("/mcp")
        val port = mcpUrl.substringAfter("://").substringBefore('/').substringAfter(':')
        val host = "Host: ws-7.allowed.example:$port"
        val origin = "Origin: http://ws-7.allowed.example:3000"
        assertEquals(403, curl("$base/skill.md", "-H", host).status)
        assertEquals(403, postJson(initializeBody, origin).status)

        setAllowedHosts("*.allowed.example")
        try {
            assertEquals(200, curl("$base/skill.md", "-H", host).status)
            val reply = postJson(initializeBody, host, origin)
            assertEquals(200, reply.status)
            assertEquals("http://ws-7.allowed.example:3000", reply.header("Access-Control-Allow-Origin"))
            assertEquals(403, curl("$base/skill.md", "-H", "Host: allowed.example.evil:$port").status)
        } finally {
            setAllowedHosts(null)
        }
        assertEquals(403, curl("$base/skill.md", "-H", host).status)
    }

    /** Sets the registry key in the running IDE, or resets it to its default for null. */
    private fun setAllowedHosts(value: String?) {
        val change = if (value == null) "resetToDefault()" else "setValue(\"$value\")"
        val result = session.mcpSteroid.mcpExecuteCode(
            code = """
                val key = com.intellij.openapi.util.registry.Registry.get("mcp.steroid.server.allowedHosts")
                key.$change
                println("ALLOWED_HOSTS=[" + key.asString() + "]")
            """.trimIndent(),
            reason = "CORS probe: set mcp.steroid.server.allowedHosts",
        )
        assertTrue("ALLOWED_HOSTS=[${value.orEmpty()}]" in result.stdout) { "Registry not set:\n${result.stdout}\n${result.stderr}" }
    }

    /** `Host` header values of the requests logged after [fromLine], as the IDE received them. */
    private fun hostsLogged(fromLine: Int): Set<String> = session.intellijDriver.readLogs()
        .drop(fromLine)
        .filter { "[MCP-HTTP] <- POST /mcp " in it }
        .map { it.substringAfter(" host=").trim() }
        .toSet()

    private fun logLines(): Int = session.intellijDriver.readLogs().size

    private fun assertAgentHost(agent: String, fromLine: Int) {
        val port = mcpUrl.substringAfter("://").substringBefore('/').substringAfter(':')
        val hosts = hostsLogged(fromLine)
        println("[CORS] $agent sent Host: $hosts")
        assertTrue("localhost:$port" in hosts) { "$agent did not send Host localhost:$port, logged: $hosts" }
    }

    private fun agent(binary: String, args: List<String>, extraEnv: Map<String, String> = emptyMap()): ProcessResult =
        session.scope.startProcessInContainer {
            this
                .args(listOf(binary) + args)
                .timeoutSeconds(180)
                .description("$binary ${args.joinToString(" ").take(100)}")
                .let { req -> extraEnv.entries.fold(req) { acc, (k, v) -> acc.addEnv(k, v) } }
        }.awaitForProcessFinish()

    private fun mcpRequestsLogged(): Int = session.intellijDriver.readLogs().count { "[MCP] POST request from" in it }

    private fun corsRefusalsLogged(): List<String> = session.intellijDriver.readLogs().filter { "[MCP-CORS] 403" in it }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `Claude Code connects`() {
        val refusalsBefore = corsRefusalsLogged().size
        val linesBefore = logLines()
        val add = agent("claude", claudeMcpAddArgs(mcpUrl, "mcp-steroid-cors"))
        assertEquals(0, add.exitCode) { "claude mcp add failed:\n${add.stdout}\n${add.stderr}" }

        val list = agent("claude", claudeMcpListArgs())
        val line = list.stdout.lines().singleOrNull { it.startsWith("mcp-steroid-cors") }
        assertTrue(line != null && "Connected" in line && "Failed" !in line) {
            "claude does not report mcp-steroid-cors as connected:\n${list.stdout}\n${list.stderr}"
        }
        assertEquals(refusalsBefore, corsRefusalsLogged().size) { "CORS refused Claude Code: ${corsRefusalsLogged()}" }
        assertAgentHost("Claude Code", linesBefore)
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `Gemini connects`() {
        val refusalsBefore = corsRefusalsLogged().size
        val linesBefore = logLines()
        val env = mapOf("GEMINI_CLI_TRUST_WORKSPACE" to "true")
        val add = agent("gemini", geminiMcpAddArgs(mcpUrl, "mcp-steroid-cors"), env)
        assertEquals(0, add.exitCode) { "gemini mcp add failed:\n${add.stdout}\n${add.stderr}" }

        val list = agent("gemini", geminiMcpListArgs(), env)
        val output = list.stdout + "\n" + list.stderr
        val line = output.lines().singleOrNull { "mcp-steroid-cors" in it && "http" in it }
        assertTrue(line != null && "Connected" in line && "Disconnected" !in line) {
            "gemini does not report mcp-steroid-cors as connected:\n$output"
        }
        assertEquals(refusalsBefore, corsRefusalsLogged().size) { "CORS refused Gemini: ${corsRefusalsLogged()}" }
        assertAgentHost("Gemini", linesBefore)
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    fun `Codex connects`() {
        val refusalsBefore = corsRefusalsLogged().size
        val add = agent("codex", codexMcpAddArgs(mcpUrl, "mcp-steroid-cors"))
        assertEquals(0, add.exitCode) { "codex mcp add failed:\n${add.stdout}\n${add.stderr}" }

        // No API key: Codex starts its MCP servers, then its first model call fails. The MCP
        // initialize/tools/list it sends on the way must reach the MCP handler.
        val requestsBefore = mcpRequestsLogged()
        val linesBefore = logLines()
        val exec = agent(
            "codex",
            listOf("exec", "--skip-git-repo-check", "--json", "Reply with OK."),
            mapOf("OPENAI_API_KEY" to "sk-no-key-cors-probe", "CODEX_API_KEY" to "sk-no-key-cors-probe"),
        )
        val output = exec.stdout + "\n" + exec.stderr
        val codexRequests = session.intellijDriver.readLogs()
            .filter { "[MCP] POST request from" in it }
            .drop(requestsBefore)
        assertTrue(codexRequests.isNotEmpty()) { "Codex never reached the MCP handler:\n$output" }
        assertNull(
            Regex("""mcp-steroid-cors.*(failed|error)""", RegexOption.IGNORE_CASE).find(output)?.value,
        ) { "Codex reports an MCP failure:\n$output" }
        assertEquals(refusalsBefore, corsRefusalsLogged().size) { "CORS refused Codex: ${corsRefusalsLogged()}" }
        assertAgentHost("Codex", linesBefore)
        println("[CORS] Codex MCP requests: ${codexRequests.joinToString("\n")}")
    }

    companion object {
        private const val FOREIGN_REASON = "CORS probe: must never run from a foreign origin"

        @JvmStatic
        val lifetime by lazy { CloseableStackHost(McpServerCorsIntegrationTest::class.java.simpleName) }

        val session by lazy {
            IntelliJContainer.create(
                lifetime,
                IntelliJContainerOpts(
                    consoleTitle = "MCP CORS",
                    project = IntelliJProject.EmptyProject,
                ),
            ).waitForProjectReady()
        }

        @JvmStatic
        @AfterAll
        fun tearDown() {
            lifetime.closeAllStacks()
        }
    }
}
