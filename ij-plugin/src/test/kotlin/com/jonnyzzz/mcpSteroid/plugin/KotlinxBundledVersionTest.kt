/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.plugin

import com.intellij.openapi.application.PathManager
import com.jonnyzzz.mcpSteroid.ideDownloader.IdeTarget
import com.jonnyzzz.mcpSteroid.ideDownloader.McpSteroidIdeTargets
import com.jonnyzzz.mcpSteroid.ideDownloader.resolveAndUnpackLocally
import java.io.File
import java.util.jar.JarFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Binary-side counterpart to [com.jonnyzzz.mcpSteroid.gradle.VerifyBundledKotlinxRuntimeTask]
 * (which forks a JVM and exercises the kotlinx APIs at runtime). This one
 * reads the IDE-bundled kotlinx jar manifests directly and asserts the
 * versions match the compile-time pins on 261/262 and the known newer runtime on 263.
 * The plugin relies on IDE-provided kotlinx libraries, so unexpected drift needs review.
 */
@RunWith(Parameterized::class)
class KotlinxBundledVersionTest(
    private val target: IdeTarget,
) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun targets() = McpSteroidIdeTargets.verifierTargets
    }

    @Test
    fun `bundled coroutines match the expected base version`() {
        val expected =
            if (target.major == "263") {
                "1.11.0"
            } else {
                requireProperty("mcp.steroid.test.expected.kotlinxCoroutinesVersion")
            }
        val jar = File(resolveLocally(), "lib/intellij.libraries.kotlinx.coroutines.core.jar")
        assertTrue("Missing coroutines jar at $jar ($target)", jar.isFile)
        val version = readVersionFile(jar, "META-INF/kotlinx_coroutines_core.version")
        assertNotNull("Missing kotlinx_coroutines_core.version in $jar ($target)", version)
        assertEquals("Unexpected coroutines version for $target", expected, stripJetBrainsForkSuffix(version!!))
    }

    @Test
    fun `bundled serialization matches the expected version`() {
        val expected =
            if (target.major == "263") {
                "1.11.0"
            } else {
                requireProperty("mcp.steroid.test.expected.kotlinxSerializationVersion")
            }
        val jar = File(resolveLocally(), "lib/intellij.libraries.kotlinx.serialization.core.jar")
        assertTrue("Missing serialization-core jar at $jar ($target)", jar.isFile)
        val version = JarFile(jar).use { it.manifest?.mainAttributes?.getValue("Implementation-Version") }
        assertNotNull("Missing Implementation-Version in $jar ($target)", version)
        assertEquals("Unexpected serialization version for $target", expected, version)
    }

    private fun resolveLocally(): File {
        // Only reuse the test host for an exact product and build match.
        val home = File(PathManager.getHomePath())
        val build = File(home, "build.txt")
        if (build.isFile && build.readText().trim() == "IU-${target.version}") return home

        val projectHome = requireProperty("mcp.steroid.test.projectHome")
        return resolveAndUnpackLocally(
            target = target,
            downloadDir = File(projectHome, "build/ide-archives"),
            unpackBaseDir = File(projectHome, "build/local-ides"),
        )
    }

    private fun requireProperty(name: String): String =
        System.getProperty(name)
            ?: error(
                "$name system property is missing — set by ij-plugin/build.gradle.kts " +
                    "tasks.test { systemProperty(...) } / root allprojects block; " +
                    "running tests from outside Gradle?"
            )

    private fun readVersionFile(jar: File, entryPath: String): String? = JarFile(jar).use { jf ->
        val entry = jf.getJarEntry(entryPath) ?: return@use null
        jf.getInputStream(entry).bufferedReader().readText().trim().takeIf { it.isNotBlank() }
    }

    /**
     * Strips the JetBrains-fork suffix from a coroutines version string.
     * `"1.10.2-intellij-1"` -> `"1.10.2"`. Already-bare versions pass through
     * unchanged. The fork suffix is structurally `-intellij-<digits>` —
     * never seen on Maven Central artifacts.
     */
    private fun stripJetBrainsForkSuffix(version: String): String =
        Regex("-intellij-\\d+$").replace(version, "")
}
