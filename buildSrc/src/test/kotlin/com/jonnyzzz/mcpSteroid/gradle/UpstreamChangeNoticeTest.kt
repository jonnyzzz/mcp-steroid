/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Apache 2.0 §4(b): every file this fork changed from upstream JetBrains/mcp-steroid must carry a
 * prominent notice. The manifest `upstream-snapshot-files.txt` pins the upstream files and their blob
 * hashes at [UPSTREAM_SNAPSHOT_COMMIT]; CONTRIBUTING.md documents the notice format.
 */
class UpstreamChangeNoticeTest {

    // buildSrc has its own settings.gradle.kts, so the root is the first directory up that holds both
    // settings.gradle.kts and buildSrc/ (the same lookup as BuildScriptIncrementalInputsTest).
    private val repoRoot: File = run {
        var dir: File? = File(".").canonicalFile
        while (dir != null && !(File(dir, "settings.gradle.kts").isFile && File(dir, "buildSrc").isDirectory)) {
            dir = dir.parentFile
        }
        dir ?: error("No directory with settings.gradle.kts and buildSrc/ above ${File(".").canonicalPath}")
    }

    private val manifest: Map<String, String> = run {
        val resource = javaClass.classLoader.getResource("upstream-snapshot-files.txt")
            ?: error("upstream-snapshot-files.txt is missing from the buildSrc test resources")
        parseUpstreamManifest(resource.readText())
    }

    @Test
    fun `every changed upstream file in this repository carries a change notice`() {
        val notice = File(repoRoot, "NOTICE").readText()
        val unmarked = findUnmarkedUpstreamChanges(repoRoot, manifest, notice)
        assertTrue(
            unmarked.isEmpty(),
            "These files differ from upstream $UPSTREAM_SNAPSHOT_COMMIT but carry no " +
                "\"$CHANGE_NOTICE_MARKER\" notice (Apache 2.0 §4(b)). Add one as CONTRIBUTING.md describes:\n" +
                unmarked.joinToString("\n") { "  - $it" }
        )
    }

    @Test
    fun `files NOTICE lists without an inline notice are upstream files`() {
        val listed = filesListedWithoutInlineNotice(File(repoRoot, "NOTICE").readText())
        assertTrue(listed.isNotEmpty(), "NOTICE must keep the \"$FILES_WITHOUT_INLINE_NOTICE_HEADING\" section")
        assertEquals(emptySet(), listed - manifest.keys, "NOTICE lists files that are not in the upstream snapshot")
    }

    @Test
    fun `the manifest covers the upstream snapshot`() {
        assertEquals(1445, manifest.size, "upstream-snapshot-files.txt must list every regular file of $UPSTREAM_SNAPSHOT_COMMIT")
        assertTrue("LICENSE" in manifest && "NOTICE" in manifest && "EULA" in manifest)
    }

    @Test
    fun `a newly changed upstream file without a notice fails and passes once the notice is added`() {
        val root = Files.createTempDirectory("upstream-notice").toFile()
        try {
            val original = "/* Copyright JetBrains */\npackage demo\n"
            File(root, "Demo.kt").writeText(original)
            File(root, "Same.kt").writeText("unchanged\n")
            val fixture = mapOf(
                "Demo.kt" to gitBlobSha1(original.toByteArray()),
                "Same.kt" to gitBlobSha1("unchanged\n".toByteArray()),
                "Deleted.kt" to gitBlobSha1("gone\n".toByteArray()),
            )
            assertEquals(emptyList(), findUnmarkedUpstreamChanges(root, fixture, ""), "unchanged and deleted files pass")

            File(root, "Demo.kt").writeText("/* Copyright JetBrains */\npackage demo\nfun changed() = 1\n")
            assertEquals(listOf("Demo.kt"), findUnmarkedUpstreamChanges(root, fixture, ""))

            File(root, "Demo.kt").writeText(
                "/* Copyright JetBrains */\n// $CHANGE_NOTICE_MARKER in 2026: add changed().\npackage demo\nfun changed() = 1\n"
            )
            assertEquals(emptyList(), findUnmarkedUpstreamChanges(root, fixture, ""))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `a notice must be its own line near the top or the end`() {
        assertTrue(hasChangeNotice("/* Copyright */\n// $CHANGE_NOTICE_MARKER in 2026: fix x.\npackage a\n"))
        assertTrue(hasChangeNotice("---\ntitle: x\n---\n<!-- $CHANGE_NOTICE_MARKER in 2026: fix x. -->\n# Doc\n"))
        assertTrue(hasChangeNotice("{{/* $CHANGE_NOTICE_MARKER in 2026: fix x. */}}\n<div/>\n"))
        assertTrue(hasChangeNotice("Terms.\n" + "body\n".repeat(100) + "$CHANGE_NOTICE_MARKER in 2026: fix x.\n"))
        assertTrue(!hasChangeNotice("Docs say: every file carries a `$CHANGE_NOTICE_MARKER in <year>: ...` line.\n"))
        assertTrue(!hasChangeNotice("# Guide\n" + "text\n".repeat(40) + "// $CHANGE_NOTICE_MARKER in 2026: an example\n" + "text\n".repeat(40)))
    }

    @Test
    fun `a changed file listed in NOTICE passes without an inline notice`() {
        val root = Files.createTempDirectory("upstream-notice").toFile()
        try {
            File(root, "VERSION").writeText("0.128\n")
            val fixture = mapOf("VERSION" to gitBlobSha1("0.102\n".toByteArray()))
            assertEquals(listOf("VERSION"), findUnmarkedUpstreamChanges(root, fixture, "NOTICE without the section\n"))
            val notice = "Intro\n\n$FILES_WITHOUT_INLINE_NOTICE_HEADING\n\n- VERSION (the release version)\n\n-----\n"
            assertEquals(emptyList(), findUnmarkedUpstreamChanges(root, fixture, notice))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `a CRLF checkout of an unchanged file counts as unchanged`() {
        val root = Files.createTempDirectory("upstream-notice").toFile()
        try {
            File(root, "a.md").writeText("line one\r\nline two\r\n")
            val fixture = mapOf("a.md" to gitBlobSha1("line one\nline two\n".toByteArray()))
            assertEquals(emptyList(), findUnmarkedUpstreamChanges(root, fixture, ""))
        } finally {
            root.deleteRecursively()
        }
    }
}
