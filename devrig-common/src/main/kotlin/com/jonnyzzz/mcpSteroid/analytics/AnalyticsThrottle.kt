/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.analytics

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Limits how often analytics events go out, for all processes that share [folder]: agents start many short devrig processes.
 *
 * Each kind of event has a small file there with the time of the last one that was sent, and the number held back since.
 */
class AnalyticsThrottle(
    private val folder: Path,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /**
     * The number of events of this kind held back since the last one that was sent, or null if this one has to be held back too.
     * Also null if the file can't be used: without it there is no limit.
     */
    fun takeTurn(event: String, properties: Map<String, Any>): Int? = synchronized(LOCK) {
        val kind = (listOf(event) + KIND_PROPERTIES.mapNotNull { properties[it]?.toString() })
            .joinToString("-") { it.lowercase().replace(UNSAFE, "_").take(40) }
        try {
            Files.createDirectories(folder)
            FileChannel.open(folder.resolve(kind), CREATE, READ, WRITE).use { file ->
                file.lock().use {
                    val numbers = read(file).split(' ').mapNotNull { it.toLongOrNull() }
                    val sentAt = numbers.getOrNull(0)
                    val heldBack = numbers.getOrNull(1) ?: 0
                    val time = now()
                    val isDue = sentAt == null || isDue(event, sentAt, time)
                    write(file, if (isDue) "$time 0" else "$sentAt ${heldBack + 1}")
                    if (isDue) heldBack.toInt() else null
                }
            }
        } catch (e: IOException) {
            System.err.println("[mcp-steroid] Analytics are off, since $folder can't be used: ${e.message}")
            null
        }
    }

    private fun read(file: FileChannel): String {
        val buffer = ByteBuffer.allocate(64)
        file.read(buffer, 0)
        return String(buffer.array(), 0, buffer.position(), Charsets.US_ASCII).trim()
    }

    private fun write(file: FileChannel, text: String) {
        file.truncate(0)
        file.write(ByteBuffer.wrap(text.toByteArray(Charsets.US_ASCII)), 0)
    }

    companion object {
        private val LOCK = Any()
        private val UNSAFE = Regex("[^a-z0-9_.]")

        /** Events that differ in one of these are of different kinds, so that an error isn't held back by a success. */
        private val KIND_PROPERTIES = listOf("result", "mode", "context", "client_name")

        /** They only say that somebody uses it. */
        private val PRESENCE = setOf("heartbeat", "started", "session_initialized", "mcp_session_initialized", "plugin_startup_per_project")

        private fun periodOf(event: String): Duration = if (event in PRESENCE) 12.hours else 1.hours

        private fun isDue(event: String, sentAt: Long, now: Long): Boolean {
            // A time in the future is from a clock that was wrong
            if (now - sentAt !in 0 until periodOf(event).inWholeMilliseconds) return true
            // To count the installations in use on each day, which PostHog counts in UTC
            return event in PRESENCE && now / DAY != sentAt / DAY
        }

        private val DAY = 24.hours.inWholeMilliseconds
    }
}
