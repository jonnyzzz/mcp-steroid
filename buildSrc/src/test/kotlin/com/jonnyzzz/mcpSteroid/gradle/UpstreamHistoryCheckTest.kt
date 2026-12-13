/* Copyright 2026 Eugene Petrenko (mcp@jonnyzzz.com). Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Fixtures for the history-aware change-notice check: each test builds a small Git repository with an
 * "upstream" commit and a "fork" commit and runs [upstreamHistoryProblems] on it. Symbolic links are created
 * in the Git index only, so the tests need no file-system links (a Windows account often cannot make one).
 */
class UpstreamHistoryCheckTest {

    private val body = (1..30).joinToString("") { "line $it of a file long enough for rename detection\n" }

    private class Repo : AutoCloseable {
        val dir: File = Files.createTempDirectory("upstream-history").toFile()
        val git = GitRepository(dir)

        init {
            git.run("init", "-q")
            git.run("config", "core.autocrlf", "false")
        }

        fun write(path: String, text: String) {
            val file = File(dir, path)
            file.parentFile.mkdirs()
            file.writeBytes(text.toByteArray())
            git.run("add", "--", path)
        }

        fun remove(path: String) {
            git.run("rm", "-q", "--", path)
        }

        fun symlinkInIndex(path: String, target: String) {
            val targetFile = Files.createTempFile("link-target", ".txt").toFile()
            try {
                targetFile.writeText(target)
                val blob = git.text("hash-object", "-w", targetFile.absolutePath)
                git.run("update-index", "--add", "--cacheinfo", "120000,$blob,$path")
            } finally {
                if (!targetFile.delete()) System.err.println("Could not delete $targetFile")
            }
        }

        fun commit(message: String): String {
            git.run("-c", "user.name=Fixture", "-c", "user.email=fixture@example.invalid", "-c", "commit.gpgsign=false", "commit", "-q", "--no-verify", "--allow-empty", "-m", message)
            return git.text("rev-parse", "HEAD")
        }

        fun history(base: String) = UpstreamHistory.read(git, base, "HEAD", expectedTree = git.text("rev-parse", "$base^{tree}"))

        fun problems(base: String, notice: String = "", mappings: String = "") =
            upstreamHistoryProblems(history(base), notice, parsePathMappings(mappings))

        override fun close() {
            dir.deleteRecursively()
        }
    }

    /** JUnit 4 test methods must return void, so every fixture body is a Unit lambda. */
    private fun withRepo(block: (Repo) -> Unit) = Repo().use(block)

    private fun notice(naming: String) = "// $CHANGE_NOTICE_MARKER in 2026: moved from $naming.\n"

    @Test
    fun `an unchanged fork has no problems`() = withRepo { repo ->
        repo.write("A.kt", body)
        val base = repo.commit("upstream")
        repo.write("New.kt", "fun added() = 1\n")
        repo.commit("fork")
        assertEquals(emptyList(), repo.problems(base))
    }

    @Test
    fun `a modified rename needs a notice that names the upstream path`() = withRepo { repo ->
        repo.write("src/Old.kt", body)
        val base = repo.commit("upstream")
        repo.remove("src/Old.kt")
        repo.write("src/New.kt", body + "fun extra() = 1\n")
        repo.commit("rename without notice")
        val problems = repo.problems(base)
        assertEquals(listOf("src/New.kt"), problems.map { it.path }, problems.toString())
        assertTrue("was renamed" in problems.single().reason && "'src/Old.kt'" in problems.single().reason, problems.toString())

        repo.write("src/New.kt", "// $CHANGE_NOTICE_MARKER in 2026: add extra().\n" + body + "fun extra() = 1\n")
        repo.commit("notice without the upstream path")
        assertEquals(listOf("src/New.kt"), repo.problems(base).map { it.path }, "the notice must name src/Old.kt")

        repo.write("src/New.kt", notice("src/Old.kt") + body + "fun extra() = 1\n")
        repo.commit("notice naming the upstream path")
        assertEquals(emptyList(), repo.problems(base))
    }

    @Test
    fun `an exact rename also needs a notice`() = withRepo { repo ->
        repo.write("docs/old.md", body)
        val base = repo.commit("upstream")
        repo.remove("docs/old.md")
        repo.write("docs/new.md", body)
        repo.commit("pure rename")
        val problems = repo.problems(base)
        assertTrue(problems.single().reason.startsWith("was renamed (100% similar) from 'docs/old.md'"), problems.toString())
    }

