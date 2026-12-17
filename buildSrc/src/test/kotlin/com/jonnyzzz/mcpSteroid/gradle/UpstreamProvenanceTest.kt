/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Offline self-consistency of the upstream evidence: the snapshot manifest, the constants pinned in buildSrc
 * and docs/upstream-provenance.md agree with each other without Git history. `:buildSrc:upstreamHistoryTest`
 * checks the same facts against the Git objects of the pinned commit.
 */
class UpstreamProvenanceTest {

    private val repoRoot = findRepositoryRoot()
    private val manifestBytes = crlfToLf(File(repoRoot, UPSTREAM_SNAPSHOT_MANIFEST_PATH).readBytes())
    private val records = parseUpstreamManifestRecords(manifestBytes.toString(Charsets.UTF_8))
    private val provenance = File(repoRoot, "docs/upstream-provenance.md").readText()

    /** The five files whose blob IDs and SHA-256 docs/upstream-provenance.md records. */
    private val recordedFiles = listOf("LICENSE", "NOTICE", "EULA", "README.md", "VERSION")

    @Test
    fun `the manifest is the pinned file byte-for-byte`() {
        assertEquals(UPSTREAM_SNAPSHOT_MANIFEST_SHA256, sha256Hex(manifestBytes), "upstream-snapshot-files.txt changed; it must stay the reviewed manifest of $UPSTREAM_SNAPSHOT_COMMIT")
        assertEquals(UPSTREAM_SNAPSHOT_REGULAR_FILE_COUNT, records.size)
        assertEquals(emptyList(), manifestRecordProblems(records))
        assertTrue(manifestBytes.toString(Charsets.UTF_8).lineSequence().first().contains(UPSTREAM_SNAPSHOT_COMMIT))
    }

    @Test
    fun `altered, missing, duplicate and substituted records are detected`() {
        val tree = records.associate { it.path to it.blob }
        val readme = records.first { it.path == "README.md" }
        val other = records.first { it.path != "README.md" }
        val altered = records.map { if (it == readme) it.copy(blob = "0".repeat(40)) else it }
        val missing = records - readme
        val duplicate = records + readme
        val substituted = records.map { if (it == readme) it.copy(path = "README-renamed.md") else it }
        val swapped = records.map { if (it == readme) it.copy(path = other.path) else if (it == other) it.copy(path = readme.path) else it }

        assertEquals(listOf("the manifest records blob ${"0".repeat(40)} for 'README.md', the upstream tree has ${readme.blob}"), manifestTreeProblems(altered, tree))
        assertEquals(listOf("the manifest has no record for upstream file 'README.md'"), manifestTreeProblems(missing, tree))
        assertEquals(listOf("the manifest lists 'README.md' more than once"), manifestTreeProblems(duplicate, tree))
        assertEquals(substituted.size, records.size, "a substitution keeps the count")
        assertEquals(
            listOf("the manifest has no record for upstream file 'README.md'", "the manifest lists 'README-renamed.md', which is not a regular file of the upstream tree"),
            manifestTreeProblems(substituted, tree),
        )
        assertEquals(2, manifestTreeProblems(swapped, tree).size, "two paths with swapped blobs keep the count and the path set")

        // Offline, without the upstream tree, the pinned SHA-256 catches every one of them.
        listOf(altered, missing, duplicate, substituted, swapped).forEach { mutated ->
            val text = "# header\n" + mutated.joinToString("") { "${it.blob} ${it.path}\n" }
            assertNotEquals(UPSTREAM_SNAPSHOT_MANIFEST_SHA256, sha256Hex(text.toByteArray()))
        }
        assertFailsWith<IllegalArgumentException> { parseUpstreamManifest(duplicate.joinToString("") { "${it.blob} ${it.path}\n" }) }
        assertFailsWith<IllegalArgumentException> { parseUpstreamManifestRecords("not-a-sha README.md\n") }
    }

    @Test
    fun `the upstream NOTICE blocks rebuild the upstream NOTICE blob`() {
        val notice = upstreamNoticeText().toByteArray()
        assertEquals(UPSTREAM_NOTICE_BLOB, gitBlobSha1(notice))
        assertEquals(UPSTREAM_NOTICE_BLOB, records.single { it.path == "NOTICE" }.blob)
        assertEquals(755, notice.size)
    }

    @Test
    fun `the provenance record names the pinned baseline and the manifest hash`() {
        listOf(UPSTREAM_SNAPSHOT_COMMIT, UPSTREAM_SNAPSHOT_TREE, UPSTREAM_SNAPSHOT_MANIFEST_SHA256, UPSTREAM_NOTICE_BLOB).forEach {
            assertTrue(it in provenance, "docs/upstream-provenance.md must record $it")
        }
        assertTrue("GitHub records jonnyzzz/mcp-steroid as a fork of JetBrains/mcp-steroid." in provenance)
        assertTrue("1,428 regular non-executable files, 17 regular executable files and 7 symbolic links" in provenance)
        assertTrue("1,445" in provenance)
        listOf("official JetBrains fork", "JetBrains-approved", "endorsed by JetBrains.", "sponsored by JetBrains.").forEach {
            assertTrue(it !in provenance.replace("not affiliated with, sponsored by, or endorsed by JetBrains.", ""), "docs/upstream-provenance.md must not say '$it'")
        }
    }

    @Test
    fun `the provenance record lists the manifest blob of each recorded file`() {
        val blobs = records.associate { it.path to it.blob }
        recordedFiles.forEach { name ->
            val row = provenance.lines().singleOrNull { it.startsWith("| [$name](") }
                ?: error("docs/upstream-provenance.md has no single table row for $name")
            assertTrue("`${blobs.getValue(name)}`" in row, "the $name row must record blob ${blobs.getValue(name)}: $row")
            assertTrue("/blob/$UPSTREAM_SNAPSHOT_COMMIT/$name)" in row, "the $name row must link the pinned commit: $row")
        }
    }
}
