/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The history-aware upstream checks on this repository. They need the pinned commit
 * [UPSTREAM_SNAPSHOT_COMMIT] in the clone and fail with a clear message without it (a shallow CI checkout):
 * this task is not a fallback, it is the check CI requires. Run with `./gradlew :buildSrc:upstreamHistoryTest`.
 */
class UpstreamHistoryTest {

    private val repoRoot = findRepositoryRoot()
    private val git = GitRepository(repoRoot)

    @Test
    fun `the pinned upstream baseline is in this clone and HEAD descends from it`() {
        requireUpstreamHistory(git)
        assertEquals(UPSTREAM_SNAPSHOT_TREE, git.text("rev-parse", "$UPSTREAM_SNAPSHOT_COMMIT^{tree}"))
    }

    @Test
    fun `the manifest matches the regular files of the upstream tree exactly`() {
        requireUpstreamHistory(git)
        val entries = gitTreeEntries(git, UPSTREAM_SNAPSHOT_COMMIT)
        val records = parseUpstreamManifestRecords(File(repoRoot, UPSTREAM_SNAPSHOT_MANIFEST_PATH).readText())
        assertEquals(emptyList(), manifestTreeProblems(records, regularFiles(entries)))
        assertEquals(
            mapOf("100644" to 1428, "100755" to 17, "120000" to 7),
            entries.groupingBy { it.mode }.eachCount(),
            "docs/upstream-provenance.md records these mode counts; the manifest excludes symbolic links",
        )
        assertEquals(UPSTREAM_SNAPSHOT_REGULAR_FILE_COUNT, regularFiles(entries).size)
    }

    @Test
    fun `renames, copies, mode changes and symbolic links since the baseline carry notices`() {
        val history = UpstreamHistory.read(git)
        val notice = File(repoRoot, "NOTICE").readText()
        val mappings = parsePathMappings(File(repoRoot, UPSTREAM_PATH_MAPPINGS_PATH).readText())
        val problems = upstreamHistoryProblems(history, notice, mappings)
        assertTrue(
            problems.isEmpty(),
            "These changes since upstream $UPSTREAM_SNAPSHOT_COMMIT break the change-notice rules (Apache 2.0 §4(b)). " +
                "Fix them as CONTRIBUTING.md describes, or record a reviewed mapping in $UPSTREAM_PATH_MAPPINGS_PATH:\n" +
                problems.joinToString("\n") { "  - $it" }
        )
    }

    @Test
    fun `the provenance record matches the Git objects of the baseline`() {
        requireUpstreamHistory(git)
        val provenance = File(repoRoot, "docs/upstream-provenance.md").readText()
        val entries = gitTreeEntries(git, UPSTREAM_SNAPSHOT_COMMIT).associateBy { it.path }
        listOf("LICENSE", "NOTICE", "EULA", "README.md", "VERSION").forEach { name ->
            val blob = entries.getValue(name).blob
            val bytes = git.blob(blob)
            val row = provenance.lines().single { it.startsWith("| [$name](") }
            val expected = "| ${bytes.size} | `$blob` | `${sha256Hex(bytes)}` |"
            assertTrue(row.endsWith(expected), "the $name row must end with $expected: $row")
        }
        val (parent, committerEpoch, subject) = git.text("show", "-s", "--format=%P%n%ct%n%s", UPSTREAM_SNAPSHOT_COMMIT).lines()
        listOf(parent, Instant.ofEpochSecond(committerEpoch.toLong()).toString(), subject).forEach {
            assertTrue(it in provenance, "docs/upstream-provenance.md must record '$it'")
        }
        assertEquals(UPSTREAM_NOTICE_BLOB, entries.getValue("NOTICE").blob)
        assertEquals(upstreamNoticeText(), git.blob(UPSTREAM_NOTICE_BLOB).toString(Charsets.UTF_8))
    }
}
