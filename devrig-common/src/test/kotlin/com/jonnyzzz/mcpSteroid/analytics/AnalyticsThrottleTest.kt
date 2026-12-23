/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.analytics

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class AnalyticsThrottleTest {
    private var time = 1_800_000_000_000
    private val hour = 60 * 60 * 1000L

    private fun throttle(folder: Path) = AnalyticsThrottle(folder.resolve("analytics")) { time }

    @Test
    fun `sends a heartbeat every 12 hours, across restarts`(@TempDir folder: Path) {
        assertEquals(0, throttle(folder).takeTurn("heartbeat", emptyMap()))
        repeat(23) {
            time += hour / 2
            assertNull(throttle(folder).takeTurn("heartbeat", emptyMap()))
        }
        time += hour / 2
        assertEquals(23, throttle(folder).takeTurn("heartbeat", emptyMap()))
        assertNull(throttle(folder).takeTurn("heartbeat", emptyMap()))
    }

    @Test
    fun `sends a heartbeat on each day, even within 12 hours`(@TempDir folder: Path) {
        val throttle = throttle(folder)
        // From 8:00 UTC to 23:00, and 1:00
        time += 15 * hour
        assertEquals(0, throttle.takeTurn("heartbeat", emptyMap()))
        time += 2 * hour
        assertEquals(0, throttle.takeTurn("heartbeat", emptyMap()))
        time += 2 * hour
        assertNull(throttle.takeTurn("heartbeat", emptyMap()))
    }

    @Test
    fun `sends other events every hour, and errors apart from successes`(@TempDir folder: Path) {
        val throttle = throttle(folder)
        assertEquals(0, throttle.takeTurn("exec_code", mapOf("result" to "success")))
        assertNull(throttle.takeTurn("exec_code", mapOf("result" to "success", "project" to "another")))
        assertEquals(0, throttle.takeTurn("exec_code", mapOf("result" to "error")))
        time += hour
        assertEquals(1, throttle.takeTurn("exec_code", mapOf("result" to "success")))
    }

    @Test
    fun `sends again after a clock that was ahead`(@TempDir folder: Path) {
        val throttle = throttle(folder)
        time += 1000 * hour
        assertEquals(0, throttle.takeTurn("heartbeat", emptyMap()))
        time -= 1000 * hour
        assertEquals(0, throttle.takeTurn("heartbeat", emptyMap()))
    }

    @Test
    fun `sends one of many at the same time`(@TempDir folder: Path) {
        val pool = Executors.newFixedThreadPool(8)
        try {
            val sent = pool.invokeAll(List(100) { Callable { throttle(folder).takeTurn("exec_code", emptyMap()) } }).mapNotNull { it.get() }
            assertEquals(listOf(0), sent)
        } finally {
            pool.shutdownNow()
        }
        time += hour
        assertEquals(99, throttle(folder).takeTurn("exec_code", emptyMap()))
    }

    @Test
    fun `takes any client name, and sends nothing without its folder`(@TempDir folder: Path) {
        assertEquals(0, throttle(folder).takeTurn("session_initialized", mapOf("client_name" to "../A:b*/\u00e9 ${"x".repeat(500)}")))
        assertEquals(1, Files.list(folder.resolve("analytics")).use { it.count() })
        val file = Files.writeString(folder.resolve("file"), "")
        assertNull(AnalyticsThrottle(file).takeTurn("heartbeat", emptyMap()))
    }
}
