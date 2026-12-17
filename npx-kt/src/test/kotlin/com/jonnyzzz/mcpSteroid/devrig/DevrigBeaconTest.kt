/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
// Modified by the fork maintainers in 2026: test both telemetry controls with a recording client.
package com.jonnyzzz.mcpSteroid.devrig

import com.jonnyzzz.mcpSteroid.testHelper.runWithCloseableStack
import com.posthog.server.PostHogInterface
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DevrigBeaconTest {
    @Test
    fun `constructor registers coroutine cleanup with lifetime`(@TempDir tempDir: Path) = runWithCloseableStack { lifetime ->
        val scope = DevrigBeacon(HomePaths(tempDir.resolve("home")), lifetime)
        scope.capture("test_event")
        //TODO: assert there is no errors logged
    }

    @Test
    fun `environment opt-out avoids analytics initialization and identity creation`(@TempDir tempDir: Path) {
        assertOptOut(tempDir, telemetry = "off", disabled = false)
    }

    @Test
    fun `system property opt-out applies even with telemetry set to on`(@TempDir tempDir: Path) {
        assertOptOut(tempDir, telemetry = "on", disabled = true)
    }

    @Test
    fun `enabled telemetry sends an event with the stored distinct identifier`(@TempDir tempDir: Path) {
        val recorder = Recorder()
        runWithCloseableStack { lifetime ->
            val beacon = DevrigBeacon(HomePaths(tempDir), lifetime, telemetry = null, disabled = false) {
                recorder.createClient()
            }
            beacon.captureStarted("mcp")
            val (id, event) = runBlocking { withTimeout(5_000) { recorder.event.await() } }
            assertEquals(1, recorder.initializations)
            assertEquals("devrig_started", event)
            assertEquals(Files.readString(tempDir.resolve(".devrig-user-id")).trim(), id)
        }
    }

    private fun assertOptOut(tempDir: Path, telemetry: String, disabled: Boolean) {
        val recorder = Recorder()
        val home = tempDir.resolve("home")
        runWithCloseableStack { lifetime ->
            val beacon = DevrigBeacon(HomePaths(home), lifetime, telemetry, disabled) { recorder.createClient() }
            beacon.captureStarted("mcp")
            beacon.capture("session_initialized")
            beacon.capture("exec_code")
            beacon.captureScore(100, context = "feedback")
            beacon.capture("self_update_started")
            beacon.runHeartbeat()
        }
        assertEquals(0, recorder.initializations)
        assertFalse(recorder.event.isCompleted)
        assertFalse(Files.exists(home))
    }

    private class Recorder {
        var initializations = 0
            private set
        val event = CompletableDeferred<Pair<String, String>>()

        fun createClient(): PostHogInterface {
            initializations++
            val type = PostHogInterface::class.java
            return type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
                when (method.name) {
                    "capture" -> event.complete(args[0] as String to args[1] as String)
                    "flush", "close" -> Unit
                    else -> error("Unexpected analytics call: ${method.name}")
                }
                null
            })
        }
    }
}