    @Test
    fun `a copy needs a notice unless a reviewed mapping says it is not derived`() = withRepo { repo ->
        repo.write("tool/Util.kt", body)
        val base = repo.commit("upstream")
        repo.write("other/Util.kt", body + "fun copy() = 2\n")
        repo.commit("copy")
        val problems = repo.problems(base)
        assertEquals(listOf("other/Util.kt"), problems.map { it.path }, problems.toString())
        assertTrue("was copied" in problems.single().reason, problems.toString())

        assertEquals(emptyList(), repo.problems(base, mappings = "# reviewed: generated boilerplate\nnot-derived tool/Util.kt -> other/Util.kt\n"))
        val stale = repo.problems(base, mappings = "not-derived tool/Util.kt -> elsewhere/Util.kt\n")
        assertTrue(stale.any { "stale" in it.reason && it.path == "elsewhere/Util.kt" }, stale.toString())
    }

    @Test
    fun `a reviewed move that Git does not detect needs a notice naming the upstream path`() = withRepo { repo ->
        repo.write("a/Before.kt", body)
        val base = repo.commit("upstream")
        repo.remove("a/Before.kt")
        repo.write("b/After.kt", "fun rewritten() = 3\n")
        repo.commit("heavy rewrite")
        assertEquals(emptyList(), repo.problems(base), "Git sees a deletion and an addition only")

        val moved = repo.problems(base, mappings = "moved a/Before.kt -> b/After.kt\n")
        assertEquals(listOf("b/After.kt"), moved.map { it.path }, moved.toString())
        repo.write("b/After.kt", notice("a/Before.kt") + "fun rewritten() = 3\n")
        repo.commit("notice")
        assertEquals(emptyList(), repo.problems(base, mappings = "moved a/Before.kt -> b/After.kt\n"))

        val stale = repo.problems(base, mappings = "moved a/Missing.kt -> b/After.kt\nmoved a/Before.kt -> b/Missing.kt\n")
        assertEquals(listOf("a/Missing.kt", "b/Missing.kt"), stale.map { it.path }, stale.toString())
        assertFailsWith<IllegalArgumentException> { parsePathMappings("renamed a -> b\n") }
        assertFailsWith<IllegalArgumentException> { parsePathMappings("moved a b\n") }
    }

    @Test
    fun `a mode change needs a notice`() = withRepo { repo ->
        repo.write("run.sh", "#!/bin/sh\necho hi\n")
        val base = repo.commit("upstream")
        repo.git.run("update-index", "--chmod=+x", "run.sh")
        repo.commit("make executable")
        val problems = repo.problems(base)
        assertEquals(listOf("run.sh"), problems.map { it.path }, problems.toString())
        assertTrue("changed mode from 100644 to 100755" in problems.single().reason, problems.toString())

        repo.write("run.sh", "#!/bin/sh\n# $CHANGE_NOTICE_MARKER in 2026: make the script executable.\necho hi\n")
        repo.git.run("update-index", "--chmod=+x", "run.sh")
        repo.commit("notice")
        assertEquals(emptyList(), repo.problems(base))
    }

    @Test
    fun `symbolic links are checked from Git objects and never followed`() = withRepo { repo ->
        repo.write("CLAUDE.md", body)
        repo.write("docs/guide.md", body)
        repo.symlinkInIndex("AGENTS.md", "CLAUDE.md")
        val base = repo.commit("upstream")
        assertEquals(emptyList(), repo.problems(base))

        repo.symlinkInIndex("AGENTS.md", "docs/guide.md")
        repo.git.run("rm", "-q", "--cached", "docs/guide.md")
        repo.symlinkInIndex("docs/guide.md", "../CLAUDE.md")
        repo.symlinkInIndex("escape.md", "../../outside/secret.txt")
        repo.symlinkInIndex("absolute.md", "/etc/passwd")
        repo.commit("links")
        val problems = repo.problems(base).associate { it.path to it.reason }
        assertEquals(setOf("AGENTS.md", "docs/guide.md", "escape.md", "absolute.md"), problems.keys, problems.toString())
        assertTrue("changed its target" in problems.getValue("AGENTS.md"))
        assertTrue("replaced by a symbolic link" in problems.getValue("docs/guide.md"))
        assertTrue("outside the checkout" in problems.getValue("escape.md"))
        assertTrue("outside the checkout" in problems.getValue("absolute.md"))
    }

