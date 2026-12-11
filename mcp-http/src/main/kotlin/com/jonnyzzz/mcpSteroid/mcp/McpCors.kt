/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.mcp

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import org.slf4j.LoggerFactory
import java.net.URI

/**
 * CORS for the local MCP HTTP server.
 *
 * A request without an `Origin` header is not a browser request: agent CLIs (Claude Code, Codex,
 * Gemini, devrig) send none, get no CORS headers, and pass through untouched.
 *
 * A request with `Origin` comes from a web page. Only pages served from this machine —
 * `http(s)://localhost`, `127.0.0.1` or `[::1]` on any port, e.g. the MCP Inspector — get CORS
 * headers. Any other `Origin`, `null` and unparsable values included, is answered with 403 before
 * a route runs, as the MCP transport spec requires of a server that sees an invalid `Origin`.
 * There is no same-origin shortcut: a DNS-rebinding page (`http://evil.example:<port>` resolved to
 * 127.0.0.1) sends a matching `Host` and is refused all the same.
 *
 * Not Ktor's `CORS` plugin: it lets a request through unchecked when it cannot parse the `Origin`,
 * which is every IPv6 origin.
 */
fun Application.installMcpCors() {
    install(McpCors)
}

private val log = LoggerFactory.getLogger("com.jonnyzzz.mcpSteroid.mcp.McpCors")

private val ALLOWED_METHODS = listOf(HttpMethod.Get, HttpMethod.Post, HttpMethod.Delete)

private val ALLOWED_REQUEST_HEADERS = listOf(
    HttpHeaders.ContentType,
    HttpHeaders.Accept,
    HttpHeaders.AcceptLanguage,
    HttpHeaders.ContentLanguage,
    HttpHeaders.LastEventID,
    McpHttpTransport.SESSION_HEADER,
    McpHttpTransport.PROTOCOL_VERSION_HEADER,
)

private val EXPOSED_HEADERS = listOf(
    McpHttpTransport.SESSION_HEADER,
    McpHttpTransport.SESSION_NOTICE_HEADER,
    McpHttpTransport.PROTOCOL_VERSION_HEADER,
)

private const val PREFLIGHT_MAX_AGE_SECONDS = 600

private val McpCors = createApplicationPlugin("McpCors") {
    onCall { call ->
        call.response.header(HttpHeaders.Vary, HttpHeaders.Origin)
        val origins = call.request.headers.getAll(HttpHeaders.Origin) ?: return@onCall

        val origin = origins.singleOrNull()
        if (origin == null || !isLoopbackOrigin(origin)) {
            refuse(call, "origin $origins is not a loopback origin")
            return@onCall
        }
        val requestedMethod = call.request.header(HttpHeaders.AccessControlRequestMethod)
        if (call.request.httpMethod != HttpMethod.Options || requestedMethod == null) {
            call.response.header(HttpHeaders.AccessControlAllowOrigin, origin)
            call.response.header(HttpHeaders.AccessControlExposeHeaders, EXPOSED_HEADERS.joinToString(", "))
            return@onCall
        }

        // Preflight
        if (ALLOWED_METHODS.none { it.value == requestedMethod }) {
            refuse(call, "preflight method $requestedMethod from $origin is not allowed")
            return@onCall
        }
        val requestedHeaders = call.request.headers.getAll(HttpHeaders.AccessControlRequestHeaders).orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val unknownHeaders = requestedHeaders.filter { header -> ALLOWED_REQUEST_HEADERS.none { it.equals(header, ignoreCase = true) } }
        if (unknownHeaders.isNotEmpty()) {
            refuse(call, "preflight headers $unknownHeaders from $origin are not allowed")
            return@onCall
        }
        call.response.header(HttpHeaders.AccessControlAllowOrigin, origin)
        call.response.header(HttpHeaders.AccessControlAllowMethods, ALLOWED_METHODS.joinToString(", ") { it.value })
        call.response.header(HttpHeaders.AccessControlAllowHeaders, ALLOWED_REQUEST_HEADERS.joinToString(", "))
        call.response.header(HttpHeaders.AccessControlMaxAge, PREFLIGHT_MAX_AGE_SECONDS.toString())
        call.respond(HttpStatusCode.NoContent)
    }
}

private suspend fun refuse(call: ApplicationCall, reason: String) {
    log.warn("[MCP-CORS] 403 for ${call.request.httpMethod.value} ${call.request.uri}: $reason")
    call.respond(HttpStatusCode.Forbidden)
}

private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "[::1]")

/** True for `http(s)://<loopback host>[:port]` with nothing else in it. */
fun isLoopbackOrigin(origin: String): Boolean {
    val uri = try {
        URI(origin)
    } catch (e: Exception) {
        log.debug("[MCP-CORS] unparsable origin '$origin': ${e.message}")
        return false
    }
    return uri.scheme?.lowercase() in setOf("http", "https") &&
            uri.host?.lowercase() in LOOPBACK_HOSTS &&
            uri.rawUserInfo == null &&
            uri.rawPath.isNullOrEmpty() &&
            uri.rawQuery == null &&
            uri.rawFragment == null
}
