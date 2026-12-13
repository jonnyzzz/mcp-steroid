/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Apache 2.0 §4(b): every file this fork changed from upstream JetBrains/mcp-steroid must carry a
 * prominent notice. The manifest `upstream-snapshot-files.txt` pins the upstream files and their blob
 * hashes at [UPSTREAM_SNAPSHOT_COMMIT]; CONTRIBUTING.md documents the notice format. This is the offline
 * check: it needs no Git history. `:buildSrc:upstreamHistoryTest` adds renames, copies, modes and links.
 */
class UpstreamChangeNoticeTest {

    private val repoRoot: File = findRepositoryRoot()

    private val manifest: Map<String, String> = parseUpstreamManifest(File(repoRoot, UPSTREAM_SNAPSHOT_MANIFEST_PATH).readText())

    private fun withTempTree(block: (Path) -> Unit) {
        val root = Files.createTempDirectory("upstream-notice")
        try {
            block(root)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun Path.write(path: String, text: String) {
        val file = resolve(path)
        Files.createDirectories(file.parent)
        Files.write(file, text.toByteArray())
    }

    private fun problems(root: Path, fixture: Map<String, String>, notice: String = "") =
        upstreamChangeNoticeProblems(WorkingTree(root), fixture, notice)

    private fun noticeListing(vararg entries: String) =
        "Intro\n\n$FILES_WITHOUT_INLINE_NOTICE_HEADING\n\n" + entries.joinToString("\n") { "- $it" } + "\n\n-----\n"

    @Test
    fun `every changed upstream file in this repository carries a change notice`() {
        val notice = File(repoRoot, "NOTICE").readText()
        val problems = upstreamChangeNoticeProblems(WorkingTree(repoRoot.toPath()), manifest, notice)
        assertTrue(
            problems.isEmpty(),
            "These files break the change-notice rules against upstream $UPSTREAM_SNAPSHOT_COMMIT (Apache 2.0 §4(b)). " +
                "Fix them as CONTRIBUTING.md describes:\n" + problems.joinToString("\n") { "  - $it" }
        )
    }

    @Test
    fun `NOTICE keeps VERSION as its only file without an inline notice`() {
        val listed = filesListedWithoutInlineNotice(File(repoRoot, "NOTICE").readText())
        assertEquals(setOf("VERSION"), listed, "NOTICE must keep the \"$FILES_WITHOUT_INLINE_NOTICE_HEADING\" section with VERSION")
    }

    @Test
    fun `the credited comparator ports keep their original JetBrains header and a modification notice`() {
        COMPARATOR_PORTS.forEach { port ->
            val file = File(repoRoot, port.forkPath)
            assertTrue(file.isFile, "${port.forkPath} is credited in NOTICE and must exist")
            val head = file.readLines().take(10).joinToString("\n")
            assertTrue(head.startsWith("// Copyright 2000-2024 JetBrains s.r.o. and contributors."), "${port.forkPath} lost its original header:\n$head")
            assertTrue("This file is derived from IntelliJ IDEA Community Edition:" in head && port.intellijCommunityPath in head, head)
            assertTrue("Modifications (Apache License 2.0, Section 4(b)):" in head, head)
        }
    }

    @Test
    fun `a newly changed upstream file without a notice fails and passes once the notice is added`() = withTempTree { root ->
        val original = "/* Copyright JetBrains */\npackage demo\n"
        root.write("Demo.kt", original)
        root.write("Same.kt", "unchanged\n")
        val fixture = mapOf(
            "Demo.kt" to gitBlobSha1(original.toByteArray()),
            "Same.kt" to gitBlobSha1("unchanged\n".toByteArray()),
            "Deleted.kt" to gitBlobSha1("gone\n".toByteArray()),
        )
        assertEquals(emptyList(), problems(root, fixture), "unchanged and deleted files pass")

        root.write("Demo.kt", "/* Copyright JetBrains */\npackage demo\nfun changed() = 1\n")
        assertEquals(listOf("Demo.kt"), problems(root, fixture).map { it.path })

        root.write("Demo.kt", "/* Copyright JetBrains */\n// $CHANGE_NOTICE_MARKER in 2026: add changed().\npackage demo\nfun changed() = 1\n")
        assertEquals(emptyList(), problems(root, fixture))
    }

    @Test
    fun `a notice must use the comment syntax of the file type`() {
        assertTrue(hasChangeNotice("A.kt", "/* Copyright */\n// $CHANGE_NOTICE_MARKER in 2026: fix x.\npackage a\n"))
        assertTrue(hasChangeNotice("a.md", "---\ntitle: x\n---\n<!-- $CHANGE_NOTICE_MARKER in 2026: fix x. -->\n# Doc\n"))
        assertTrue(hasChangeNotice("a.html", "{{/* $CHANGE_NOTICE_MARKER in 2026: fix x. */}}\n<div/>\n"))
        assertTrue(hasChangeNotice("run.sh", "#!/bin/sh\n# $CHANGE_NOTICE_MARKER in 2026: fix x.\necho\n"))
        assertTrue(hasChangeNotice("site.css", "/* $CHANGE_NOTICE_MARKER in 2026: fix x. */\nbody {}\n"))
        assertTrue(hasChangeNotice("run.cmd", "@echo off\nREM $CHANGE_NOTICE_MARKER in 2026: fix x.\n"))
        assertTrue(hasChangeNotice("EULA", "Terms.\n" + "body\n".repeat(100) + "$CHANGE_NOTICE_MARKER in 2026: fix x.\n\n"))

        assertFalse(hasChangeNotice("a.md", "// $CHANGE_NOTICE_MARKER in 2026: fix x.\n"), "a Kotlin comment is not a Markdown notice")
        assertFalse(hasChangeNotice("a.md", "<!-- $CHANGE_NOTICE_MARKER in 2026: fix x.\n-->\n"), "the comment must close on the notice line")
        assertFalse(hasChangeNotice("A.kt", "# $CHANGE_NOTICE_MARKER in 2026: fix x.\n"), "a hash line is not a Kotlin comment")
        assertFalse(hasChangeNotice("run.sh", "// $CHANGE_NOTICE_MARKER in 2026: fix x.\n"))
        assertFalse(hasChangeNotice("EULA", "$CHANGE_NOTICE_MARKER in 2026: fix x.\n" + "body\n".repeat(100)), "a legal text's notice sits at its end")
        assertFalse(hasChangeNotice("A.kt", "// $CHANGE_NOTICE_MARKER in <year>: fix x.\n"), "a year is required")
        assertFalse(hasChangeNotice("A.kt", "// $CHANGE_NOTICE_MARKER in 2026:\n"), "a description is required")
        assertFalse(hasChangeNotice("VERSION", "$CHANGE_NOTICE_MARKER in 2026: fix x.\n"), "VERSION cannot hold a notice")
        assertFalse(hasChangeNotice("data.unknown-type", "# $CHANGE_NOTICE_MARKER in 2026: fix x.\n"), "unknown types have no notice rule")
    }

    @Test
    fun `prose that mentions the marker does not count as a notice`() {
        assertFalse(hasChangeNotice("a.md", "Docs say: every file carries a `$CHANGE_NOTICE_MARKER in <year>: ...` line.\n"))
        assertFalse(hasChangeNotice("a.md", "The notice is: $CHANGE_NOTICE_MARKER in 2026: fix x.\n"))
        assertFalse(hasChangeNotice("a.md", "# Guide\n```html\n<!-- $CHANGE_NOTICE_MARKER in 2026: an example -->\n```\n"), "a fenced example is not a notice")
        assertFalse(hasChangeNotice("A.kt", "package a\n" + "val x = 1\n".repeat(40) + "// $CHANGE_NOTICE_MARKER in 2026: an example\n" + "val y = 2\n".repeat(40)))
    }

    @Test
    fun `a notice in a CRLF file counts`() {
        assertTrue(hasChangeNotice("a.md", "<!-- $CHANGE_NOTICE_MARKER in 2026: fix x. -->\r\n# Doc\r\n"))
        assertTrue(hasChangeNotice("NOTICE", "Text\r\n\r\n$CHANGE_NOTICE_MARKER in 2026: fix x.\r\n"))
    }

    @Test
    fun `a changed file listed in NOTICE passes without an inline notice`() = withTempTree { root ->
        root.write("VERSION", "0.128\n")
        val fixture = mapOf("VERSION" to gitBlobSha1("0.102\n".toByteArray()))
        assertEquals(listOf("VERSION"), problems(root, fixture, "NOTICE without the section\n").map { it.path })
        assertEquals(emptyList(), problems(root, fixture, noticeListing("VERSION (the release version)")))
    }

    @Test
    fun `NOTICE cannot list a file that can hold an inline notice`() = withTempTree { root ->
        root.write("README.md", "# Changed\n")
        val fixture = mapOf("README.md" to gitBlobSha1("# Original\n".toByteArray()))
        val problems = problems(root, fixture, noticeListing("README.md (changed)"))
        assertEquals(listOf("README.md"), problems.map { it.path })
        assertTrue("can hold an inline notice" in problems.single().reason, problems.toString())
    }

    @Test
    fun `stale NOTICE entries fail`() = withTempTree { root ->
        root.write("VERSION", "0.102\n")
        root.write("data.json", "{}\n")
        val fixture = mapOf(
            "VERSION" to gitBlobSha1("0.102\n".toByteArray()),
            "data.json" to gitBlobSha1("{}\n".toByteArray()),
            "gone.csv" to gitBlobSha1("a,b\n".toByteArray()),
        )
        val problems = problems(root, fixture, noticeListing("VERSION (unchanged)", "gone.csv (deleted)", "not-upstream.json (new)"))
        assertEquals(listOf("not-upstream.json", "VERSION", "gone.csv").sorted(), problems.map { it.path }.sorted(), problems.toString())
        assertTrue(problems.all { "not a file of upstream" in it.reason || "stale entry" in it.reason }, problems.toString())
    }

    @Test
    fun `a changed file of an unknown type fails until a rule covers it`() = withTempTree { root ->
        root.write("data.unknown-type", "changed\n")
        val problems = problems(root, mapOf("data.unknown-type" to gitBlobSha1("original\n".toByteArray())))
        assertTrue("no change-notice rule covers this file type" in problems.single().reason, problems.toString())
    }

    @Test
    fun `deleting a root legal file or a credited port fails, other deletions pass`() = withTempTree { root ->
        val fixture = mapOf(
            "NOTICE" to gitBlobSha1("n\n".toByteArray()),
            COMPARATOR_PORTS.first().forkPath to gitBlobSha1("c\n".toByteArray()),
            "npx/package.json" to gitBlobSha1("{}\n".toByteArray()),
        )
        assertEquals(listOf(COMPARATOR_PORTS.first().forkPath, "NOTICE").sorted(), problems(root, fixture).map { it.path }.sorted())
    }

    @Test
    fun `a CRLF checkout of an unchanged file counts as unchanged`() = withTempTree { root ->
        root.write("a.md", "line one\r\nline two\r\n")
        val fixture = mapOf("a.md" to gitBlobSha1("line one\nline two\n".toByteArray()))
        assertEquals(emptyList(), problems(root, fixture))
    }

    @Test
    fun `paths with spaces work in the manifest, the working tree and the NOTICE list`() = withTempTree { root ->
        root.write("docs/with space/file one.md", "changed\n")
        root.write("dir two/data file.json", "{\"changed\": true}\n")
        val manifestText = "# comment\n" +
            gitBlobSha1("original\n".toByteArray()) + " docs/with space/file one.md\n" +
            gitBlobSha1("{}\n".toByteArray()) + " dir two/data file.json\n"
        val fixture = parseUpstreamManifest(manifestText)
        assertEquals(setOf("docs/with space/file one.md", "dir two/data file.json"), fixture.keys)
        val problems = problems(root, fixture, noticeListing("dir two/data file.json (data)"))
        assertEquals(listOf("docs/with space/file one.md"), problems.map { it.path }, problems.toString())
    }

    @Test
    fun `an upstream path reached through a symbolic link is reported and never read`() = withTempTree { root ->
        // A seam stands in for the link: Windows accounts often cannot create one, and the check must not
        // even open the file behind it.
        root.write("docs/a.md", "outside content\n")
        val links = setOf(root.resolve("docs"))
        val tree = WorkingTree(root) { it in links }
        val fixture = mapOf("docs/a.md" to gitBlobSha1("original\n".toByteArray()))
        val problems = upstreamChangeNoticeProblems(tree, fixture, "")
        assertEquals(listOf("docs/a.md"), problems.map { it.path })
        assertTrue("symbolic link 'docs'" in problems.single().reason, problems.toString())
        assertEquals(WorkingTreeEntry.SymbolicLink("docs"), tree.entry("docs/a.md"))
    }
}