    @Test
    fun `an upstream symbolic link replaced by a regular file needs a notice`() = withRepo { repo ->
        repo.write("CLAUDE.md", body)
        repo.symlinkInIndex("AGENTS.md", "CLAUDE.md")
        val base = repo.commit("upstream")
        repo.git.run("rm", "-q", "--cached", "AGENTS.md")
        repo.write("AGENTS.md", "# Agents\n")
        repo.commit("real file")
        assertEquals(listOf("AGENTS.md"), repo.problems(base).map { it.path })

        repo.write("AGENTS.md", "<!-- $CHANGE_NOTICE_MARKER in 2026: replace the link with a file. -->\n# Agents\n")
        repo.commit("notice")
        assertEquals(emptyList(), repo.problems(base))
    }

    @Test
    fun `a CRLF checkout of an unchanged upstream file is not a change`() = withRepo { repo ->
        repo.write("docs/a.md", body)
        val base = repo.commit("upstream")
        repo.git.run("config", "core.autocrlf", "true")
        File(repo.dir, "docs/a.md").writeText(body.replace("\n", "\r\n"))
        repo.git.run("add", "--", "docs/a.md")
        repo.commit("crlf checkout")
        assertEquals(emptyList(), repo.problems(base))
        val manifest = mapOf("docs/a.md" to gitBlobSha1(body.toByteArray()))
        assertEquals(emptyList(), upstreamChangeNoticeProblems(WorkingTree(repo.dir.toPath()), manifest, ""), "the offline check agrees")
    }

    @Test
    fun `paths with spaces are parsed verbatim`() = withRepo { repo ->
        repo.write("dir with space/file one.md", body)
        val base = repo.commit("upstream")
        repo.remove("dir with space/file one.md")
        repo.write("new dir/file two.md", body + "more\n")
        repo.commit("rename with spaces")
        val changes = repo.history(base).changes
        assertEquals(listOf("dir with space/file one.md" to "new dir/file two.md"), changes.map { it.srcPath to it.dstPath })
        assertEquals(listOf("new dir/file two.md"), repo.problems(base).map { it.path })
        repo.write("new dir/file two.md", "<!-- $CHANGE_NOTICE_MARKER in 2026: moved from dir with space/file one.md. -->\n" + body + "more\n")
        repo.commit("notice")
        assertEquals(emptyList(), repo.problems(base))
    }

    @Test
    fun `a missing baseline fails clearly`() = withRepo { repo ->
        repo.write("A.kt", body)
        repo.commit("upstream")
        val error = assertFailsWith<MissingUpstreamHistoryException> { UpstreamHistory.read(repo.git, "0123456789012345678901234567890123456789") }
        assertTrue("is not in this clone" in error.message.orEmpty() && "fetch-depth: 0" in error.message.orEmpty(), error.message)
    }

    @Test
    fun `a shallow clone without the baseline fails clearly`() = withRepo { repo ->
        repo.write("A.kt", body)
        val base = repo.commit("upstream")
        repo.write("B.kt", body)
        repo.commit("fork")
        val shallowDir = Files.createTempDirectory("upstream-shallow").toFile()
        try {
            GitRepository(shallowDir).run("clone", "-q", "--depth", "1", repo.dir.toPath().toUri().toString(), shallowDir.absolutePath)
            val error = assertFailsWith<MissingUpstreamHistoryException> { UpstreamHistory.read(GitRepository(shallowDir), base) }
            assertTrue("shallow repository: true" in error.message.orEmpty(), error.message)
        } finally {
            shallowDir.deleteRecursively()
        }
    }

    @Test
    fun `a HEAD that does not descend from the baseline fails clearly`() = withRepo { repo ->
        repo.write("A.kt", body)
        val first = repo.commit("first")
        repo.git.run("checkout", "-q", "--orphan", "unrelated")
        repo.write("B.kt", body)
        repo.commit("unrelated")
        val error = assertFailsWith<MissingUpstreamHistoryException> { repo.history(first) }
        assertTrue("does not descend" in error.message.orEmpty(), error.message)
    }

    @Test
    fun `symbolic link targets are resolved as text`() {
        assertTrue(symlinkStaysInsideCheckout("AGENTS.md", "CLAUDE.md"))
        assertTrue(symlinkStaysInsideCheckout("docs/AGENTS.md", "../CLAUDE.md"))
        assertTrue(!symlinkStaysInsideCheckout("AGENTS.md", "../CLAUDE.md"))
        assertTrue(!symlinkStaysInsideCheckout("a/b.md", "../../x"))
        assertTrue(!symlinkStaysInsideCheckout("a.md", "/etc/passwd"))
        assertTrue(!symlinkStaysInsideCheckout("a.md", "C:\\Windows\\win.ini"))
        assertTrue(!symlinkStaysInsideCheckout("a.md", "..\\x"))
    }
}
