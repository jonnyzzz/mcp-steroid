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
 * CORS of the MCP HTTP server ([installMcpCors]), wired as in production:
 * CORS headers appear only when the request carries an `Origin`, only loopback origins get them,
 * and every other origin is refused with 403 before the MCP route runs.
 */
class McpCorsTest {
    private lateinit var server: EmbeddedServer<*, *>
    private lateinit var client: HttpClient
    private val toolCalls = AtomicInteger()
    private var port: Int = 0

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
            installMcpCors()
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

    @Test
    fun `DNS rebinding page is not treated as same origin`() {
        // A page on http://rebind.example:<port> whose name now resolves to 127.0.0.1: the browser
        // sends a matching Host and Origin. Raw socket, so the Host header is exactly what we write.
        val body = """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"count","arguments":{}}}"""
        val statusLine = Socket("127.0.0.1", port).use { socket ->
            val request = "POST /mcp HTTP/1.1\r\n" +
                    "Host: rebind.example:$port\r\n" +
                    "Origin: http://rebind.example:$port\r\n" +
                    "Content-Type: application/json\r\n" +
                    "Accept: application/json\r\n" +
                    "Content-Length: ${body.toByteArray().size}\r\n" +
                    "Connection: close\r\n\r\n" + body
            socket.getOutputStream().apply { write(request.toByteArray()); flush() }
            socket.getInputStream().bufferedReader().readLine()
        }
        assertEquals("HTTP/1.1 403 Forbidden", statusLine)
        assertEquals(0, toolCalls.get())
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
