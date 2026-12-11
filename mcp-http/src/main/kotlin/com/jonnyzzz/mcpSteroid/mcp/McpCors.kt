/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.mcp

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import org.slf4j.LoggerFactory
import java.net.URI

/**
 * `Host` check and CORS for the local MCP HTTP server.
 *
 * An allowed host is `localhost`, `127.0.0.1` or `[::1]`, or a host matching one of
 * [extraAllowedHosts] (see [parseHostPatterns]). Ports never matter.
 *
 * Every request must carry a `Host` naming an allowed host, or it is answered with 403 before a
 * route runs. Agent CLIs send the host of the URL they were given (`localhost:6315`), so they pass;
 * a DNS-rebinding page (`http://evil.example:6315` resolved to 127.0.0.1) sends `evil.example` and
 * is refused even when it sends no `Origin`, e.g. on a plain GET.
 *
 * A request without an `Origin` header is not a browser request: agent CLIs (Claude Code, Codex,
 * Gemini, devrig) send none, get no CORS headers, and pass through untouched.
 *
 * A request with `Origin` comes from a web page. Only pages served from an allowed host, e.g. the
 * MCP Inspector on `http://localhost:6274`, get CORS headers. Any other `Origin`, `null` and
 * unparsable values included, is answered with 403, as the MCP transport spec requires of a server
 * that sees an invalid `Origin`.
 *
 * Not Ktor's `CORS` plugin: it lets a request through unchecked when it cannot parse the `Origin`,
 * which is every IPv6 origin.
 *
 * @param extraAllowedHosts read on every request, so a changed setting applies without a restart
 */
fun Application.installMcpCors(extraAllowedHosts: () -> String = { "" }) {
    install(McpCors) {
        this.extraAllowedHosts = extraAllowedHosts
    }
}

class McpCorsConfig {
    var extraAllowedHosts: () -> String = { "" }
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

private val McpCors = createApplicationPlugin("McpCors", ::McpCorsConfig) {
    val allowedHosts = AllowedHosts(pluginConfig.extraAllowedHosts)
    onCall { call ->
        call.response.header(HttpHeaders.Vary, HttpHeaders.Origin)
        val hosts = call.request.headers.getAll(HttpHeaders.Host).orEmpty()
        val host = hosts.singleOrNull()
        if (host == null || !allowedHosts.isAllowedHostHeader(host)) {
            refuse(call, "Host $hosts is not an allowed host$SETTING_HINT")
            return@onCall
        }

        val origins = call.request.headers.getAll(HttpHeaders.Origin) ?: return@onCall
        val origin = origins.singleOrNull()
        if (origin == null || !allowedHosts.isAllowedOrigin(origin)) {
            refuse(call, "Origin $origins is not served from an allowed host$SETTING_HINT")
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

private const val SETTING_HINT = " (more hosts can be allowed with the mcp.steroid.server.allowedHosts registry key)"

private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "[::1]")

/**
 * Parses extra allowed host patterns: separated by commas or whitespace, matched case-insensitively
 * against the whole host name (no port), where `*` stands for any run of characters.
 * Examples: `my-workstation`, `*.corp.example`, `10.0.0.*`, `[fd00::1]`. A lone `*` allows every host.
 */
fun parseHostPatterns(text: String): List<Regex> = text
    .split(',', ' ', '\t', '\n', '\r')
    .map { it.trim().lowercase() }
    .filter { it.isNotEmpty() }
    .map { pattern -> Regex(pattern.split('*').joinToString(".*") { Regex.escape(it) }) }

class AllowedHosts(private val extraAllowedHosts: () -> String = { "" }) {
    @Volatile
    private var parsed: Pair<String, List<Regex>> = "" to emptyList()

    private fun extraPatterns(): List<Regex> {
        val text = extraAllowedHosts()
        val cached = parsed
        if (cached.first == text) return cached.second
        return parseHostPatterns(text).also { parsed = text to it }
    }

    /** [host] is a bare host name as [URI.getHost] returns it: `localhost`, `10.0.0.5`, `[::1]`. */
    fun isAllowedHost(host: String): Boolean {
        val name = host.lowercase()
        return name in LOOPBACK_HOSTS || extraPatterns().any { it.matches(name) }
    }

    /** True for a `Host` header value `<allowed host>[:port]`. */
    fun isAllowedHostHeader(value: String): Boolean {
        val uri = parse("http://$value") ?: return false
        return uri.host != null && isAllowedHost(uri.host) &&
                uri.rawUserInfo == null &&
                uri.rawPath.isNullOrEmpty() &&
                uri.rawQuery == null &&
                uri.rawFragment == null
    }

    /** True for `http(s)://<allowed host>[:port]` with nothing else in it. */
    fun isAllowedOrigin(origin: String): Boolean {
        val uri = parse(origin) ?: return false
        return uri.scheme?.lowercase() in setOf("http", "https") &&
                uri.host != null && isAllowedHost(uri.host) &&
                uri.rawUserInfo == null &&
                uri.rawPath.isNullOrEmpty() &&
                uri.rawQuery == null &&
                uri.rawFragment == null
    }

    private fun parse(value: String): URI? = try {
        URI(value)
    } catch (e: Exception) {
        log.debug("[MCP-CORS] unparsable '$value': ${e.message}")
        null
    }
}

/** True for `http(s)://<loopback host>[:port]` with nothing else in it. */
fun isLoopbackOrigin(origin: String): Boolean = AllowedHosts().isAllowedOrigin(origin)
