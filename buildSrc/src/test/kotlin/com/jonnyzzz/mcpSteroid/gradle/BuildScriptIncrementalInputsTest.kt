/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
// Modified by the fork maintainers in 2026: retire the :npx launcher; require that the buildSrc tests which read the working tree always run.
package com.jonnyzzz.mcpSteroid.gradle

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Lint-style guards for incremental-build correctness in subproject build scripts.
 *
 * These tests prevent regressions caught in code review:
 *  - ocr-tesseract reuses old .traineddata files when tessdataVersion is bumped
 *    because the onlyIf predicate keys on file name, not the version URL.
 *  - the retired `:npx` TypeScript launcher (an npm package devrig never shipped
 *    through) comes back as a module or as a dependency of the release build.
 *  - the buildSrc test tasks read the whole working tree and the Git history, which Gradle does
 *    not track as inputs: without doNotTrackState a second run is UP-TO-DATE or FROM-CACHE and
 *    misses a removed change notice.
 */
class BuildScriptIncrementalInputsTest {

    // buildSrc has its own settings.gradle.kts and the test runs inside buildSrc, so the
    // nearest settings file is not the root: the repository root is the first directory up
    // that holds both settings.gradle.kts and buildSrc/.
    private val repoRoot: File = run {
        var dir: File? = File(".").canonicalFile
        while (dir != null && !(File(dir, "settings.gradle.kts").isFile && File(dir, "buildSrc").isDirectory)) {
            dir = dir.parentFile
        }
        dir ?: error("No directory with settings.gradle.kts and buildSrc/ above ${File(".").canonicalPath}")
    }

    @Test
    fun `the retired npx launcher module is not included`() {
        val settings = readScript("settings.gradle.kts")
        assertTrue(
            !Regex("""include\(\s*":npx"\s*\)""").containsMatchIn(settings),
            "settings.gradle.kts includes :npx again. The TypeScript launcher was retired: devrig " +
                "ships as a ZIP, not through npm. The Kotlin CLI is :npx-kt."
        )
        assertTrue(
            !File(repoRoot, "npx/build.gradle.kts").exists(),
            "npx/build.gradle.kts exists again; the :npx launcher module was retired."
        )
    }

    @Test
    fun `no build script depends on the retired npm package`() {
        val retired = listOf("devrigNpmPackageZip", "devrigNpmPackageElements", "devrig-npm-package", "npmBuild")
        val offenders = repoRoot.walkTopDown()
            .onEnter { it.name !in setOf("build", ".gradle", ".git", "node_modules", "out") }
            .filter { it.isFile && it.name.endsWith(".gradle.kts") }
            .flatMap { script -> retired.filter { it in script.readText() }.map { "${script.relativeTo(repoRoot)}: $it" } }
            .toList()
        assertTrue(
            offenders.isEmpty(),
            "Build scripts reference the retired :npx npm package:\n" + offenders.joinToString("\n")
        )
    }

    @Test
    fun `buildSrc test tasks that read the working tree always run and are never cached`() {
        val script = readScript("buildSrc/build.gradle.kts")
        listOf("tasks.test", "upstreamHistoryTest").forEach { task ->
            assertScriptContains(
                script,
                Regex("""${Regex.escape(task)}[^\n]*\{[^}]*doNotTrackState\("""),
                "$task in buildSrc/build.gradle.kts must call doNotTrackState(...): its tests read the repository " +
                    "working tree (every tracked file, NOTICE, the manifest) and Git history, which are not task inputs."
            )
        }
    }

    @Test
    fun `ocr-tesseract download directory is scoped by tessdataVersion`() {
        val script = readScript("ocr-tesseract/build.gradle.kts")
        assertScriptContains(
            script,
            Regex("""tessdata-download/\$\{?tessdataVersion\}?"""),
            "tessdata download directory must include tessdataVersion — otherwise bumping " +
                "tessdataVersion silently reuses old .traineddata files until `clean`."
        )
    }

    private fun readScript(relativePath: String): String {
        val file = File(repoRoot, relativePath)
        assertTrue(file.isFile, "expected build script at $file")
        return file.readText()
    }

    private fun assertScriptContains(script: String, pattern: Regex, message: String) {
        if (!pattern.containsMatchIn(script)) {
            fail("$message\n\nExpected regex: $pattern")
        }
    }
}
