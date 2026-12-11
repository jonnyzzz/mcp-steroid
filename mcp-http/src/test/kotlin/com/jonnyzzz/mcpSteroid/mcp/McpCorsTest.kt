/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.mcp

import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.cio.CIO
import io.ktor.server.engine.*
import io.ktor.server.routing.*
import io.ktor.server.sse.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/**
 * Host check and CORS of the MCP HTTP server ([installMcpCors]), wired as in production:
 * every request must name an allowed host in `Host`; CORS headers appear only when the request
 * carries an `Origin`, only pages on allowed hosts get them, and everything else is refused with
 * 403 before the MCP route runs. Allowed hosts are loopback plus [extraHosts], the stand-in for
 * the `mcp.steroid.server.allowedHosts` registry key.
 */
class McpCorsTest {
    private lateinit var server: EmbeddedServer<*, *>
    private lateinit var client: HttpClient
    private val toolCalls = AtomicInteger()
    private var port: Int = 0

    @Volatile
    private var extraHosts: String = ""

    @BeforeEach
    fun setUp() {
        val mcpServer = McpServerCore(
            serverInfo = ServerInfo(name = "cors-test", version = "1.0.0"),
            capabilities = ServerCapabilities(tools = ToolsCapability(listChanged = false)),
        )
        mcpServer.toolRegistry.registerTool(object : McpTool {
            override val name = "count"
            override val description = "Counts its calls"
            override val inputSchema = buildJsonObject { put("type", "object") }
            override suspend fun call(context: ToolCallContext): ToolCallResult {
                toolCalls.incrementAndGet()
                return ToolCallResult(content = listOf(ContentItem.Text(text = "counted")))
            }
        })

        server = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
            installMcpCors(extraAllowedHosts = { extraHosts })
            install(SSE)
            routing {
                with(McpHttpTransport) {
                    installMcp("/mcp", mcpServer)
                }
            }
        }.start(wait = false)
        port = runBlocking { server.engine.resolvedConnectors().single().port }
        client = HttpClient(io.ktor.client.engine.cio.CIO)
    }

    @AfterEach
    fun tearDown() {
        client.close()
        server.stop(100, 100)
    }

    private val url get() = "http://127.0.0.1:$port/mcp"

    private suspend fun postInitialize(origin: String?): HttpResponse = client.post(url) {
        if (origin != null) header(HttpHeaders.Origin, origin)
        contentType(ContentType.Application.Json)
        accept(ContentType.Application.Json)
        setBody(
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "initialize")
                putJsonObject("params") {
                    put("protocolVersion", MCP_PROTOCOL_VERSION)
                    putJsonObject("capabilities") {}
                    putJsonObject("clientInfo") {
                        put("name", "cors-test-client")
                        put("version", "1.0.0")
                    }
                }
            }.toString()
        )
    }

    private suspend fun postToolCall(origin: String): HttpResponse = client.post(url) {
        header(HttpHeaders.Origin, origin)
        contentType(ContentType.Application.Json)
        accept(ContentType.Application.Json)
        setBody(
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 2)
                put("method", "tools/call")
                putJsonObject("params") {
                    put("name", "count")
                    putJsonObject("arguments") {}
                }
            }.toString()
        )
    }

    private suspend fun preflight(origin: String, method: HttpMethod, headers: String): HttpResponse =
        client.options(url) {
            header(HttpHeaders.Origin, origin)
            header(HttpHeaders.AccessControlRequestMethod, method.value)
            header(HttpHeaders.AccessControlRequestHeaders, headers)
        }

    private fun HttpResponse.assertNoCorsHeaders() {
        val cors = headers.names().filter { it.startsWith("Access-Control-", ignoreCase = true) }
        assertTrue(cors.isEmpty(), "Expected no CORS headers, got $cors")
    }

    private fun HttpResponse.listHeader(name: String): Set<String> =
        headers.getAll(name).orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

    @Test
    fun `request without Origin gets no CORS headers`() = runBlocking {
        val response = postInitialize(origin = null)
        assertEquals(HttpStatusCode.OK, response.status)
        assertNotNull(response.headers[McpHttpTransport.SESSION_HEADER])
        assertEquals(MCP_PROTOCOL_VERSION, response.headers[McpHttpTransport.PROTOCOL_VERSION_HEADER])
        response.assertNoCorsHeaders()
    }

    @Test
    fun `OPTIONS without Origin is not a preflight and gets no CORS headers`() = runBlocking {
        val response = client.options(url)
        assertFalse(response.status.isSuccess(), "Plain OPTIONS answered ${response.status}")
        response.assertNoCorsHeaders()
    }

    @Test
    fun `loopback preflight allows the MCP methods and headers`() = runBlocking {
        val origin = "http://localhost:6274"
        val response = preflight(origin, HttpMethod.Post, "content-type, mcp-session-id, mcp-protocol-version, last-event-id")
        assertEquals(HttpStatusCode.NoContent, response.status)
        assertEquals(origin, response.headers[HttpHeaders.AccessControlAllowOrigin])
        assertTrue(response.listHeader(HttpHeaders.Vary).contains("origin"))
        assertEquals(
            setOf("content-type", "mcp-session-id", "mcp-protocol-version", "last-event-id"),
            response.listHeader(HttpHeaders.AccessControlAllowHeaders) intersect
                    setOf("content-type", "mcp-session-id", "mcp-protocol-version", "last-event-id"),
        )
        assertNull(response.headers[HttpHeaders.AccessControlAllowCredentials])

        val delete = preflight(origin, HttpMethod.Delete, "mcp-session-id")
        assertEquals(HttpStatusCode.NoContent, delete.status)
        assertTrue(delete.listHeader(HttpHeaders.AccessControlAllowMethods).contains("delete"))
    }

    @Test
    fun `loopback preflight refuses a header or method MCP does not use`() = runBlocking {
        val header = preflight("http://localhost:6274", HttpMethod.Post, "content-type, x-custom")
        assertEquals(HttpStatusCode.Forbidden, header.status)
        header.assertNoCorsHeaders()

        val method = preflight("http://localhost:6274", HttpMethod.Put, "content-type")
        assertEquals(HttpStatusCode.Forbidden, method.status)
        method.assertNoCorsHeaders()
    }

    @Test
    fun `loopback origins get CORS on the actual request`() = runBlocking {
        for (origin in listOf("http://localhost:6274", "http://127.0.0.1:5173", "https://[::1]:8443", "http://localhost")) {
            val response = postInitialize(origin)
            assertEquals(HttpStatusCode.OK, response.status, origin)
            assertEquals(origin, response.headers[HttpHeaders.AccessControlAllowOrigin], origin)
            assertEquals(
                setOf("mcp-session-id", "mcp-session-notice", "mcp-protocol-version"),
                response.listHeader(HttpHeaders.AccessControlExposeHeaders),
                origin,
            )
        }
    }

    @Test
    fun `foreign origins are refused before the tool runs`() = runBlocking {
        for (origin in listOf(
            "https://evil.example", "http://localhost.evil.example:6274", "null", "file://",
            "http://[2001:db8::1]:8080", "http://%6c%6f%63%61%6c%68%6f%73%74", "not an origin",
        )) {
            val call = postToolCall(origin)
            assertEquals(HttpStatusCode.Forbidden, call.status, origin)
            call.assertNoCorsHeaders()

            val pre = preflight(origin, HttpMethod.Post, "content-type")
            assertEquals(HttpStatusCode.Forbidden, pre.status, origin)
            pre.assertNoCorsHeaders()
        }
        assertEquals(0, toolCalls.get(), "A refused origin reached the tool")
        assertEquals(HttpStatusCode.OK, postToolCall("http://localhost:6274").status)
        assertEquals(1, toolCalls.get())
    }

    @Test
    fun `two Origin headers are refused`() = runBlocking {
        val response = client.post(url) {
            headers.appendAll(HttpHeaders.Origin, listOf("http://localhost:6274", "https://evil.example"))
            contentType(ContentType.Application.Json)
            setBody("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"count","arguments":{}}}""")
        }
        assertEquals(HttpStatusCode.Forbidden, response.status)
        assertEquals(0, toolCalls.get())
    }

    /**
     * Sends a tools/call over a raw socket, so `Host` and `Origin` are exactly what we write
     * (null leaves the header out), and returns the status line and the response headers.
     */
    private fun rawToolCall(host: String?, origin: String? = null, httpVersion: String = "HTTP/1.1"): Pair<String, List<String>> {
        val body = """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"count","arguments":{}}}"""
        return Socket("127.0.0.1", port).use { socket ->
            val request = buildString {
                append("POST /mcp $httpVersion\r\n")
                if (host != null) append("Host: $host\r\n")
                if (origin != null) append("Origin: $origin\r\n")
                append("Content-Type: application/json\r\n")
                append("Accept: application/json\r\n")
                append("Content-Length: ${body.toByteArray().size}\r\n")
                append("Connection: close\r\n\r\n")
                append(body)
            }
            socket.getOutputStream().apply { write(request.toByteArray()); flush() }
            val lines = socket.getInputStream().bufferedReader().lineSequence().takeWhile { it.isNotEmpty() }.toList()
            lines.first() to lines.drop(1)
        }
    }

    @Test
    fun `DNS rebinding page is not treated as same origin`() {
        // A page on http://rebind.example:<port> whose name now resolves to 127.0.0.1: the browser
        // sends a matching Host and Origin.
        val (status, _) = rawToolCall(host = "rebind.example:$port", origin = "http://rebind.example:$port")
        assertEquals("HTTP/1.1 403 Forbidden", status)
        assertEquals(0, toolCalls.get())
    }

    @Test
    fun `a foreign Host is refused even without Origin`() {
        // The same rebinding page, but a request the browser sends without Origin (a plain GET or
        // a no-cors request): the Host header still names the attacker's domain.
        for (host in listOf("rebind.example:$port", "rebind.example", "localhost.rebind.example:$port", "127.0.0.2:$port", "")) {
            assertEquals("HTTP/1.1 403 Forbidden", rawToolCall(host = host).first, host)
        }
        val noHost = rawToolCall(host = null, httpVersion = "HTTP/1.0").first
        assertTrue(noHost.endsWith(" 403 Forbidden"), "A request without Host got: $noHost")
        assertEquals(0, toolCalls.get(), "A refused Host reached the tool")
    }

    @Test
    fun `loopback Host headers are accepted with and without a port`() {
        val hosts = listOf("localhost:$port", "LOCALHOST:$port", "127.0.0.1:$port", "[::1]:$port", "localhost")
        for (host in hosts) {
            assertEquals("HTTP/1.1 200 OK", rawToolCall(host = host).first, host)
        }
        assertEquals(hosts.size, toolCalls.get())
    }

    @Test
    fun `allowed hosts setting admits more hosts and applies without a restart`() = runBlocking {
        val origin = "http://ws-7.corp.example:3000"
        assertEquals("HTTP/1.1 403 Forbidden", rawToolCall(host = "host.docker.internal:$port").first)
        assertEquals("HTTP/1.1 403 Forbidden", rawToolCall(host = "localhost:$port", origin = origin).first)
        assertEquals(0, toolCalls.get())

        extraHosts = "host.docker.internal, *.corp.example"
        assertEquals("HTTP/1.1 200 OK", rawToolCall(host = "host.docker.internal:$port").first)
        assertEquals("HTTP/1.1 200 OK", rawToolCall(host = "ws-7.corp.example:$port").first)
        val (status, headers) = rawToolCall(host = "localhost:$port", origin = origin)
        assertEquals("HTTP/1.1 200 OK", status)
        assertTrue(headers.any { it.equals("${HttpHeaders.AccessControlAllowOrigin}: $origin", ignoreCase = true) }, "$headers")
        assertEquals(HttpStatusCode.NoContent, preflight(origin, HttpMethod.Post, "content-type").status)
        assertEquals(3, toolCalls.get())

        for (host in listOf("corp.example", "ws-7.corp.example.evil", "docker.internal", "evil-host.docker.internal")) {
            assertEquals("HTTP/1.1 403 Forbidden", rawToolCall(host = "$host:$port").first, host)
        }

        extraHosts = ""
        assertEquals("HTTP/1.1 403 Forbidden", rawToolCall(host = "host.docker.internal:$port").first)
        assertEquals(3, toolCalls.get())
    }

    @Test
    fun `host patterns match whole host names case-insensitively`() {
        fun allowed(patterns: String, host: String) = AllowedHosts { patterns }.isAllowedHost(host)
        assertTrue(allowed("", "localhost"))
        assertTrue(allowed("", "[::1]"))
        assertFalse(allowed("", "host.docker.internal"))
        assertTrue(allowed("host.docker.internal", "HOST.docker.internal"))
        assertTrue(allowed("a, *.corp.example\tb", "x.y.corp.example"))
        assertFalse(allowed("*.corp.example", "corp.example"))
        assertTrue(allowed("10.0.0.*", "10.0.0.17"))
        assertFalse(allowed("10.0.0.*", "10.0.1.17"))
        assertFalse(allowed("my.host", "myxhost"), "a dot is not a regex wildcard")
        assertTrue(allowed("[fd00::1]", "[fd00::1]"))
        assertTrue(allowed("*", "anything.example"))
        assertEquals(2, parseHostPatterns(" a ,, b ").size)
    }

    @Test
    fun `isLoopbackOrigin accepts only bare loopback origins`() {
        for (origin in listOf(
            "http://localhost", "http://localhost:6274", "https://localhost:1",
            "http://127.0.0.1:5173", "http://[::1]:3000", "http://LOCALHOST:6274",
        )) {
            assertTrue(isLoopbackOrigin(origin), origin)
        }
        for (origin in listOf(
            "null", "", "localhost:6274", "file://", "ws://localhost:6274", "chrome-extension://abc",
            "http://localhost.evil.example", "http://evil.example#@localhost", "http://user@localhost:6274",
            "http://localhost:6274/path", "http://localhost:6274?x=1", "http://127.0.0.2:80",
            "http://0.0.0.0:6274", "http://[::ffff:127.0.0.1]:6274",
        )) {
            assertFalse(isLoopbackOrigin(origin), origin)
        }
    }
}
